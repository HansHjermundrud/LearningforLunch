# Stage 2B development log

## December 22 pacing and voice

The final automated natural survival run in dec22natural.log passed all seven signed-in turns including a correction, clarification and assisted success. The updated screenshots and transcripts stay in the private ZIP.

The default new-topic interval is 90 seconds. Existing settings are preserved on load. The HUD timer, quiet Resume prompt and early R continuation are presentation changes. Saved grading evidence remains in LFL. The private launcher selects a dedicated local Piper environment with the davefx Spain model. Setup is in ANTONIO-PLAYTEST.md. The former eSpeak playback fallback has been removed.

Local logs under .devtools include dec22craft.log (grouped crafts, combat and movement), dec22offline.log (timer, resume, persistence and server tests), dec22neural.log (57 worker tests) and dec22piper2.log (build, package verification, live assessment, silent synthesis and cancellation). A first attempt to configure the test environment through Loom failed. The environment is now set on the Gradle client test task. Check the private preview manually for voice preference. No new gameplay systems added.

## December 21 playtest follow-up

Answer and chat panels include an animated portrait. Hide Antonio persists across restarts and H dismisses an individual caption. The owner's launcher configures a user-local eSpeak NG fallback for speech, including live teaching. See .devtools/portrait.log and .devtools/portraitFinal.log for automated layout, duration, saved preferences, real Codex playback and package checks. The running game needs a restart. Human listening remains outstanding.

The J panel now reads totals, last outcome and skill progression from LFL attempts. R distinguishes ungraded chat from an active exercise. First crafts use per-world vanilla statistics. The animated HUD stays visible through ordinary movement and separates assessment feedback from the saved outcome. The local cap defaults to 1,000 with live access still opt-in.

Local disposable test logs under .devtools include craft3.log (staged combat, sprint jump, first craft, J), progresslive.log (authenticated one-word recall and automatic request), progressfull.log (offline recovery, Practice now, build, package and two server tests). The chat equation follow-up uses eqBuild.log and workerFinalEq.log. The private launcher remains Play Spanish Minecraft.cmd. Continue owner testing in 2B.

## 2B.1 verified on the Windows desktop

Work on spanish-minecraft-mod only. Local recovery branch recovery/antonio-2b-0bd8b83 preserves the Stage 2A baseline. No new Minecraft release. The existing game still uses the Stage 2A worker.

### Resume here

On Windows with Python and an eligible signed-in ChatGPT Codex installation, double-click **Check Antonio Codex.cmd** in the project root. Alternatively run `python -I -X utf8 worker/check_connection.py --report`. This may consume Codex allowance. The synthetic log-cutting example uses no learner state or save files. No separate API key is needed. Do not copy auth files into the project.

Inspect the timestamp and status in the ignored `.devtools/2b-check.json`. A fresh live result must include a meaningful question about wood and an indirect hint. Inspect both before recording proof. A failed command may leave an older report. Authentication required means check the regular Codex login. A usage limit means wait for allowance. Connection failure can also indicate an invalid model response. No failure counts as live proof.

### Evidence and limitations

- Installed Codex CLI 0.179.0 reports a ChatGPT login. Local schema generation succeeded. References include [App Server](https://developers.openai.com/codex/app-server/), [authentication](https://developers.openai.com/codex/auth/) and [noninteractive execution](https://developers.openai.com/codex/noninteractive/).
- Real unsigned CLI in a disposable home initialized and returned auth_required through the Windows launcher. No inference.
- In the restricted development session both signed-in App Server startup and exec's in-process server failed with Windows access denied (OS error 5) before inference. The specific denied resource is unconfirmed. The separate desktop check succeeded on App Server in 4,156 ms. The real synthetic turn asked “You cut down a tree. What's the Spanish word for wood?” and hinted “Think of the material used to make a table or a chair.” The isolated regression run passed 78 core tests with one GCC skip and all 34 worker tests.
- Team A implemented and independently tested the protocol using doubles. The Python caller must run off the client thread. It owns one ephemeral session, allows a single outstanding request, rejects server tool and permission requests and validates JSON. The diagnostic tries exec only after a pre-submission connection failure and a ChatGPT login check. Exec errors are generic. Full live tool isolation still needs verification.
- No Minecraft playtests, human tests or live language assessments for 2B yet.

### Ordered remaining gates

1. Complete on desktop. This development sandbox still cannot start authenticated turns directly.
2. Team B should unify the worker and terminal tutor operations. Check scripts/tutor.py prerequisite and assessment rules against worker/worker.py word selection, literal evaluation and translation levels. Verify persistent LFL evidence using a disposable profile.
3. Team C should replace per-request Lessons process launches with an asynchronous persistent bridge and prove an actual gameplay question.
4. Verify replies, feedback and adapted follow-up in game.
5. Restart and verify progress, assistance and pending state.
6. Team D should independently verify normal survival, all twenty requested scenarios, regression suites and packaging. Separate simulated and live evidence. Stop before Stage 2C.

## 2B.2 verified through Check Antonio Lesson.cmd

A signed-in Windows run used three real App Server turns and a disposable LFL profile. A synthetic log of that interaction follows.

- Antonio asked “¡Que no se ve nada! How do you say torch in Spanish?”
- The test submitted “Para iluminar la cueva, llevo una antorcha en la mochila.”
- Antonio replied “«Antorcha» es justo la palabra. ¡Espero que no la lleves encendida en la mochila! 😂”
- Reopening LFL under a new session and replaying the answer preserved the revision. The next question used that pass from history and asked “¡Otra cueva a oscuras! How would you ask me for a torch in Spanish?”

This was an automated Python test. Minecraft restart and human gameplay are outstanding. 34 worker regression tests and six additional simulated learning-loop tests passed. The restricted environment still cannot access Windows Credential Manager for Git pushes. Next gate is 2B.3.

## 2B.3 awaiting a live Minecraft HUD check

Local commits 6e6312a and 1633680 cover the first two proofs. The integrated server supplies statistics to GameplayContext twice per second. ActivityHistory combines actions and holds up to eight recent event summaries. Five actions can prompt questions. Other recorded activities only provide context. No chat or coordinates are included. Antonio defers prompts during danger. Lessons sends compact JSON lines on a background executor. One Python process is bound to a profile and session. App Server starts lazily and uses an ephemeral thread. A pre-submission startup failure can fall back to ChatGPT-authenticated exec. The packaged Python bridge reuses the existing LFL state and SRS scripts.

With a signed-in Codex CLI available, run Gradle task runClientCheck with -PliveCheck in minecraft. This creates a disposable world and profile, stages a log and harvests it via the integrated server. Look for the Live survival HUD log line and inspect the live-wood screenshot. No client test should use an original world. This test stops before answering. For the next gate explicitly enable Send free text in the test profile.

The initial client integration exposed pretty-printed JSON being split across lines. The fix serializes each request as one compact line. Team D review also prompted a bounded shutdown grace period, package import isolation, accounting for skipped questions and a consent and budget check for explanation questions.

Outstanding scope includes live HUD and answer proof, full process restart, natural continuous survival, explicit LFL profile linking, more flexible teaching opportunities and conversation, cancellation of stale turns, and the complete scenario matrix. No Stage 2C work.

### Verification on 2026-12-21

- Passed all 42 worker tests and both server tests. Fresh Fabric build and isolated JAR verification passed. The automated offline survival client completed all 16 phases including a real server harvest of a staged log, J, R, ignore, Escape, world reload and answer. This was a world reload within the process. The first question screenshot was early, so the capture now waits ten visible ticks. The offline screenshot timing change still needs a repeat run.
- Live client reached the staged log harvest and correctly failed the live-only assertion with connection_failure. The restricted session could not start signed-in Codex. Local evidence is in .devtools/b3live2.log. The desktop fallback on this machine is .devtools/Check Minecraft Live.cmd with output .devtools/b3desktop.log. Confirm both the live log line and HUD capture before advancing. No human gameplay or full-process restart has been verified.

## 2B.3 verified on 2026-12-21

After the permission change, the approved live Fabric client test on 09ef419 passed in a disposable survival world. A staged oak log harvested through vanilla server logic produced the live question “¡Vaya leñador! How do you say wood in Spanish?” in 6.105 seconds. The inspected live-wood screenshot shows Antonio, R and Live Codex. Local log .devtools/b3approved.log. Automated test only. Git push through 09ef419 succeeded. Next gate is 2B.4, in-game semantic grading and adapted follow-up.

## 2B.4 verified on 2026-12-21

Automated Fabric client with an independent disposable profile, staged oak log and real authenticated turns. The first question asked for wood. The harness opened R, typed “Para fabricar una mesa necesito madera.” and pressed Enter. LFL recorded an independent pass. Live feedback appeared on the HUD. The next automatic live question asked “¡A ver, carpintero! ¿Cómo me pedirías «wood» en español en una frase corta?” without the harness invoking the bridge directly. Local evidence is in .devtools/loop1.log and the screenshots under minecraft/build/check-04a3799d-6443-4e61-9ebc-ac16773a491c/client-check. Next verify full JVM restart, hint and assisted grading.

## 2B.5 verified on 2026-12-21

The first new client process restored the wood level and the exact pending request, used Hint and exited. The second process restored the same request. A real Codex assessment of “¿Me das un poco de madera, por favor?” passed and LFL capped quality at 2 with independent=false. Both launches used copies of disposable worlds and profiles. See .devtools/restart1.log and .devtools/restart2.log. This verifies full process restarts within a day. Multi-day scheduling is covered separately with simulated dates.

## 2B.6 verified for private playtesting

On 2026-12-21 an automated survival client walked to a naturally generated tree on seed 1 and completed seven signed-in Codex turns including an incorrect word, correction, clarification and a polite request. Earlier 2B.4–5 verification is in 0e563bb. After cancellation and context summary changes, a fresh live client repeated the independent sentence and adaptive transfer. The exact packaged Python runtime also passed a live translation and torch prompt. Additional staged client runs verified zero budget, combat interruption, stone and torch actions. Local logs are natural1.log, finalLoop2.log, combatB.log and stageBfinal.log in .devtools.

Read ANTONIO-PLAYTEST.md for installation and limitations and ANTONIO-TESTS.md for the scenario matrix. Private outputs are Spanish-Mod-2B.zip and Spanish-Mod-2B/ at the project root. They include private artwork and must stay outside Git. No human testing was performed. The next action is owner playtesting. No Stage 2C work.
