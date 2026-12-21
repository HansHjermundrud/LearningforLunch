# De guiri a vecino · resume here

**Milestone B private playtest candidate** on `spanish-minecraft-mod`. Last code checkpoint f02b6ab. See [installation and recovery](../../minecraft/README.md) and [test evidence](TESTING.md). Owner approval is pending. The weekly allowance was unavailable.

## Recovery and Git

- Verified `origin` is `HansHjermundrud/LearningforLunch`. Initial branch tip 763bdc9 and origin/main 0a96e84 had independent roots. The original snapshot is protected by local branch `recovery/spain-763bdc9`. History connection ee8d97f retained the complete development tree. No writes to main and no history rewrites.
- The ZIP was already tracked at the pushed branch tip. 14a66b1 removed it from the index, preserving its local copy. Old history still contains the ZIP. Local exclusions in .git/info/exclude cover Spain-Handoff.zip, Spain-Handoff/, .codex/ and .devtools/. Keep the original archive, references, local build products, learner profiles and credentials private.
- Push blocked by Windows Credential Manager. No remote checkpoint confirmed. Retry only with authenticated access. Verify branch, remote and ancestry again, then use a normal push to `HEAD:refs/heads/spanish-minecraft-mod`. Never force. Fetch worked with `git -c http.sslBackend=openssl fetch origin`.

## Checkpoints

| Revision | Work and verification |
|---|---|
| 14a66b1 | Dedicated cleanup. Removed presentation server, demos, UI and launchers. Retained dashboard/bridge.py, core, teaching tools and tests. Four isolated bridge checks passed before and after. Do not repeat cleanup. |
| 31a3487 | Git Bash path and UTF-8 fixes. Smoke script passed in a temporary root. |
| 20be9bf, 685b4e0 | Isolated learning and optional speech workers. Preview assistance, replay and recovery verified. |
| 30dc28b | First Fabric project, settlement, journal, settings, word bank, recipes and tests. |
| 4d8e420 | Batched invitation save with retry after a real Windows lock, lantern route, resident textures, visitor selection, search and pacing. Both Minecraft server tests and full 18-phase client rehearsal passed. |
| 8e9b256 | Integrated upstream scheduling, regrading, executable modes and Windows support. 71 Python suite passes, one GCC skip, 10 adapter and provider passes. |
| f02b6ab | Final build, 2/2 Minecraft server tests, 18 client phases and package verification passed. Bilingual layout, stale reply handling, quiet mode and private bundle. Verified all 12 package checksums, the seven worker files and 24 portrait bytes against local sources. |

## Local outputs

- `minecraft/build/distributions/vecino-private-playtest.zip` includes the mod, checksums, guide and recipes. Keep private for the two owners.
- JAR `minecraft/build/libs/vecino-0.1.0.jar` has SHA-256 `e59a7e71468b0dc42691ac64343ea13de38dd7f56f78699f46cee6c798cd1a01`.
- From the checkout root on this machine run `.devtools\run.cmd build verifyPackage runGameTest runClientCheck --continue` then `python minecraft/package_playtest.py`. The local helper uses a temporary drive alias for a Windows ZipFS issue. Logs and screenshots are ignored. On another machine use the Gradle wrapper instructions in the guide. Read the local Spain-Handoff/START-HERE.md, inspect git status and verify this checkpoint before resuming.

## Next action

Complete the authenticated branch push when available. Then collect both owners’ one-hour survival reports and address the largest interruption before expanding beyond B. Live voice and provider services remain unverified. No paid inference was requested.
