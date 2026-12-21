# Village acceptance record

## What ran

All checks used generated profiles or fresh test worlds. No existing learner state or Minecraft saves were opened. The [playtest guide](../../minecraft/README.md) covers setup, controls and recovery.

| Evidence | Starting point and procedure | Observed result |
|---|---|---|
| Offline regression | Python 3.12, Git Bash, UTF-8. From the root run `python -m unittest discover -s scripts/tests` | 71 passed, one unrelated exercise test skipped because GCC was absent. Includes profile separation, bridge recovery, revision conflicts, regrading, content uniqueness, references and original UV checks. |
| Offline adapter | `python -m unittest worker.test_worker worker.test_voice` | 10 passed. Hint and preview assistance, explicit unknown, accent retry, scheduled review, two-session mastery, lapse and restoration, invalid journals, mocked provider errors and speech. |
| Simulation | `pacingCheck` runs the production timer for 72,000 ticks, with 280 active mining ticks in each 400-tick cycle | 17 prompts including six reviews. No interruptions during the mining intervals, while quiet, while awaiting a response or when disabled. This is a synthetic workload. |
| Minecraft server | Fabric 1.21.1 GameTest, fresh world, two tests | All nine recipes crafted. Trade payments and outputs checked. Lantern and bell enrolment, duplicate invitation, missing, named and insufficient stacks, full tag list, one favour, NBT reload, lost receipt and another profile checked. |
| Minecraft client | Loom client with Fabric, test-only world, journal and answer field, temporary stone platform and controlled miner position | One private clue kept the score at 2/5. Bilingual torch label appeared. Three torches before the exchange became two. One favour survived a real save, disconnect, reopen and retry. Replay left the same lesson revision. |
| Visual review | In-client screenshots at 854×480 with 2× and 1× GUI scale | Reviewed the hint, returning miner, lower-right portrait and settings. Controls fit both tested scales. The clue now retains the question. Screenshots stay in the ignored test directory. |
| Offline package | `verifyPackage` runs the bundled worker from the remapped JAR in a new temporary directory | Confirms packaged modules, all 25 tutor images, retry without duplicate evidence and second learner separation. No Minecraft classes or test entry points shipped. |

The extended run on 4d8e420 observed a private answer in 840 ms including client polling and revision 5 → 6 → 6 after replay. The test client averaged 60 FPS with the HUD quiet and with a reminder, equivalent to about 16.7 ms per frame at that cap. Mean occupied JVM heap was 496.2 MiB then 655.1 MiB. These five sequential samples per condition include ongoing world activity and garbage collection. They do not isolate the HUD’s memory cost or measure frame spikes. Repeat on the owners’ hardware during longer sessions.

The final run on f02b6ab passed `build verifyPackage runGameTest runClientCheck --continue` in 3m 11s using Java 21, Minecraft 1.21.1 and Fabric API 0.116.6. Both server tests and all 18 client phases passed again after integrating upstream. Client answer latency was 544 ms including polling. The same 5 → 6 → 6 revisions were observed. Quiet and reminder samples averaged 60.0 and 59.4 FPS with 544.6 and 663.0 MiB used heap respectively. The standalone packaged worker opened the question in 1.188 s and took 0.437 s for the hint, 0.422 s for the answer and 0.187 s for the retry. A Gradle 9 deprecation warning remains. Use the pinned wrapper.

## Still to verify

- Both owners should try separate ordinary survival sessions for an hour. Notice building, combat, mining, storage, trading, whether help came at the right time and whether the village drew them back. Note one independently recalled word and the biggest interruption. No paid service is required.
- Live TTS needs an installed Spanish voice. Optional model calls were simulated. Microphone input, custom voice cloning, automatic terrain changes, full menu translation and multiplayer are outside this build.
- The test mod starts a development client. A clean launcher installation of the remapped JAR on the owners’ machines and macOS/Linux play remain unverified. Keep backup copies before updates. The test build uses one invited settlement, a world-seeded visitor slot and vanilla villager AI. Locals can wander or die. The location command points to the chosen bell, not to individual residents.
