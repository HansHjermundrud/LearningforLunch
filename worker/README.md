# Private learning worker

Python 3.10 or newer with the standard library is sufficient. Keep the bundled
worker, scripts and dashboard directories alongside one another. The worker
reads a single UTF-8 JSON request on stdin, returns one JSON response and exits.
It does not listen on a port. The default experience requires no model or key.

Each profile UUID identifies one learner across worlds. Keep the profiles root
outside Git and away from the original learning checkout. The profile contains
engine scripts, typed answers, attempts, scheduling data and session IDs.
Close Minecraft before copying the whole profile for backup. To start fresh,
select another profile UUID or move the old directory into a private backup.
Restore to the original location with the game closed. Never merge profiles.
After an interrupted write, retry sync. Native engine validation recovers a
journal only when its destinations match this profile. If sync still fails,
preserve the entire directory for diagnosis before restoring a known backup.
Do not edit a journal, change profile path during recovery or delete progress.

The game sends version 1 requests with canonical UUID strings for id, profile
and session. The actions are sync, ask, hint, answer and unknown. A question
requires a word ID. Hints and submissions require the current pending ID and
revision. An optional deadline is Unix time in milliseconds. The threshold
defaults to two independent sessions. Practice before the due date cannot
unlock Spanish. A correct answer with a hint counts as assisted. Typed answers
are matched to the curated Spanish spelling and aliases, ignoring case and
surrounding punctuation. Missing stress marks allow a retry. A later attempt
may be due even if the display has already switched to Spanish.

## Optional speech and dialogue

Speech runs locally. Windows needs an installed es-ES voice visible to
System.Speech in Windows PowerShell. macOS uses Mónica and Linux uses
espeak-ng with the Spanish voice. Caption playback still works if a voice
is unavailable. No microphone, audio upload or voice cloning is involved.

For generated dialogue, choose a provider in game and set environment
variables in the launcher environment before starting Minecraft. The API
must accept Chat Completions JSON and return a JSON object as assistant text
with line, language (en or es) and expression. The game falls back to the
authored line on invalid output, disconnection or timeout.

* Local mode uses VECINO_LOCAL_MODEL and VECINO_LOCAL_URL. For example
  http://127.0.0.1:8080/v1/chat/completions with an already running local
  server. Only numeric loopback addresses are accepted. Proxies and redirects
  are disabled. No key is sent.
* Hosted mode needs VECINO_HOSTED_MODEL, VECINO_HOSTED_URL (full HTTPS
  endpoint), VECINO_HOSTED_KEY and VECINO_ALLOW_HOSTED=yes. This can cost
  money. Use only with explicit approval and a trusted provider. Never put
  keys in game files, Git or chat.

The provider receives the authored line, selected character facts, scene,
short shared memory, up to 20 known words and the last three scene lines.
Only send game-authored scene data. Never pass private hints or player chat.
Generated lines are unverified dialogue. They cannot award items or grades.

Run offline tests from the repository root with
`python -m unittest worker.test_worker worker.test_voice`.
Provider and speech calls are mocked.
