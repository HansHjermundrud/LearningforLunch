# Antonio-only foundation · Stage 2A

Work stays on spanish-minecraft-mod. The original committed tip was 4051e5a. Local branches recovery/antonio-only-4051e5a and recovery/antonio-only-wip protect the original tree and uncommitted pre-cleanup work (ec0b234). Neither recovery reference is for publication.

## Scope

The Fabric mod loads only on clients. Its singleplayer tutor reads action statistics from the integrated server. The three client mixins cover pause settings, translated stack labels and matching translated names in creative search. The private learner directory and mod ID are unchanged. There is no server entry point, gameplay registry, custom recipe data or entity manipulation in the production mod. The asset set consists of Antonio's skin and 24 expressions, two control locales and the vocabulary bank. All 220 word IDs remain compatible with saved lessons. Nine obsolete item associations were removed.

Removed the custom settlement, residents, character assets, social state, trading, custom objects, crafting data, journal, dialogue providers, obsolete tools and old bundle generator. The J phrase card and R question interface already present in the work in progress remain. The game worker calls the same evidence, transaction and scheduling modules used by the [standalone tutor](../LFL-PROGRESS.md). Successful assisted practice stays in history without creating a false lapse. No Stage 2B work.

## Reproduce

Use the [development guide](../../minecraft/README.md). Run core and [worker tests](../../worker/README.md) in a disposable checkout. Include Git Bash on PATH for exercise checks. The local run used Python 3.12, Java 21, an isolated Gradle build directory and an optional Spanish speech library outside Git.

- Core suite including Stage 1 restart, regrade, document and exercise checks, 78 passed out of 79. GCC missing for the C/OpenMP check.
- Worker suite, 21 passed including real Spanish PCM synthesis without playback and mocked Codex responses. Earlier CLI probe returned offline. No live model or human-heard voice claim.
- Source audit, four checks passed. The old JAR failed the new allowlist as expected. The replacement contains 18 classes and seven runtime source files verified against the checkout. No test classes or obsolete assets. Private artwork is not in Git.
- Fabric server, two tests passed. Vanilla crafting yields four planks from one oak log. The test farmer retained vanilla trade outputs. The registry and recipe checks found no mod entries.
- Earlier hidden mouse automation failed to harvest a log. The replacement client test stages a log and calls the integrated server's vanilla survival harvest operation. No direct HUD call or synthetic statistic. It is an automated test, not a normal player playthrough.
- Client run passed after switching from mouse simulation to a staged survival harvest. The automatic wood caption appeared in 0.347 seconds with speech muted. J showed two controls at two scales. R, ignore, escape, reload, incorrect answer and unchanged inventory passed. The transient vanilla item-name overlay can touch the English subtitle.
- Compatibility test used a second copy of a disposable development world. After saving, the copied region files still held 15 villager records and the same 20 legacy tags, 10 named villagers were visible and the old ledger bytes were unchanged. Minecraft reported unknown items and failed to load affected offers. The saved level.dat went from 24 occurrences of the removed namespace to zero. Never open an original modded save with this build. All 27 source fixture files except the excluded session lock matched the untouched reference copy.

## Restart

The scheduling fix is 6b5f8fa. The client-only cleanup is 5a6bb77. The tested release JAR SHA-256 is 5aef2b207c4eb3a4825d39a87a97564727650bceebdcf4586601b1d8845d43e7. The previous local binaries were moved out of the output paths. Stage 2A ends here. Keep future redesign work separate.
