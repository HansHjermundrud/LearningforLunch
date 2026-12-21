# De guiri a vecino · private playtest

A singleplayer Fabric mod for Minecraft Java 1.21.1. This build uses personal artwork and is for the two owners. Keep the JAR private. It contains no Minecraft installation.

## Install

1. Create a separate launcher instance and game directory for Java Edition 1.21.1 with Java 21 and Fabric Loader 0.16.14. Use a **new world** with this instance. Leave existing saves in their original directories.
2. Put Fabric API 0.116.6+1.21.1 and `vecino-0.1.0.jar` in that instance’s `mods` folder. Do not unzip the JAR. The worker and local art are inside. Do not install Learn or Die.
3. Install Python 3.12. Windows needs `python.exe` and macOS/Linux need `python3` visible to the launcher. Alternatively set `VECINO_PYTHON` to the full path of the interpreter before starting the launcher. No pip dependencies or account keys are required. Use a separate instance directory per owner.
4. Start singleplayer in English. If the lesson worker is unavailable, play continues. Fix the Python path, restart the launcher and choose **Sync**.

## First visit

* **J** opens the journal. **K** toggles quiet reminders. Change these keys and bind dismiss or settings in Controls. Settings also opens from the pause menu. Later or Escape leaves a question open. The journal does not pause survival. Find a safe spot.
* For a mine encounter, place a lantern with clear space nearby. Face it, press J and choose **Call Inés**. Alternatively start at an outdoor bell with open ground. Aim at it and choose **Invite here**. The first successful bell invitation selects the square for this world. It adds neighbours without replacing blocks. It can also be your own bell. Locate bell shows its coordinates. Invitations at the same bell fill unused slots. The miner is unique, so she stays at the mine if invited there first.
* Face Inés within five blocks and press J. Right-click still trades. With three ordinary torches in hand, choose **Practise**, **Private clue**, type **antorcha**, and choose **Answer**. Return with **Back** and choose **Give ×1**. Only the gift takes an item. Check for two torches after saving, quitting and reopening. Her thanks are separate from Antonio’s private assessment.
* Away from locals, use **Find word** to search in either language or **In hand** for a mapped item. Open **Word book** for examples and recall. Choose **Review** for due material. The bank has 220 concepts. A preview or substantial clue counts as assistance. A correct assisted answer scores at most 2/5. A skipped question is ungraded. Use **I don't know** for explicit zero. Independent successes on separate sessions and later scheduled reviews change individual labels. Two clear misses across sessions bring help back. Pins keep both languages visible.
* Try baking with Vera, visiting the potter and listening to Nico. All nine items can be traded for emeralds and crafted without completing lessons. For a tortilla, combine egg and baked potato. For a guitar use oak planks, a stick and two strings. Look up or down as you play. All recipes are shapeless. See [recipe data](src/main/resources/data/vecino/recipe).
* **Letters** is optional. The family letter is fiction. Its historical notes use the [Museo Reina Sofía archive](https://guernica.museoreinasofia.es/en/contextos/bombing-gernika-6211) and [Congreso de los Diputados](https://www.congreso.es/es/cem/const1978). Banter and mock pranks are separate, optional scenes. They never take gear.
* Voice and model use are off by default. See [worker configuration](../worker/README.md) for ordinary Spanish speech and explicit provider opt-in. Captions and typing stay available. Do not use private chat, recordings or keys as lesson input.

## Backup and recovery

Close the game completely. Back up both the instance’s `vecino/` directory and its matching `saves/<world>/` directory together. Keep these private. The former contains player settings, opaque profile links, typed attempts and review state. The latter holds the village ledger, actors, player receipt tags and inventory. Updates replace only the previous mod JAR in the test instance. Keep its backup until the new version has been checked.

Use **Undo changes** during a settings visit to revert preferences. For a full reset, create a new instance with a new world. Keep the old directories. For recovery, restore the matched backup into a separate instance with the same mod version. A pending journal can resume with Sync. An uncertain item transfer is suspended to prevent a duplicate charge. Never clear tags, edit receipts or mix separate snapshots to force a retry. Removing the mod can remove its blocks and items from a save.

## Local development

Use JDK 21, Python 3.12 and the checked-in Gradle 8.12.1 wrapper. The owner’s extracted `Spain-Handoff/Antonio` must be beside `minecraft/` in the repository root. The original ZIP and reference material stay off the classpath. First build requires network access to fetch dependencies.

From this directory in PowerShell

```powershell
.\gradlew.bat build
python verify_package.py build/libs/vecino-0.1.0.jar
.\gradlew.bat runClient
```

On macOS or Linux

```sh
./gradlew build
python3 verify_package.py build/libs/vecino-0.1.0.jar
./gradlew runClient
```

To create a private package with checksums, the guide and the nine recipe files, run `python package_playtest.py` (Windows) or `python3 package_playtest.py` (macOS/Linux) after building. Extract the resulting ZIP from `build/distributions` and install only the JAR with Fabric API.

The launcher uses the local development directory `minecraft/run/`. Use only disposable development saves. Automated tasks `runGameTest` and `runClientCheck` use test-only entry points under `src/gametest`. Never aim them at a personal instance. The [Fabric testing guide](https://docs.fabricmc.net/1.21.1/develop/automatic-testing) describes the testing framework. See [progress](../docs/spain/PROGRESS.md) for results and open limitations.

## Owner playtest

Each owner should spend an hour on their own survival goals in a separate test world. Note interruptions while building, mining, sorting and fighting. Try changing help mid-question and returning after a break. Record a word recalled unaided and whether you chose to go back to the village. Keep personal response logs local.
