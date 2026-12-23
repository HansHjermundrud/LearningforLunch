# Antonio for Minecraft Java 1.21.1

See the [Stage 2B setup and configuration guide](../docs/spain/ANTONIO-PLAYTEST.md) and [test report](../docs/spain/ANTONIO-TESTS.md).

Antonio is a client-side Spanish tutor for singleplayer. The development branch keeps the mod ID and private profile directory `vecino` for continuity. The mod adds no items, blocks, recipes, entities, trades or world generation.

**Existing modded worlds can lose items.** On a disposable copy of an earlier test world, Minecraft kept the villagers and skipped unregistered item stacks and trades. After saving, the missing item references were gone from level.dat. Keep the original world and its compatible installation together. Never open your only copy with this build.

## Install and protect your worlds

1. Use Java 21 and a separate Fabric 0.16.14 instance for Minecraft 1.21.1. Install Fabric API 0.116.6+1.21.1 and the verified `vecino-0.1.0.jar` in its mods folder. Keep the private artwork local.
2. Install Python 3.12 and make `python.exe` on Windows or `python3` elsewhere available to the launcher. Alternatively set `VECINO_PYTHON` to the absolute interpreter path. See [speech and optional Codex setup](../worker/README.md).
3. Start a **new survival world**. Back up the complete instance, including `saves/` and `vecino/`, while Minecraft is closed. Keep the previous mod version with that backup. Test old worlds only as disposable copies. Minecraft can discard missing item stacks, blocks or offers when loading a save that used older custom content. Previously saved named villagers may remain. No migration deletes or rewrites entities.

## Play

Choose your Spanish level when you enter a world for the first time. The tutorial pauses the game and previews the voice. A new save gets its own progress. Backups of the same save keep the same identifier. Earlier player-wide profiles remain separate.

- **V** or **J → Replay last** repeats the latest spoken line, even after its caption fades. V restarts the timer on a visible spoken caption.
- **J** shows progress and your current teaching level. Browse with the arrows. **Replay phrase** and **Slow** play the selected Spanish phrase. **Read feedback** pauses the game for the last graded response. A pending question blocks playback of earlier solutions. J or Escape closes the card.
- **R** resumes a pending question or opens ungraded chat with a Review button when due. Answer in Spanish or request a hint. Escape or Later preserves the question. The game keeps running.
- **H** dismisses the caption and stops playback. **K** toggles quiet mode. Remap keys in Controls. Walking, sprinting, jumping and swimming keep the caption visible. Combat, damage, fire or critically low air suspend it until safe.
- **Escape → Spanish settings → Antonio** controls animated reactions, jokes, portrait placement and voice. Automatic speed follows the teaching level. Choose a fixed rate for manual control. Playful includes the signature pout and occasional respawn jokes. Calm reduces motion and skips banter. In expressive modes Antonio can point and laugh, steam with frustration, cry, startle or drift off. Local Spanish speech uses pitch and timing changes for each mood. Replay repeats the same delivery.

Chopping wood, placing a torch, opening a chest, eating bread and mining stone can all start lessons. Another 145 activity rules cover building, food, travel, combat outcomes and more. First crafts can also trigger translations. The Beginner, Intermediate and Advanced presets start with 81, 141 and 150 eligible activities respectively. Their minimum activity intervals are 3 minutes, 90 seconds and 1 minute. Beginner gets 20 seconds to read, the other presets 15 seconds.

Learning for Lunch tracks independent and assisted attempts across visits. Due reviews, words needing repair and skills ready for transfer get priority. Choosing Beginner keeps English alongside Spanish examples as you advance. Item labels can progress from English to bilingual to Spanish. Names you gave items stay intact.

Local practice works offline. Optional online questions require Codex. Grading typed responses online and ungraded chat also require **Send free text**. A failed generation can fall back to local practice. An unavailable live assessment may leave the question open for retry.

## Local development

From this directory use JDK 21, Python and the Gradle wrapper. The existing private artwork belongs under `../Spain-Handoff/Antonio/` with `skin/Antonio.png` and 24 expression PNGs under `popups/`. The build checks their dimensions. The release JAR embeds the private images and a small Python runtime. Do not publish it.

```powershell
.\gradlew.bat build verifyPackage runGameTest runClientCheck
# Stage 12 reactions in a disposable world and capture three frames of each.
.\gradlew.bat runClientCheck -PreactionCheck
.\gradlew.bat runClient
```

The server tests check vanilla trading, registries and crafting. The client check uses a fresh singleplayer installation under build and stages a single log for reproducible mining. To also test a legacy save, put a **disposable test fixture** with level.dat in `build/compat-fixture/` and add `-PcompatCheck`. The task copies the fixture into its unique test directory. Do not use a personal world. The original game directory and test directories are separate. See [verification record](../docs/spain/PROGRESS.md).
