#!/usr/bin/env python3
"""
Plag Launcher: FPS bench in the cloud.

Runs vanilla Minecraft on a real PC (a GitHub runner: Xvfb + Mesa llvmpipe, software OpenGL) with ONE option changed at a
time and measures the frames per second with the Mesa HUD (GALLIUM_HUD=fps dumped to a file), so we can see which options
really give FPS and which ones do nothing.

It is NOT a phone: llvmpipe is a CPU rasterizer (no tile-based GPU, no gl4es / Zink, no big.LITTLE). The numbers say
"this option costs more or less work to draw the frame", not "the phone will run at this FPS".
"""
import json
import os
import re
import shutil
import signal
import statistics
import subprocess
import sys
import threading
import queue
import time
import urllib.request
from pathlib import Path

HERE = Path(__file__).resolve().parent
WORK = Path(os.environ.get("BENCH_WORK", str(HERE / "work"))).resolve()
OUT = HERE / "out"
MC_VERSION = os.environ.get("BENCH_MC_VERSION", "1.21.11")
WARM = int(os.environ.get("BENCH_WARM", "50"))          # seconds after the player joined before we measure
MEASURE = int(os.environ.get("BENCH_MEASURE", "30"))    # seconds measured
DISPLAY = ":99"
WORLD = "Bench"

MC_DIR = WORK / "mc"             # libraries, assets, versions
GAME = WORK / "game"             # --gameDir: options.txt, saves
BASE_WORLD = WORK / "base_world"
HUD_ROOT = WORK / "hud"

# Options written to options.txt for every run (deltas are applied on top of these).
BASE_OPTIONS = {
    "fullscreen": "false",
    "maxFps": "260",
    "enableVsync": "false",
    "renderDistance": "12",
    "simulationDistance": "8",
    "renderClouds": '"true"',
    "graphicsMode": "1",
    "fancyGraphics": "true",
    "particles": "0",
    "ao": "true",
    "entityShadows": "true",
    "biomeBlendRadius": "2",
    "mipmapLevels": "4",
    "entityDistanceScaling": "1.0",
    "guiScale": "2",
    "pauseOnLostFocus": "false",
    "onboardAccessibility": "false",
    "skipMultiplayerWarning": "true",
    "joinedFirstServer": "true",
    "tutorialStep": "none",
    "menuBackgroundBlurriness": "5",
}


def cfg(name, desc, options=None, size=None, jvm=None):
    return {"name": name, "desc": desc, "options": options or {}, "size": size or (854, 480), "jvm": jvm or []}


CONFIGS = [
    cfg("baseline", "vanilla defaults (distance 12, fancy clouds and graphics, all particles)"),
    cfg("rd8", "render distance 8", {"renderDistance": "8"}),
    cfg("rd6", "render distance 6", {"renderDistance": "6"}),
    cfg("rd4", "render distance 4", {"renderDistance": "4"}),
    cfg("sim5", "simulation distance 5", {"simulationDistance": "5"}),
    cfg("clouds_fast", "clouds: fast", {"renderClouds": '"fast"'}),
    cfg("clouds_off", "clouds: off", {"renderClouds": '"false"'}),
    cfg("graphics_fast", "graphics: fast (opaque leaves)", {"graphicsMode": "0", "fancyGraphics": "false"}),
    cfg("particles_min", "particles: minimal", {"particles": "2"}),
    cfg("ao_off", "smooth lighting off", {"ao": "false"}),
    cfg("shadows_off", "entity shadows off", {"entityShadows": "false"}),
    cfg("biome0", "biome blend 0", {"biomeBlendRadius": "0"}),
    cfg("mipmap0", "mipmaps off", {"mipmapLevels": "0"}),
    cfg("entity50", "entity distance 50%", {"entityDistanceScaling": "0.5"}),
    cfg("res640", "resolution 640x360 (56% of the pixels)", size=(640, 360)),
    cfg("res427", "resolution 427x240 (25% of the pixels)", size=(427, 240)),
    cfg("bgthreads1", "chunk worker threads capped at 1 (-Dmax.bg.threads=1)", jvm=["-Dmax.bg.threads=1"]),
    cfg("all_low", "everything low together (distance 8, fast, no clouds, minimal particles, no AO/shadows/blend/mipmaps)", {
        "renderDistance": "8", "renderClouds": '"false"', "graphicsMode": "0", "fancyGraphics": "false",
        "particles": "2", "ao": "false", "entityShadows": "false", "biomeBlendRadius": "0", "mipmapLevels": "0",
        "entityDistanceScaling": "0.5",
    }),
    cfg("baseline_end", "baseline again at the end (shows the noise of the machine)"),
]


def log(*args):
    print(*args, flush=True)


def sh(cmd, check=True, **kw):
    log("$", " ".join(str(c) for c in cmd))
    return subprocess.run([str(c) for c in cmd], check=check, **kw)


def cpu_model():
    try:
        for line in Path("/proc/cpuinfo").read_text().splitlines():
            if line.startswith("model name"):
                return line.split(":", 1)[1].strip()
    except OSError:
        pass
    return "unknown"


def start_xvfb():
    proc = subprocess.Popen(["Xvfb", DISPLAY, "-screen", "0", "1280x720x24", "-nolisten", "tcp"],
                            stdout=subprocess.DEVNULL, stderr=subprocess.DEVNULL)
    time.sleep(3)
    if proc.poll() is not None:
        raise SystemExit("Xvfb did not start")
    return proc


def mesa_env(hud_dir=None):
    env = os.environ.copy()
    env.update({
        "DISPLAY": DISPLAY,
        "LIBGL_ALWAYS_SOFTWARE": "1",
        "GALLIUM_DRIVER": "llvmpipe",
        "vblank_mode": "0",
        "ALSOFT_DRIVERS": "null",
        "MESA_GLTHREAD": "false",
    })
    if hud_dir is not None:
        env["GALLIUM_HUD"] = "fps"
        env["GALLIUM_HUD_DUMP_DIR"] = str(hud_dir)
        env["GALLIUM_HUD_PERIOD"] = "1"
    return env


def http_json(url):
    with urllib.request.urlopen(url, timeout=60) as resp:
        return json.load(resp)


def install_game():
    import minecraft_launcher_lib as mll
    log(f"== installing Minecraft {MC_VERSION} ==")
    MC_DIR.mkdir(parents=True, exist_ok=True)
    mll.install.install_minecraft_version(MC_VERSION, str(MC_DIR))
    log("installed")


def download_server(dest):
    manifest = http_json("https://piston-meta.mojang.com/mc/game/version_manifest_v2.json")
    entry = next(v for v in manifest["versions"] if v["id"] == MC_VERSION)
    vjson = http_json(entry["url"])
    url = vjson["downloads"]["server"]["url"]
    jar = dest / "server.jar"
    log("downloading the server", url)
    urllib.request.urlretrieve(url, jar)
    return jar


def pregen_world():
    """Generates the same world once with the dedicated server, so every run starts from identical chunks."""
    srv = WORK / "server"
    shutil.rmtree(srv, ignore_errors=True)
    srv.mkdir(parents=True)
    jar = download_server(srv)
    (srv / "eula.txt").write_text("eula=true\n")
    (srv / "server.properties").write_text("\n".join([
        "online-mode=false", f"level-name={WORLD}", "level-seed=7731", "difficulty=peaceful",
        "spawn-monsters=false", "spawn-animals=false", "spawn-npcs=false", "generate-structures=true",
        "view-distance=12", "simulation-distance=4", "max-players=1", "sync-chunk-writes=false",
        "enable-status=false", "server-port=25599", "motd=bench", "max-tick-time=-1",
    ]) + "\n")
    log("== generating the world with the server ==")
    proc = subprocess.Popen(["java", "-Xmx3G", "-jar", str(jar), "nogui"], cwd=srv, stdin=subprocess.PIPE,
                            stdout=subprocess.PIPE, stderr=subprocess.STDOUT, text=True, bufsize=1)
    lines = queue.Queue()

    def pump():
        for line in proc.stdout:
            lines.put(line)

    threading.Thread(target=pump, daemon=True).start()

    def wait_for(pattern, timeout):
        end = time.time() + timeout
        while time.time() < end:
            try:
                line = lines.get(timeout=1)
            except queue.Empty:
                if proc.poll() is not None:
                    return None
                continue
            log("   [server]", line.rstrip())
            if re.search(pattern, line):
                return line
        return None

    def send(command):
        log("   [server <-]", command)
        proc.stdin.write(command + "\n")
        proc.stdin.flush()

    ok = wait_for(r"Done \(", 300)
    if not ok:
        log("!! the server did not finish starting; the clients will generate the world themselves")
        proc.kill()
        return False
    for quadrant in ("-208 -208 -1 -1", "0 -208 207 -1", "-208 0 -1 207", "0 0 207 207"):
        send(f"forceload add {quadrant}")
        wait_for(r"(force loaded|Marked|chunks)", 20)
    time.sleep(150)  # the chunks are generated in the background
    send("forceload remove all")
    time.sleep(3)
    send("save-all flush")
    wait_for(r"Saved the game", 180)
    send("stop")
    try:
        proc.wait(timeout=180)
    except subprocess.TimeoutExpired:
        proc.kill()
    world = srv / WORLD
    if not world.is_dir():
        log("!! the server did not leave a world folder")
        return False
    shutil.rmtree(BASE_WORLD, ignore_errors=True)
    shutil.copytree(world, BASE_WORLD)
    size = sum(f.stat().st_size for f in BASE_WORLD.rglob("*") if f.is_file())
    log(f"world ready: {size / 1e6:.1f} MB")
    return True


def write_options(extra):
    opts = dict(BASE_OPTIONS)
    opts.update(extra)
    GAME.mkdir(parents=True, exist_ok=True)
    (GAME / "options.txt").write_text("".join(f"{k}:{v}\n" for k, v in opts.items()))


def build_command(config, width, height):
    import minecraft_launcher_lib as mll
    options = {
        "username": "Bench",
        "uuid": "00000000-0000-0000-0000-000000000001",
        "token": "",
        "gameDirectory": str(GAME),
        "jvmArguments": ["-Xmx3G", "-Xms1G", "-XX:+UseG1GC"] + config["jvm"],
        "customResolution": True,
        "resolutionWidth": str(width),
        "resolutionHeight": str(height),
        "launcherName": "plag-bench",
        "launcherVersion": "1",
    }
    cmd = mll.command.get_minecraft_command(MC_VERSION, str(MC_DIR), options)
    # drop quick play arguments if the library already added some, then join the world on launch
    cleaned, skip = [], 0
    for i, arg in enumerate(cmd):
        if skip:
            skip -= 1
            continue
        if arg in ("--quickPlayPath", "--quickPlaySingleplayer", "--quickPlayMultiplayer", "--quickPlayRealms"):
            skip = 1
            continue
        cleaned.append(arg)
    return cleaned + ["--quickPlaySingleplayer", WORLD]


def read_hud(hud_dir):
    values = []
    if not hud_dir.is_dir():
        return values
    files = sorted(hud_dir.iterdir())
    target = next((f for f in files if f.name == "fps"), files[0] if files else None)
    if target is None:
        return values
    for line in target.read_text(errors="ignore").splitlines():
        line = line.strip()
        if line:
            try:
                values.append(float(line))
            except ValueError:
                pass
    return values


def stop_process(proc):
    """SIGTERM first: the JVM exits normally and Mesa flushes the HUD dump file; SIGKILL only if it hangs."""
    try:
        os.killpg(proc.pid, signal.SIGTERM)
    except ProcessLookupError:
        return
    try:
        proc.wait(timeout=25)
    except subprocess.TimeoutExpired:
        try:
            os.killpg(proc.pid, signal.SIGKILL)
        except ProcessLookupError:
            pass
        proc.wait()


def run_config(config):
    name = config["name"]
    width, height = config["size"]
    log(f"\n== run: {name} ({config['desc']}) {width}x{height} ==")
    write_options(config["options"])
    saves = GAME / "saves"
    shutil.rmtree(saves / WORLD, ignore_errors=True)
    saves.mkdir(parents=True, exist_ok=True)
    if BASE_WORLD.is_dir():
        shutil.copytree(BASE_WORLD, saves / WORLD)
    hud_dir = HUD_ROOT / name
    shutil.rmtree(hud_dir, ignore_errors=True)
    hud_dir.mkdir(parents=True)
    cmd = build_command(config, width, height)
    log_path = OUT / f"mc-{name}.log"
    started = time.time()
    with open(log_path, "w") as logf:
        proc = subprocess.Popen(cmd, cwd=GAME, env=mesa_env(hud_dir), stdout=logf, stderr=subprocess.STDOUT,
                                start_new_session=True)
        joined = False
        crashed = False
        deadline = started + 240
        while time.time() < deadline:
            time.sleep(1)
            if proc.poll() is not None:
                crashed = True
                break
            try:
                if "logged in with entity id" in log_path.read_text(errors="ignore"):
                    joined = True
                    break
            except OSError:
                pass
        join_time = time.time() - started
        if joined:
            log(f"   joined the world after {join_time:.0f}s; warming up {WARM}s")
            time.sleep(WARM)
            log(f"   measuring {MEASURE}s")
            time.sleep(MEASURE)
        elif not crashed:
            log("   !! never joined the world; measuring anyway")
            time.sleep(WARM + MEASURE)
        if proc.poll() is None:
            stop_process(proc)
    text = log_path.read_text(errors="ignore")
    bad = [l.strip() for l in text.splitlines() if "bad option" in l.lower()][:10]
    values = read_hud(hud_dir)
    window = values[-MEASURE:] if joined else values[-MEASURE:]
    result = {
        "name": name, "desc": config["desc"], "size": f"{width}x{height}", "joined": joined, "crashed": crashed,
        "join_seconds": round(join_time, 1), "hud_values_total": len(values), "bad_options": bad,
    }
    if window:
        ordered = sorted(window)
        result.update({
            "samples": len(window),
            "mean": round(statistics.fmean(window), 2),
            "median": round(statistics.median(window), 2),
            "p10": round(ordered[max(0, int(len(ordered) * 0.1) - 0)], 2),
            "min": round(min(window), 2),
            "max": round(max(window), 2),
        })
        log(f"   FPS mean {result['mean']} median {result['median']} p10 {result['p10']} ({len(window)} samples)")
    else:
        log("   !! no HUD values; last lines of the game log:")
        for l in text.splitlines()[-25:]:
            log("      ", l)
        files = sorted(p.name for p in hud_dir.iterdir()) if hud_dir.is_dir() else []
        log("   hud dir files:", files)
    if bad:
        log("   options the game refused:", bad)
    return result


def summarize(results):
    base = [r["mean"] for r in results if r["name"].startswith("baseline") and "mean" in r]
    base_mean = statistics.fmean(base) if base else None
    rows = ["| run | what changed | FPS mean | median | p10 | vs baseline |", "|---|---|---|---|---|---|"]
    for r in results:
        if "mean" not in r:
            rows.append(f"| {r['name']} | {r['desc']} | no data | | | |")
            continue
        delta = ""
        if base_mean and not r["name"].startswith("baseline"):
            delta = f"{(r['mean'] / base_mean - 1) * 100:+.0f}%"
        rows.append(f"| {r['name']} | {r['desc']} | {r['mean']} | {r['median']} | {r['p10']} | {delta} |")
    header = [
        f"Minecraft {MC_VERSION}, Mesa llvmpipe (software OpenGL), {os.cpu_count()} CPU threads: {cpu_model()}",
        f"warm-up {WARM}s, measured {MEASURE}s per run, window 854x480 unless noted",
        "NOT a phone: it shows how much work each option adds or removes for the renderer, not the phone's FPS.",
        "",
    ]
    return "\n".join(header + rows)


def main():
    OUT.mkdir(parents=True, exist_ok=True)
    WORK.mkdir(parents=True, exist_ok=True)
    only = os.environ.get("BENCH_CONFIGS", "").strip()
    only_file = HERE / "only.txt"
    if not only and only_file.is_file():
        only = only_file.read_text().strip()
    selected = CONFIGS
    if only:
        names = [n.strip() for n in re.split(r"[,\s]+", only) if n.strip()]
        selected = [c for c in CONFIGS if c["name"] in names]
    log("machine:", cpu_model(), "threads:", os.cpu_count())
    xvfb = start_xvfb()
    try:
        sh(["glxinfo", "-B"], check=False, env=mesa_env(), stdout=sys.stdout)
        install_game()
        pregen_world()
        results = []
        for config in selected:
            try:
                results.append(run_config(config))
            except Exception as exc:  # keep going: one broken run must not hide the others
                log(f"!! run {config['name']} failed: {exc!r}")
                results.append({"name": config["name"], "desc": config["desc"], "error": repr(exc)})
        table = summarize(results)
        (OUT / "results.json").write_text(json.dumps(results, indent=2))
        (OUT / "results.md").write_text(table + "\n")
        log("\n=== RESULTS BEGIN ===")
        log(table)
        log("=== RESULTS END ===")
        summary = os.environ.get("GITHUB_STEP_SUMMARY")
        if summary:
            with open(summary, "a") as f:
                f.write("## FPS bench (cloud)\n\n" + table + "\n")
    finally:
        xvfb.terminate()


if __name__ == "__main__":
    main()
