# Antonio • private Stage 2B playtest

## Install once

1. Use Minecraft Java 1.21.1 with Java 21, Fabric Loader 0.16.14 or newer and Fabric API 0.116.6 for 1.21.1. Use a separate game directory and a new single-player survival world. Keep original saves backed up, especially worlds from versions with custom items.
2. Put only the supplied vecino JAR in that instance's mods directory alongside Fabric API. Remove older copies of the mod from this test instance. Never put the ZIP or Python scripts in mods. Keep the artwork private.
3. Install Python 3.12 and the native Codex CLI. The tested Windows CLI version was 0.179.0. Sign in with an eligible ChatGPT account using `codex login` if needed. Check with `codex login status`. No API key is required. See [authentication](https://developers.openai.com/codex/auth/).
4. Restart the launcher after changing PATH. If the launcher cannot find either program, set VECINO_PYTHON and VECINO_CODEX to absolute executable paths before launching. Use codex.exe on Windows. Batch wrappers are rejected.
5. Enter the world. Open Escape → Spanish settings → Speech & Codex. Enable Codex for online questions and **Send free text** for live semantic grading and chat. Test connection uses one request. Choose a budget, then Done. The preferences persist. No terminal is needed during play.

## Play

Antonio reads questions, hints, feedback, chat replies and first-craft vocabulary through local speech. Use **Speech & Codex → Test voice** and check Voice, Volume and Quiet. Playback uses the system sound output independently of Minecraft's master volume. H dismisses the caption, but audio already playing can finish.

On Windows the worker tries Spanish (Spain) voices through SAPI and OneCore. The owner's development launcher also sets VECINO_ESPEAK_DIR to a local installation of espeakng-loader 0.2.4. For another machine, install a Spanish (Spain) voice or configure that environment variable to point to the trusted espeakng_loader folder containing espeak-ng.dll and espeak-ng-data before starting the launcher. The ZIP contains no voice binaries. The fallback voice is synthetic and pronounces English with Spanish phonetics.

Chop a tree after joining. When Antonio asks, press **R**, type a reply and press Enter. Try a word or a complete sentence. Ask why, request a translation, or use Hint. Escape dismisses the answer screen without grading. R resumes it. With no pending task, R opens **Ask Antonio · Ungraded**. Chat can help with a translation like “madera = wood” without awarding credit.

**J** opens progress and stays open until you press J again, dismiss it, or select an action. Choose **Practice now** to earn credit or **Resume question** to continue. The panel shows attempts this visit, reviews due, distinct words tried, correct answers with and without help, and your last saved result. The three segments for the last word track naming it, asking for it and explaining its use. A guided success counts separately. Use the arrow keys to browse recent phrases. **K** toggles quiet mode. Rebind controls under De guiri a vecino.

**H** dismisses the current HUD message. It keeps an unanswered exercise available through R. If H was already taken, bind Dismiss Antonio in Controls. Use **Hide Antonio** on the response screen to hide his portrait there and on the HUD. Messages still appear. **Show Antonio** restores the portrait.

Running and jumping keep the caption visible. Choose a duration up to 30 seconds. Menus and hiding the HUD pause that timer. A new automatic message waits until the previous one finishes. Antonio reacts to a first craft once per player and world using vanilla statistics. Close the crafting screen and allow any previous message to finish. The default pace allows a new activity about every five minutes. A successful live answer can start a related question after the feedback finishes and at least seven seconds have elapsed. After help or correction, expect about 30 seconds before another attempt. Generation takes additional time. Antonio waits during danger.

The default local limit is 1,000 calls per visit. Existing settings persist. Change **Call limit** in Speech & Codex, where you can check connection status, usage and latency. Live questions and free-text sending are opt-in. Leave two calls for a new question and its assessment. Subscription limits still apply and may be reached much sooner. Offline questions are labeled. An unavailable semantic assessment may need a retry. Offline practice accepts a limited set of forms.

## Privacy and profile linking

The game stores settings in vecino/settings and LFL records in vecino/profiles under the instance directory. Back up the entire vecino directory before moving an installation. The UUID in the player's settings identifies the matching Minecraft profile. Never share profiles, settings or credentials.

For an optional read-only link, close Minecraft. From the extracted package directory run the following once with both actual folder paths. The first points to an existing Minecraft learner UUID directory. The second points to an LFL project root that contains state/state.json.

```powershell
python -I link_profile.py "C:\Game\vecino\profiles\YOUR-UUID" "C:\MyLFL"
python -I link_profile.py "C:\Game\vecino\profiles\YOUR-UUID" --unlink
```

Use the second command only to disconnect. A link reads up to three recent outcomes for matching objective IDs in Spanish or Español topics. It never merges histories, edits the linked profile or imports notes. A different ID scheme yields no matching context.

## Architecture and limits

Minecraft polls integrated-server statistics twice per second. A bounded list holds eight activity summaries. Confirmed log and stone harvests, torch placement, chest opening, eating bread and first crafts with vocabulary entries can start lessons. Other first crafts use local Spanish item names where available. Farming, building, travel, damage, weather and day changes add context. Multiplayer tutoring is disabled.

A background queue talks over JSON lines to one isolated Python process per visit. The bundled LFL engine owns the plan, attempts, hints, assisted-credit cap, review dates and pending questions. The Minecraft adapter selects objectives from a fixed vocabulary plan and moves from naming to requests to explanations based on independent evidence. It uses LFL state and scheduling operations directly. It does not reproduce the entire interactive terminal curriculum or its document preparation and note workflow.

The bridge starts an ephemeral [Codex App Server](https://developers.openai.com/codex/app-server/) thread on demand. A pre-submission connection failure can use [codex exec](https://developers.openai.com/codex/noninteractive/) after checking ChatGPT sign-in. It uses a temporary working directory, read-only sandbox, tool restrictions and structured output checks. Questions, recent activity codes, learning summaries and opted-in replies go to Codex. The tutor cannot issue game commands. Live speech synthesis is separate from the text tutor. Voice availability depends on local setup.

This build targets private single-player testing. Quality and latency vary. Incorrect model judgments are possible. A reconnect rebuilds learning context from LFL, not the full chat transcript. A late committed question can remain available through R. Once a request has been submitted, cancelling it may still consume allowance.
