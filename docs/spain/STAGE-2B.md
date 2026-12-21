# Stage 2B development log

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
