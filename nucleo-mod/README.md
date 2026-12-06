# Nucleo mod / Mod do Núcleo

A small client-side Minecraft mod of the **Plag Launcher**. It draws a panel on the left of the title screen:
the Plag Launcher logo (pixel art), small tags of other launchers (phone and PC) and a mark on the one that
seems to be in use.

Um mod de Minecraft (só cliente) do **Plag Launcher**. Ele desenha um painel à esquerda da tela inicial: o logo
do Plag Launcher (pixel art), selos de outros launchers (celular e PC) e uma marca no que parece estar em uso.

## How it finds the launcher / Como descobre o launcher

It is **not artificial intelligence**, only simple rules, and it can be wrong. It says how sure it is
("(likely)" / "(guess)" under the name).

Não é **inteligência artificial**, são só regras simples, e pode errar. Ele mostra o quanto tem certeza
("(provável)" / "(palpite)" embaixo do nome).

1. `-Dnucleo.launcher=plag` (or `tokito`): the Plag / Tokito launchers say their own name. Sure.
2. `-Dminecraft.launcher.brand`: the name every launcher is supposed to send to the game.
3. Folders: the launchers for phones keep the game inside their own app folder
   (`com.plag.launcher`, `com.movtery.zalithlauncher`, `net.kdt.pojavlaunch`, `com.tungsten.fcl`, ...);
   the ones for PC leave their name in the folders (`PrismLauncher`, `.minecraft/runtime`, `ModrinthApp`, ...).
4. Environment variables of a family of launchers (`POJAV_*`, `FCL_*`, `INST_*` of Prism / MultiMC).

The tags are drawn by the mod (letters on a color). They are **not** the official logos of those launchers.

## Folders / Pastas

| Folder | What |
| --- | --- |
| `common/java` | Shared code, plain Java 8, no game classes: the list of launchers, the detection and the panel. |
| `common/test` | Tests that run without the game (and draw pictures of the panel). |
| `fabric-1.21.11` | Fabric, Minecraft 1.21.11 (needs Fabric API). |
| `fabric-26.2` | Fabric, Minecraft 26.2 (needs Fabric API). |
| `forge-1.8.9` | Forge, Minecraft 1.8.9. |

Each version only has to write five small things (`NucleoPainter`): fill a rectangle, draw text, measure text,
screen width and screen height. Everything else is the same code.

## Build / Compilar

Everything is built by GitHub Actions (`.github/workflows/nucleo-mod.yml`). On the `plag` branch the jars are
published in the release `nucleo-latest`. Only the versions that really built are there.

Tudo é compilado pelo GitHub Actions (`.github/workflows/nucleo-mod.yml`). Na branch `plag` os `.jar` vão para o
release `nucleo-latest`. Só as versões que realmente compilaram aparecem lá.

## Options / Opções

* `-Dnucleo.hide=true` hides the panel.
* `-Dnucleo.lang=pt` / `en` chooses the language (the launcher sends its own).
