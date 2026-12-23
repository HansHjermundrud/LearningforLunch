# Stage 2B • private playtest evidence

Windows, Minecraft Java 1.21.1, Fabric Loader 0.16.14, Fabric API 0.116.6, Java 21, Python 3.12 and Codex CLI 0.179.0. Testing used disposable worlds and learner roots. No human gameplay session was observed. The operator ran the initial signed-in desktop checks. Later live client runs were automated under approved Windows permissions.

## December 23 release checks

In a disposable Minecraft 1.21.1 world, the automated client placed a torch, ate bread, opened J, verified both pictures, removed and restored a card, then used R and submitted the Spanish words. The client deliberately ignored a confirmed grade and sent a request using the old revision. It recovered the new revision without adding an attempt. Cancelling the show-answer dialog kept the question open. Confirming it recorded one missed check.

The remapped package test ran the embedded Python bridge for six visits in two disposable worlds with the provider unavailable. The longer progression tests used a simulated Codex transport with the real lesson engine. Windows denied the live Codex process access to its local state in the test environment. Earlier live results below apply to prior builds.

## December 22 pacing and neural voice

An automated client walked to a naturally generated tree on seed 1 and completed seven authenticated Codex calls. It recalled madera, confused stone with wood, asked a clarification on the retry and completed a polite request. The clarification preserved the pending question and the final answer received assisted credit. The next two questions appeared about 21 and 40 seconds after the preceding questions in this run, including grading, display and generation time. The screenshots without a staged prefix show this session.

The HUD keeps the crosshair clear and shows a reading timer. An automated sprint jump preserved the exact caption duration. A zombie attack closed the chat without grading. Two first crafts used one bilingual caption and repeating them produced none. The test used vanilla craft callbacks. J paused the timer, the exercise faded into a quiet Resume prompt and H removed it without changing the pending exercise. Reopening restored inventory, progress and the question. Both server tests passed.

The updated worker suite passed 57 tests. The build, package allowlist and isolated JAR lesson checks passed. Pacing assertions include boundaries for retaining recent actions and avoiding back-to-back reminders. The simulated mining hour produced 17 background reminders, including six reviews, with the test's five-minute example and ten-minute review intervals. This simulation excludes event-triggered teaching.

The latest staged client used authenticated Codex to generate a wood question, grade “madera” and ask for a request after R advanced early. The three messages produced non-silent Piper audio in memory. H cancelled a separate synthesis while preserving the question. The automated client now forces render-only mode. The earlier eSpeak playback check below describes the previous build. No speaker playback or human listening test was performed for Piper.

Screenshots with staged- names are automated checks across this iteration. The staged-live series shows the Piper run. Earlier layouts in the other captures may differ in portrait size and spacing. A tutorial toast covered part of the portrait in an intermediate build, prompting extra space for two vanilla notifications. Additional stacked notifications may still overlap the interface at high GUI scales.

## December 21 playtest follow-up

The portrait run tested R at two GUI scales, hidden and restored portraits across a world reload, an actual offline hint, a paused caption timer in J and early dismissal with H. The follow-up automated client used a saved unbound key and verified H was available. With `-PloopCheck -PwordCheck -PvoiceCheck`, signed-in Codex generated a question, assessed “madera” and asked for a request. Windows reported local playback completed for all three turns. Six speech tests passed including non-silent Spanish PCM output. The local eSpeak NG fallback is independent of Minecraft narration. Audio quality was not assessed by a human. Build and JAR verification passed.

The first packaged chat check for “madera = wood” returned unavailable despite a live connection. A regression test reproduced rejection of an echoed equals sign. The bridge now displays it as an arrow before validating the text. On the rebuilt JAR, all 55 worker tests passed again and the extracted runtime answered that exact message and generated a torch question through signed-in Codex. The model described placing a torch as making one, so activity phrasing can still be imprecise. The final chat change was tested outside the game client.

The worker suite passed 55 tests, including assisted practice and progress snapshots. Model responses in the practice tests were simulated. An independent tester reproduced an early repeat after a hint during voluntary practice. The new regression verifies the prior success and review date survive that hint.

An automated Fabric survival run with a staged oak log and authenticated Codex displayed a wood question after 5.806 seconds. The client submitted “madera” through R. LFL recorded one unaided success, the HUD showed the saved result and the next live question asked the player to request more wood. This run preceded a text fitting adjustment for long replies and a change to fallback practice selection.

A separate staged offline client tested a sprint jump during a torch caption, a zombie attack during a simulated chat reply, J remaining open for 80 ticks and closing on a second press, and a first stick craft followed by a repeat. The harness used the vanilla craft callback with four sticks twice. It did not assemble a recipe by hand. A previous run attempted damage during spawn protection. The passing run waited for the player to finish spawning.

The offline client restored the unanswered question and inventory, recorded a correction, reopened the world again, then verified the lifetime result and reset visit count. Practice now opened another exercise without recording another answer. Both server tests passed. The private screenshots with a staged- prefix show automated checks. Other screenshots show the earlier natural survival run. No simulated chat reply is packaged as live evidence.

## Original 2B release checks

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
| -PloopCheck -PwordCheck | Same live sequence with the single word madera |
| -PloopCheck -PwordCheck -PvoiceCheck | Use the configured Piper environment to render silently, advance with R and interrupt speech with H |
| -PrestartFrom=UUID | Reopen a disposable loop check and request a hint. UUID is the suffix of the build/check- directory. |
| -PrestartFrom=UUID -PafterHint | Use the preceding hint run's UUID and check assisted grading. |
| -PnaturalCheck | Walk to a generated tree, check seven live interactions. Terrain or model variation can change the outcome. |

The release is for private testing. Unverified areas include long-term retention over real calendar weeks, human pacing preferences, other operating systems and every possible Spanish answer. Windows voice rendering tests do not establish that a particular player has a Spanish voice installed.

A final authenticated client repeat after the cancellation and summary changes displayed a staged wood question after 6.554 seconds, accepted the full sentence independently, displayed feedback and automatically asked for a request. A Gradle cache snapshot error on the first attempt required a clean run.
