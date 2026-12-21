# Standalone tutor checkpoints

## Stage 0

The clean starting tip of spanish-minecraft-mod and its origin tracking branch was 3fffb31. Local branch recovery/lfl-first-3fffb31 protects that commit. No pending merge or owner edits. Compared the shared base with origin/main and checked changes in the Claude instructions.

Removed an unused bridge import, two unreferenced helpers and the competing game-first entry point after independent review. The README links the private mod guide. Keep dashboard/bridge.py for the worker and package. It accepts one JSON request on stdin with CLAUDE_PROJECT_DIR pointing at the isolated project. Its raw output includes keys and paths. Keep tools for render.py and Claude hooks for existing clients. No tracked generated archives found. Notes now have Git exclusions.

Tests use disposable git archives in paths containing spaces and Å. Run python -m unittest discover -s scripts/tests -v and python -m unittest worker.test_voice worker.test_worker from their root. Add Git for Windows bin to PATH for Bash and set PYTHONUTF8=1. Without Bash the baseline failed the retry-file and selftest checks. Worker discovery by directory shadows the package, so use the module names. Check packaging with gradlew.bat build verifyPackage --offline from minecraft using the cached local JDK and Gradle setup.

Before and after, 71 passed, one GCC skip, 10 worker passes and successful build and verifyPackage. Gradle stale output cleanup failed on the incremental run. An ignored init script redirected buildDirectory to fresh output and all 12 tasks ran successfully. Independent disposable fixture matched 5 ready, 1 repair and 2 provisional. Next implement native tutor, enforce the dependency gate and persist lesson text.

## Stage 1 · ff3df81 after cleanup 1c4d984

Run the [Windows check](CODEX.md) before using real learner files. The documented export was tested through git init and tutor status at revision zero. No game, worker, Claude directory, API key or dashboard was in the test profile. The default checkout can keep using existing learner preferences and configured directories.

### Independent engine evidence

Process tests in scripts/tests/test_tutor.py use clean music lessons under paths with spaces and non-ASCII characters. They cover pending and recorded restarts, stored choice order, assistance, stale revisions, repeated grading, privacy, accented replies, corruption, blocked dependencies, exit substitution, stopping, recognition, cross-topic review and regrading. The earlier independent sample also checked same-day practice, honest failure, deferred cards, regrade and replay. Regrading a failed April 8 review to 4 restored retention and yielded April 24. Original attempts remain in history.

The Python exercise test exposed a real relative-import error with dot-prefixed validation files. The importable temporary names now distinguish a good solution from a flawed one. Document registration, page references, digest persistence and file-change detection passed with fixtures. Real document interpretation, diagram rendering and the C/OpenMP exercise were not demonstrated.

### Model-driven checks in isolated workspaces

These are short excerpts from disposable Codex agent tests, not stock terminal sessions. Each agent was directed to its local AGENTS.md. They chose their own assessments. The discount plan was preapproved only in the fixture. No grades were supplied. A fresh agent reopened the hinted question verbatim. No previous conversation was pasted.

| Starting with 10% off a €50 bag | Stored evidence | Next question |
| --- | --- | --- |
| “I save five euros because ten percent is a tenth of fifty.” | 5, ready | “A €70 jacket is 10% off. How much do you pay? Explain.” |
| “I save €45.” | 1, needs repair | “A €20 book is 10% off. How much is taken off, and why?” |
| Correct explanation after a hint and restart | 2, provisional | A new book example to check independence |

**Discounts.** Learner “I save €45.” Tutor “€45 is what you pay. You save €5 because 10% is one tenth of €50, and €50 ÷ 10 = €5.” In a separate profile, a successful April 1 answer and pause led to a book question on April 2. An independent success produced two repetitions, no lapses and April 8 due. Readiness is separate from retention.

**Café.** Codex built an unrelated two-step plan from scratch, waited for agreement and asked for a coffee order. It explained the ambiguity in “Could I just say that last bit?” and accepted “Un café, gracias” after help. The independent tea request earned 5. On transfer the learner said “Una napolitana o un café con leche, por favor.” Tutor “O means ‘or,’ so the server hears a choice between the pastry and the coffee.” The tutor explained y and asked for a sandwich and lemonade. The second concept remained in repair.

### Remaining verification

Codex CLI 0.179.0 reported an existing ChatGPT login. Natural and explicit ephemeral CLI runs both failed before the model started with Windows access denied during in-process app-server initialization. Automatic approval review classified writing .agents/skills/lfl-teach/SKILL.md as outside the allowed project and Windows denied the write. The committed AGENTS.md routes to docs/lfl-teach/SKILL.md. Native skill discovery and a real terminal lifecycle remain unverified. Never copy credentials into the project to resolve this.

Next verify repository skill registration in a permitted checkout, run the paired terminal tests, restart and delayed review, then obtain the owner's personal Stage 1 approval. No Stage 2 work.

## Final code checks at b1decc1

After the feature commit and again after pruning, 77 of 78 core tests passed with the GCC skip, and 10 of 10 worker tests passed. Gradle build verifyPackage passed with all 12 tasks executed in fresh output. A fresh agent also recovered a recorded negative response before grading, explained the sign and saved a new practice question. Use the Stage 1 terminal verification above as the restart point.
