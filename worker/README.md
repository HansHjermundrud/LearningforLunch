# Antonio's local lesson worker

The persistent entry point is `bridge.py`. It accepts compact JSON lines, binds to a single profile and visit, and uses one lesson worker while the reader handles cancellations. The [playtest guide](../docs/spain/ANTONIO-PLAYTEST.md) covers authentication, request limits and read-only profile links.

The game uses Python 3.12 and one private profile per singleplayer world. The worker reads a bounded JSON request from standard input, uses the shared Learning for Lunch engine through the local bridge and returns JSON. No listening server is required. The profile stores attempts, assistance, pending work and review dates outside the world. Preserve the entire instance's vecino directory. Never merge profiles or copy terminal learner data into a game profile. If a save fails, close the game and make a backup before diagnosing recovery.

## Learning for Lunch evidence

Every sync, question and answer projects `teachingLevel` and `priorityWords` from the world's saved Learning for Lunch attempts and review schedule. The worker starts with the selected preset. It checks up to 12 recent first attempts, grouping by visit, word and skill. Promotion requires successful independent retrieval across visits and words. Advanced also requires independent requests or explanations on multiple words. A guided success cannot establish independent mastery.

Priority follows the engine's ordered due list, then skills needing repair, then opportunities to transfer what the learner knows. The client compares eligible actions that actually happened. The five original actions and 145 additional rules span three cumulative tiers of 81, 141 and 150. Their preset minimum intervals are 3 minutes, 90 seconds and 1 minute. For a generic `activity` request, `word` identifies the objective. The provider receives no assertion about which specific action occurred.

## Optional speech

The world tutorial enables automatic speech speed. Beginner, Intermediate and Advanced use −3, −1 and 0 respectively. A fixed rate under **Antonio → Speech speed** overrides automatic changes. **V** or **J → Replay last** repeats the latest spoken line. **J → Replay phrase** and **Slow** play the selected phrase. The answer screen has its own Replay button. Type your answers. No microphone is needed. In pause settings, **Speech & Codex → Test voice / Retry** checks local synthesis. Check quiet mode and volume if the test is silent.

A separate local worker keeps the voice model loaded between lines. New lines wait for the current one to finish. Dismissal, quiet mode, immediate danger and leaving the world cancel playback. Normal movement and swimming leave audio running. A configured model that cannot load leaves captions available and reports an error. Check the model, matching JSON and Python environment before retrying.

The [playtest guide](../docs/spain/ANTONIO-PLAYTEST.md) describes the dedicated Python environment and local Spain Spanish Piper model. On Windows the mod detects that install under `%LOCALAPPDATA%\LearningForLunch\piper` when neither voice environment variable is set. Windows uses winsound for Piper playback and Linux requires aplay. Without a model, Windows checks SAPI and OneCore and macOS uses Mónica. Automated client tests set `VECINO_RENDER_ONLY=1` to check PCM output without playing sound.

## Optional Codex

Sign into the installed Codex CLI normally. Put the native executable on PATH or set VECINO_CODEX to its absolute path. Do not provide an API key to the mod. Enable Codex in Speech & Codex and use Test connection. A probe uses one call. The limit applies during the current world visit. Use zero to prevent calls.

With consent, live questions send the action category, target concept, English objective, exercise mode, level, recent activity labels and bounded learning summaries. These include recent word outcomes, assistance, misconception categories, review status and aggregate counts. The model uses this evidence to adjust examples, clues and corrections within the chosen objective. Beginner keeps English instructions and bilingual examples. The engine validates and saves evidence locally.

Sending typed answers for model assessment or questions for ungraded chat requires the separate **Send free text** opt-in. Never type personal information into an answer. Requests use temporary directories, fixed arguments, an output schema and a deadline. A missing CLI, timeout or invalid response can fall back to a local question. If assessment is unavailable, the worker can preserve the open question for retry. Free-form explanations need live assessment. Subscription limits may apply.

## Test

From the repository root run `python -m unittest discover -s worker -t . -v`. Test profiles are disposable. Provider fixtures exercise the protocol without claiming a live model connection.
