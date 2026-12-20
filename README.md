# Litematica fixer (Fabric, Minecraft 1.21.11, client-side)

Auto-fisher for the bar minigame: casts, waits for the bar, reels in the instant the marker
touches the green zone, then casts again.

## Use
Hold your fishing rod, then run `/lfix` (toggle). `/lfix lead <ms>` tunes latency compensation
(default 50). Reeling too early -> lower it; too late -> raise it. `/lfix status` shows state.
Opening any GUI pauses it.

## Build the jar
**Option A - no local setup:** push this folder to a GitHub repo; the Actions tab builds the jar
(artifact: litematica-fixer-jar).

**Option B - locally:** install JDK 21 + Gradle 8.14+, then `gradle build`.
The jar lands in `build/libs/litematica-fixer-1.0.0.jar` (not the `-sources` one).

Put the jar in `.minecraft/mods` with Fabric Loader and Fabric API for 1.21.11.

## How it works
Every frame while a hook is out, it reads the finished frame, finds the green zone by colour,
tracks the white marker on that bar row, and predicts where the marker will be in `lead` ms.
Detection logic (`BarDetector`, `ReelTrigger`) was tested against a recording of the minigame.
