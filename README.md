# AntiView (Fabric, Minecraft 1.21.11, client only)

When an indicator that you are being viewed appears: `/roll` -> wait for world change -> `/is`.

## Before you use it
- **Rules:** auto-command mods may not be allowed, and staff may spectate to check for cheating. Ask MergeMC staff first.

## Detection: what is and isn't possible
- A vanilla-protocol server never tells you whose camera is on you, and spectator entities are not sent to non-spectators.
- MergeMC runs a 24/7 stream (MergeTV) whose camera bot tours online islands. How or whether it notifies the viewed player is unverified.
- **Main detector:** the sidebar line `Spectators: N` (`viewerPattern`). It triggers when N goes above 0.
  If it does nothing, `/antiview capture on` logs the sidebar text so the pattern can be fixed.
- Backup indicators:
  1. Server text (chat, action bar, title, subtitle, boss bar) matching `messagePatterns`. **The defaults are guesses.**
  2. A name in `watcherNames` switching to spectator in the tab list, or appearing as a visible player near you.
     A bot that stays in spectator the whole time will NOT trigger this.
- If the server gives no signal, no client mod can detect the viewing. Ask staff for a camera opt-out instead.

## Find MergeMC's real indicator (do this first)
1. `/antiview capture on`
2. Have a friend view you (or wait for the stream to show your island) and note the time.
3. `/antiview capture off`, then search `logs/latest.log` for `[capture]` around that time.
4. Put a matching regex in `config/antiview.json` -> `messagePatterns` (start it with `^` so other players
   cannot easily fake it), or `/antiview watch <name>`. Then `/antiview reload`.

## Build
**Without installing anything:** create a GitHub repository, upload this folder's contents (make sure
`.github/workflows/build.yml` is included; hidden folders are easy to miss), open **Actions**, wait for
the `build` run, and download the `AntiView-jar` artifact (a zip holding the jar).

**Locally:** install JDK 25 (the jar itself targets Java 21) and Gradle 9.5.1, then run `gradle build`. Jar: `build/libs/antiview-mc1.21.11-1.1.0.jar`.

## Install
Remove any AntiView jar built for another Minecraft version from `mods` first.
Install Fabric Loader 0.19.3 or newer for 1.21.11 (fabricmc.net/use/installer), then copy the jar into
`.minecraft/mods`. Fabric API is not needed.

## Commands (handled locally, never sent to the server)
`/antiview on|off|status|test|capture on|off|watch <name>|unwatch <name>|reload`

`test` runs the real sequence once.

## Behaviour
- `/is` is sent only after the server actually changes your world, plus 1.5 s settling.
- No world change within 15 s: `/is` is not sent and you are told why.
- `/is` is retried once if the return is not confirmed.
- The same viewer triggers once; it re-arms after 3 s with no viewers. At least 5 s between rolls.
- Active only on `mergemc.net` (`serverHosts`).
- A viewer appearing while you roll manually will trigger too; `/antiview off` to prevent that.
- Unknown: whether `/is` keeps or discards the pending preview. If `/is` does not work from a preview,
  try `"returnCommand": "roll stop"`.

## Test the sequence logic (any JDK)
    javac -d out src/main/java/net/antiview/core/*.java test/SequenceTest.java && java -cp out SequenceTest
