# Stage 2B • private playtest evidence

Windows, Minecraft Java 1.21.1, Fabric Loader 0.16.14, Fabric API 0.116.6, Java 21, Python 3.12 and Codex CLI 0.179.0. Testing used disposable worlds and learner roots. No human gameplay session was observed. The operator ran the initial signed-in desktop checks. Later live client runs were automated under approved Windows permissions.

## Release checks

- Core regression suite in an isolated checkout ran 79 tests. 78 passed. The C/OpenMP reference exercise skipped because GCC was unavailable.
- All 49 worker tests passed with an isolated temporary eSpeak installation. Initial speech runs hit Windows access denied on the synced dependency directory. Reinstalling the same pinned wheel under the system temp directory resolved it.
- Gradle build, pacing assertions, content validation, JAR allowlist, isolated packaged lesson tests and both server tests passed. The client-only package includes the bundled scripts, 24 expressions, skin and vocabulary. Dependency JARs are not bundled.
- The exact packaged JAR's extracted runtime passed two real authenticated turns in one process. An ungraded question about campfire returned “Campfire se traduce como «hoguera». Ejemplo: Nos sentamos alrededor de la hoguera para calentarnos.” A subsequent torch event produced “Para iluminar la cueva… ¿cómo se dice «torch» en español?”
- A prior client test caught a JSON framing bug and the first screenshot captured an early framebuffer. Corrected client runs produced visible questions and feedback. The restricted Windows environment initially denied authenticated sessions. Approved signed-in runs succeeded.
- The continuous seven-turn session preceded the final cancellation and context-summary changes. The released runtime also passed isolated bridge checks. Test-only classes and staging logic are excluded from the JAR.

## Scenario matrix

| # | Scenario | Evidence |
|---|---|---|
| 1 | Beginner and first tree | Automated live client walked to a generated birch log on seed 1. The normal server harvest path triggered Antonio. |
| 2 | Returning learner | Two new JVMs restored the wood level and pending request from disposable copies. |
| 3 | Mining and torch placement | Offline survival test staged stone and tools, harvested three blocks and placed a torch through the vanilla server. A separate packaged live turn used torch context. |
| 4 | One word | Live client accepted madera. |
| 5 | Sentence | Live client independently accepted a complete sentence about crafting a table. |
| 6 | Mistake and repair | Live client corrected stone versus wood and requested wood again in a campfire context. |
| 7 | Assisted answer | A hint survived a process restart. A correct live answer earned quality 2 and no independent credit. |
| 8 | Unexpected question | Live grammatical gender explanation preserved the original pending request. |
| 9 | Ignore | Offline client waited, dismissed, reopened and verified unchanged evidence and inventory. |
| 10 | Combat | A scripted vanilla zombie attack closed the open tutor screen, suppressed prompts and left the LFL revision unchanged. |
| 11 | Restart mid-question | The second and third JVMs restored the same request. The test copied the previous disposable save and matching profile into each new test directory. |
| 12 | Connection loss | Simulated disconnect, timeout and reconnect. Real startup denial observed separately. No forced outage of the user's network. |
| 13 | Signed out | Real CLI with an unsigned temporary home returned auth_required without inference. |
| 14 | Budget | A zero-cap client rejected a probe and completed offline activities. The live survival run reached exactly seven configured requests. Provider quota errors were simulated. |
| 15 | Late response | Simulated delayed transport cancellation before and after submission. Reconciled LFL revision, no extra question, no replay. |
| 16 | Two profiles | Disposable engine and packaged runtime checks verified separate histories and rejected session switching on one pipe. |
| 17 | Forgotten word | Real LFL scheduling with simulated dates and model responses selected a failed recall for review. |
| 18 | Production and conversation | Live naming, polite request, correction and spontaneous grammar follow-up. Further progression into explanations used simulated turns. |
| 19 | Repetition | Three quick stone harvests, event aggregation assertions and a simulated mining hour checked frequency limits. |
| 20 | Continuous survival | Seven authenticated turns in one generated survival world. Automation controlled movement, camera, harvesting and response widgets. No commands, special items, test blocks or tutor menu were needed to initiate teaching. |

## Reproduction

Use disposable roots and private artwork as described in the Minecraft README. Run `python -m unittest discover -s worker -t .` and `python -m unittest discover -s scripts/tests`. From minecraft run Gradle tasks `build verifyPackage runGameTest runClientCheck`. Run separate client invocations for each case. The live variants consume allowance.

| Client property | Purpose |
|---|---|
| none | Offline HUD, controls and world reload |
| -PscenarioCheck | Staged mining, budget, damage, torch and combat |
| -PliveCheck | Staged log and live HUD |
| -PloopCheck | Staged log, live answer and transfer |
| -PrestartFrom=UUID | Reopen a disposable loop check and request a hint. UUID is the suffix of the build/check- directory. |
| -PrestartFrom=UUID -PafterHint | Use the preceding hint run's UUID and check assisted grading. |
| -PnaturalCheck | Walk to a generated tree, check seven live interactions. Terrain or model variation can change the outcome. |

The release is for private testing. Unverified areas include long-term retention over real calendar weeks, human pacing preferences, other operating systems and every possible Spanish answer. Windows voice rendering tests do not establish that a particular player has a Spanish voice installed.

A final authenticated client repeat after the cancellation and summary changes displayed a staged wood question after 6.554 seconds, accepted the full sentence independently, displayed feedback and automatically asked for a request. A Gradle cache snapshot error on the first attempt required a clean run.
