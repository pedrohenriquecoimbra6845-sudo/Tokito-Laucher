#!/usr/bin/env python3
"""Static checks for the Plag Launcher repo (no compiler here): bracket balance, resource refs, imports.
usage: python3 -I tools/dev/chk.py [balance|res|imports|all]   (the repo root is two folders above this file; PLAG_REPO overrides it)"""
import os, re, sys, xml.etree.ElementTree as ET

ROOT = os.environ.get('PLAG_REPO') or os.path.abspath(os.path.join(os.path.dirname(os.path.abspath(__file__)), '..', '..'))

def walk(exts, skip=('build', '.git', '.gradle', 'node_modules')):
    for d, dirs, files in os.walk(ROOT):
        dirs[:] = [x for x in dirs if x not in skip]
        for f in files:
            if f.endswith(exts):
                yield os.path.join(d, f)

# ---------------------------------------------------------------- balance
def balance_kotlin(path):
    s = open(path, encoding='utf-8', errors='replace').read()
    n = len(s); i = 0; line = 1
    st = [('code',)]       # parser state stack
    br = []                # bracket stack: (char, line) ; 'T' marks a ${ template
    probs = []
    pair = {')': '(', ']': '[', '}': '{'}
    while i < n:
        kind = st[-1][0]
        c = s[i]
        if c == '\n': line += 1
        if kind == 'code':
            if s.startswith('//', i):
                j = s.find('\n', i); i = n if j < 0 else j; continue
            if s.startswith('/*', i):
                depth = 1; i += 2
                while i < n and depth:
                    if s.startswith('/*', i): depth += 1; i += 2
                    elif s.startswith('*/', i): depth -= 1; i += 2
                    else:
                        if s[i] == '\n': line += 1
                        i += 1
                continue
            if s.startswith('"""', i): st.append(('raw',)); i += 3; continue
            if c == '"': st.append(('str',)); i += 1; continue
            if c == "'":
                if i + 1 < n and s[i+1] == '\\':
                    j = i + 2
                    if j < n and s[j] == 'u': j += 5
                    else: j += 1
                    i = j + 1
                else:
                    i += 3
                continue
            if c in '([{': br.append((c, line))
            elif c in ')]}':
                if c == '}' and br and br[-1][0] == 'T':
                    br.pop(); st.pop(); i += 1; continue
                if not br or br[-1][0] != pair[c]:
                    probs.append(f'{path}:{line}: unexpected {c!r} (open={br[-1] if br else None})'); br = []; 
                else: br.pop()
            i += 1
        else:  # inside a string
            if kind == 'str':
                if c == '\\': i += 2; continue
                if c == '"': st.pop(); i += 1; continue
                if c == '\n': probs.append(f'{path}:{line}: newline inside "string"'); st.pop(); i += 1; continue
            else:
                if s.startswith('"""', i):
                    while s.startswith('"""', i + 3): i += 1
                    st.pop(); i += 3; continue
            if s.startswith('${', i):
                br.append(('T', line)); st.append(('code',)); i += 2; continue
            i += 1
    if len(st) != 1: probs.append(f'{path}: unterminated string/template')
    for b in br: probs.append(f'{path}:{b[1]}: unclosed {b[0]!r}')
    return probs

def balance():
    probs = []; n = 0
    for p in walk(('.kt',)):
        n += 1; probs += balance_kotlin(p)
    for p in walk(('.xml',)):
        if '/res/' not in p and not p.endswith('AndroidManifest.xml'): continue
        n += 1
        try: ET.parse(p)
        except Exception as e: probs.append(f'{p}: XML error {e}')
    for p in walk(('.java',)):
        n += 1; probs += balance_kotlin(p)
    print(f'balance: checked {n} files, problems: {len(probs)}')
    for x in probs[:40]: print('  ', x)
    return probs

# ---------------------------------------------------------------- resources
TYPES = ('string','drawable','raw','color','mipmap','plurals','array','xml','font','dimen','layout','style','anim','menu','integer','bool','id','attr','styleable')

def collect_resources():
    res = {t: set() for t in TYPES}
    for d, dirs, files in os.walk(ROOT):
        dirs[:] = [x for x in dirs if x not in ('build', '.git', '.gradle')]
        if '/res/' not in d + '/' : continue
        base = os.path.basename(d)
        typ = base.split('-')[0]
        for f in files:
            p = os.path.join(d, f)
            name = f.split('.')[0]
            if typ == 'values' and f.endswith('.xml'):
                try: root = ET.parse(p).getroot()
                except Exception: continue
                for e in root:
                    nm = e.get('name')
                    if not nm: continue
                    tag = e.tag
                    nm = nm.replace('.', '_')
                    if tag == 'string': res['string'].add(nm)
                    elif tag == 'string-array' or tag == 'array' or tag == 'integer-array': res['array'].add(nm)
                    elif tag in ('plurals','color','dimen','style','integer','bool','attr','id'): res[tag].add(nm)
                    elif tag == 'declare-styleable': res['styleable'].add(nm)
            elif typ in res:
                res[typ].add(name)
                if typ == 'layout' or typ in ('drawable','xml'):
                    pass
    return res

def check_res():
    res = collect_resources()
    probs = []
    rx = re.compile(r'(?<![\w.])(?:[A-Za-z]*R)\.(' + '|'.join(TYPES) + r')\.([A-Za-z0-9_]+)')
    rxx = re.compile(r'@(' + '|'.join(TYPES) + r')/([A-Za-z0-9_.]+)')
    nf = 0
    for p in list(walk(('.kt', '.java'))):
        nf += 1
        for m in rx.finditer(open(p, encoding='utf-8', errors='replace').read()):
            t, nm = m.group(1), m.group(2)
            if nm not in res[t]: probs.append(f'{os.path.relpath(p, ROOT)}: R.{t}.{nm}')
    for p in walk(('.xml',)):
        if '/res/' not in p and not p.endswith('AndroidManifest.xml'): continue
        txt = open(p, encoding='utf-8', errors='replace').read()
        for m in rxx.finditer(txt):
            t, nm = m.group(1), m.group(2).replace('.', '_')
            if t in res and nm not in res[t]: probs.append(f'{os.path.relpath(p, ROOT)}: @{t}/{nm}')
    print(f'resources: scanned {nf} source files, unresolved refs: {len(probs)}')
    for x in sorted(set(probs))[:60]: print('  ', x)
    return probs

# ---------------------------------------------------------------- imports
def check_imports():
    pkgs = {}      # package -> text of all files in it
    files = {}
    for p in list(walk(('.kt', '.java'))):
        t = open(p, encoding='utf-8', errors='replace').read()
        files[p] = t
        m = re.search(r'^package\s+([\w.]+)', t, re.M)
        if m: pkgs.setdefault(m.group(1), []).append(t)
    decl = r'(?:class|object|interface|typealias|annotation class|enum class|data class|sealed class|sealed interface|fun interface|const val|val|var|fun)\s+(?:<[^>]*>\s+)?(?:[\w.<>?, ]+\.)?%s\b'
    probs = []
    ok_prefix = ('com.movtery.zalithlauncher',)
    skip = {'com.movtery.zalithlauncher.BuildKeys', 'com.movtery.zalithlauncher.BuildConfig', 'com.movtery.zalithlauncher.R'}
    for p, t in files.items():
        if not p.endswith('.kt'): continue
        for m in re.finditer(r'^import\s+([\w.]+)(?:\s+as\s+\w+)?\s*$', t, re.M):
            full = m.group(1)
            if not full.startswith(ok_prefix) or full in skip or full.endswith('.R'): continue
            parts = full.split('.')
            found = False
            # try: package = parts[:k], name = parts[k]
            for k in range(len(parts) - 1, 0, -1):
                pk = '.'.join(parts[:k]); nm = parts[k]
                if pk in pkgs:
                    rx = re.compile(decl % re.escape(nm))
                    if any(rx.search(x) for x in pkgs[pk]): found = True; break
            if not found: probs.append(f'{os.path.relpath(p, ROOT)}: import {full}')
    print(f'imports: unresolved: {len(probs)}')
    for x in sorted(set(probs))[:60]: print('  ', x)
    return probs

if __name__ == '__main__':
    what = sys.argv[1] if len(sys.argv) > 1 else 'all'
    if what in ('balance', 'all'): balance()
    if what in ('res', 'all'): check_res()
    if what in ('imports', 'all'): check_imports()
