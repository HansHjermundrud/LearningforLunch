# Antonio • private Stage 2B playtest

## Install once

1. Use Minecraft Java 1.21.1 with Java 21, Fabric Loader 0.16.14 or newer and Fabric API 0.116.6 for 1.21.1. Use a separate game directory and a new single-player survival world. Keep original saves backed up, especially worlds from versions with custom items.
2. Put only the supplied vecino JAR in that instance's mods directory alongside Fabric API. Remove older copies of the mod from this test instance. Never put the ZIP or Python scripts in mods. Keep the artwork private.
3. Install Python 3.12. Offline lessons and local speech work without Codex. For optional online tutoring, install the native Codex CLI and sign in with an eligible ChatGPT account using `codex login` if needed. Check with `codex login status`. No API key is required. See [authentication](https://developers.openai.com/codex/auth/).
4. Restart the launcher after changing PATH. If the launcher cannot find either program, set VECINO_PYTHON and VECINO_CODEX to absolute executable paths before launching. Use codex.exe on Windows. Batch wrappers are rejected.
5. Enter the world. Antonio pauses the game while you choose your Spanish level. Listen to the sample, try **Replay voice** or **Back**, then choose **Start playing**. Escape on the first page picks Beginner. Each new world starts with its own tutorial and progress.
6. For optional online questions, open Escape → Spanish settings → Speech & Codex. Enable Codex for online questions and **Send free text** for live semantic grading and chat. Test connection uses one request. Choose a budget, then Done. These preferences persist for this world. No terminal is needed during play.

## How the lessons adapt

The tutorial sets your starting level. Press **J** to see the current teaching level. Antonio uses the Learning for Lunch (LRL) records for this world, including earlier visits. He checks up to 12 recent first attempts, counting each word and skill once per visit. Repeating a correction several times in one sitting cannot raise your level.

Progress from Beginner takes at least five checks and 80% independent success. Advanced takes at least eight checks and 87.5% independent success, including requests or explanations for two different words. Moving up requires independent successes on at least three words across at least two visits. Repeated difficulty can bring back simpler tasks. With online tutoring enabled, Codex uses the current level, recent successes, help and misconceptions to choose clues and examples for each turn.

For one word, first name it, then ask someone for it, then explain its use. Beginner accepts clear minor spelling and article slips. A mix-up can earn a clue and a retry on the same question. Guided successes count separately. Beginner asks for two independent successes in naming and two in requesting before advancing. At other levels a minor slip also calls for another independent attempt. Free-form explanations require live grading.

If you choose Beginner, English support stays on as your level rises. Activity phrases and Spanish model sentences have English translations. Recall questions use English instructions so you still get to supply the Spanish answer.

## Play

| Starting preset | Auto speech | Reading time | Minimum interval | Review reminders | Eligible activities |
| --- | --- | --- | --- | --- | --- |
| Beginner (Gentle) | Very slow | 20 seconds | 3 minutes | 6 minutes | 81 |
| Intermediate (Steady) | Slower | 15 seconds | 90 seconds | 3 minutes | 141 |
| Advanced (Challenge) | Natural | 15 seconds | 1 minute | 2 minutes | 150 |

The teaching level determines eligible activities and automatic speech speed. Your chosen reading time and reminder settings stay in place as you progress. Change presets under **Learning**. **Antonio → Speech speed** cycles from **auto** through fixed rates −3 to +3, then back to auto. Selecting a preset restores automatic speed.

## Emotional reactions

After a respawn Antonio can point at you, hold his head and laugh with falling tears. Eating a cookie can bring out his sad face. Skeletons and zombies can get a burst of mock anger. These reactions use existing activity slots and do not grade your play. Choose Calm or switch Jokes off to skip them.

The local Piper voice varies pitch, timing and emphasis for laughter, sadness, mock anger, surprise and celebration. These are synthesized effects. Other system voices use rate changes only. Press V to repeat the latest line with its delivery.

## When Antonio appears

See the [complete activity list](ANTONIO-ACTIONS.md) for all 150 prompts in Spanish and English, grouped by level.

Try chopping a log, mining stone, placing a torch, opening a chest or eating bread. These five actions are available at every level. Another 145 activity rules cover mining, building, planting, using items, gathering, combat outcomes, interactions and travel. For example, beginners can mine coal, plant wheat or take a boat. Intermediate adds actions such as mining gold and trading with a villager. Advanced adds actions such as mining ancient debris. Travel counts completed stretches of 20 metres climbing or 50 metres swimming, riding, boating or gliding. Ordinary walking provides context.

Of the 150 activity rules, 57 can lead to a question and 93 offer a phrase alone. A new craft can also prompt a translation. For several first crafts at once, Antonio groups up to three translations on one card. A vocabulary item can lead to later practice.

**Learning → Tutor pace** sets the minimum interval between ordinary activity prompts. Choose off, 30 seconds, 1 minute, 90 seconds, 3, 5 or 10 minutes. A relevant action still has to happen. Antonio chooses one eligible action at a time, favouring due reviews, words needing repair and then skills ready for a new situation. Familiar words appear less often. A recent action near the end of the interval can appear once it ends. Reviews, first crafts, responses and follow-ups have separate timing. A question you leave unanswered stays open.

Under **Antonio**, try **Playful** for situational jokes, a mock pout and occasional teasing after a safe respawn. The portrait can nod, think, offer a hint or celebrate. Turn **Jokes** off to disable banter. **Calm** also removes the bouncing gestures. The portrait starts on the left so Minecraft's movement tip stays clear. **Side** moves it.

## Listen and replay

- **V** replays the latest spoken line, even after its caption fades. Replaying a visible spoken caption resets its reading timer. **J → Replay last** plays the same line.
- **J → Replay phrase** plays the Spanish phrase selected with the arrow keys. **Slow** repeats that phrase at the slowest rate. History playback is unavailable during a question to avoid revealing an answer.
- **Replay** by the answer box repeats the visible question or response. **J → Read feedback** pauses singleplayer so you can study and replay the last graded response from this visit when no question is open.
- Replay needs Voice on, positive Volume and Quiet off. Starting a new question blocks replay of an earlier solution. Replays use local audio and spend no Codex calls.

Antonio reads questions, hints, feedback, chat replies and first-craft vocabulary through local speech. Use **Speech & Codex → Test voice** and check Voice, Volume and Quiet. Playback uses the system sound output independently of Minecraft's master volume. H dismisses the caption and stops the current speech. Quiet mode, danger and leaving a world also cancel speech.

The development launcher uses the local [Piper davefx neural voice](https://huggingface.co/rhasspy/piper-voices/tree/main/es/es_ES/davefx/medium) for Spain Spanish. It works offline. English words can sound less natural. The preview WAV is optional. The ZIP excludes the model and its dependencies.

For another Windows machine, use Python 3.12 and run these commands once in PowerShell to install the isolated speech environment.

```powershell
$voice = "$env:LOCALAPPDATA\LearningForLunch\piper"
python -m venv $voice
& "$voice\Scripts\python.exe" -m pip install --only-binary=:all: piper-tts==1.9.2
& "$voice\Scripts\python.exe" -m piper_tts.download_voices --download-dir $voice es_ES-davefx-medium
```

Set VECINO_VOICE_PYTHON to the full path of that environment's Scripts\python.exe and VECINO_PIPER_MODEL to the full path of its es_ES-davefx-medium.onnx file in the launcher's environment. Keep the matching .onnx.json beside it. Restart the launcher. A configured model that fails to load leaves captions active and audio silent. Without a configured model, the Windows worker checks SAPI and OneCore for installed Spanish (Spain) voices.

## Answer and practise

When Antonio asks, press **R**, type a reply and press Enter. Try a word or a complete sentence. Use Hint if enabled. Escape dismisses the answer screen without grading. R resumes it. Choose **I don't know → Show answer** to record a missed check and reveal the answer. **Keep trying** preserves your draft. If an answer has already been saved when the connection fails, Antonio reads back the grade without submitting it again. If that check fails, R retries the sync.

When the caption shows **R Practice**, R starts a question on that topic. With no pending task or practice prompt, R opens **Ask Antonio · Ungraded**. Online chat can help with a translation like “madera = wood” without awarding credit.

**J** opens progress and stays open until you press J again, dismiss it, or select an action. Choose **Practice now** to earn credit or **Resume question** to continue. The panel shows attempts this visit, reviews due, distinct words tried, correct answers with and without help, and your last saved result. The three segments for the last word track naming it, asking for it and explaining its use. A guided success counts separately. Use the arrow keys to browse recent phrases and their item pictures. **Remove** hides the word and cancels its automatic practice for this visit. **Undo** brings the card back. Neither operation deletes learning records. **K** toggles quiet mode. Rebind controls under De guiri a vecino.

**H** dismisses the current HUD message. It keeps an unanswered exercise available through R. If H was already taken, bind Dismiss Antonio in Controls. Use **Hide Antonio** on the response screen to hide his portrait there and on the HUD. Messages still appear. **Show Antonio** restores the portrait.

**Antonio → Duration** sets the reading timer, from 3 to 30 seconds. The line at the bottom shrinks as time passes. Walking, sprinting, jumping, stepping off a ledge and swimming underwater keep the caption and voice going. Menus and hiding the HUD pause the timer. Combat, damage, fire and critically low air interrupt speech and temporarily hide the caption. The remaining reading time resumes once the immediate danger passes. Use V to hear the line again. When a question fades, a quiet Resume reminder lasts up to 30 more seconds. R still works afterwards.

When feedback shows **[R] Next**, press R to get the follow-up early or keep playing. Antonio normally allows five extra seconds beyond the reading timer before the next follow-up. After a correction or hint, allow at least 30 seconds for the help window. Actual response time varies. Antonio waits during danger.

The default local limit is 1,000 calls per visit. Existing settings persist. Change **Call limit** in Speech & Codex, where you can check connection status, usage and latency. Live questions and free-text sending are opt-in. Leave two calls for a new question and its assessment. Subscription limits still apply and may be reached much sooner. Offline questions are labeled. An unavailable semantic assessment may need a retry. Offline practice accepts a limited set of forms.

## Privacy and profile linking

Each single-player save has a random ID in `vecino-world-id.txt`. It points to `vecino/settings/worlds/<ID>.json` under the instance directory. The profile UUID there identifies the LFL records in `vecino/profiles`. A renamed save or backup with the same ID resumes the same lessons, including any unanswered question. A newly generated world starts fresh even if you reuse the name and seed. Earlier player-wide settings and records stay on disk. The first visit with this version starts a separate profile for each existing world.

Back up both `saves` and `vecino` while Minecraft is closed. Never share profiles, settings or credentials.

For an optional read-only link, close Minecraft. From the extracted package directory run the following once with both actual folder paths. The first points to an existing Minecraft learner UUID directory. The second points to an LFL project root that contains state/state.json.

```powershell
python -I link_profile.py "C:\Game\vecino\profiles\YOUR-UUID" "C:\MyLFL"
python -I link_profile.py "C:\Game\vecino\profiles\YOUR-UUID" --unlink
```

Use the second command only to disconnect. A link reads up to three recent outcomes for matching objective IDs in Spanish or Español topics. It never merges histories, edits the linked profile or imports notes. A different ID scheme yields no matching context.

## Architecture and limits

Minecraft polls integrated-server statistics twice per second. A bounded list holds eight activity summaries. Crafts outside the vocabulary plan use local Spanish item names where available. Farming, building, travel, damage, weather and day changes add context. Multiplayer tutoring is disabled.

A background queue talks over JSON lines to one isolated Python process per visit. The bundled LFL engine owns the plan, attempts, hints, assisted-credit cap, review dates and pending questions. The Minecraft adapter selects objectives from a fixed vocabulary plan and moves from naming to requests to explanations based on independent evidence. It uses LFL state and scheduling operations directly. It does not reproduce the entire interactive terminal curriculum or its document preparation and note workflow.

The bridge starts an ephemeral [Codex App Server](https://developers.openai.com/codex/app-server/) thread on demand. A pre-submission connection failure can use [codex exec](https://developers.openai.com/codex/noninteractive/) after checking ChatGPT sign-in. It uses a temporary working directory, read-only sandbox, tool restrictions and structured output checks. Questions, recent activity codes, learning summaries and opted-in replies go to Codex. The tutor cannot issue game commands. Live speech synthesis is separate from the text tutor. Voice availability depends on local setup.

This build targets private single-player testing. Quality and latency vary. Incorrect model judgments are possible. A reconnect rebuilds learning context from LFL, not the full chat transcript. A late committed question can remain available through R. Once a request has been submitted, cancelling it may still consume allowance.
