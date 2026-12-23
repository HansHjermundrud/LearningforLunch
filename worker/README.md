# Antonio's local lesson worker

The persistent entry point is `bridge.py`. It accepts compact JSON lines, binds to a single profile and visit, and uses one lesson worker while the reader handles cancellations. The [playtest guide](../docs/spain/ANTONIO-PLAYTEST.md) covers authentication, request limits and read-only profile links.

The game uses Python 3.12 and one private profile per singleplayer world. The worker reads a bounded JSON request from standard input, uses the shared Learning for Lunch engine through the local bridge and returns JSON. No listening server is required. The profile stores attempts, assistance, pending work and review dates outside the world. Preserve the entire instance's vecino directory. Never merge profiles or copy terminal learner data into a game profile. If a save fails, close the game and make a backup before diagnosing recovery.

## Optional speech

The world tutorial sets a starting speech rate. Use Replay in the answer screen to hear the visible question or latest response again. Type your answers. No microphone is needed. In pause settings, Speech & Codex → Test voice / Retry checks local synthesis. Check quiet mode and volume if the test is silent.

The [playtest guide](../docs/spain/ANTONIO-PLAYTEST.md) describes the dedicated Python environment and local Spain Spanish Piper model. On Windows the mod detects that install under `%LOCALAPPDATA%\LearningForLunch\piper` when neither voice environment variable is set. Windows uses winsound for Piper playback and Linux requires aplay. Without a model, Windows checks SAPI and OneCore and macOS uses Mónica. Automated client tests set `VECINO_RENDER_ONLY=1` to check PCM output without playing sound.

## Optional Codex

Sign into the installed Codex CLI normally. Put the native executable on PATH or set VECINO_CODEX to its absolute path. Do not provide an API key to the mod. Enable Codex in Speech & Codex and use Test connection. A probe uses one call. The limit applies during the current world visit. Use zero to prevent calls.

With consent, a question sends the action category, target concept, English objective, difficulty, exercise mode and recent result categories to the provider. Sending a typed answer for model assessment requires the additional free-text opt-in. Never type personal information into an answer. Requests use temporary directories, fixed arguments, an output schema and a deadline. The engine validates and stores the result locally. A missing CLI, timeout or invalid response falls back to local questions or clarification. A subscription can have usage limits.

## Test

From the repository root run `python -m unittest discover -s worker -t . -v`. Test profiles are disposable. Provider fixtures exercise the protocol without claiming a live model connection.
