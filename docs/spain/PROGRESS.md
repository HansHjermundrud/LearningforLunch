# De guiri a vecino

Working branch `spanish-minecraft-mod`. Local recovery branch `recovery/spain-763bdc9` holds the original snapshot. Independent roots connected in ee8d97f with the development tree unchanged. Upstream 0a96e84 is an ancestor. Its additional SRS/regrade changes were not imported. No changes to main. The previously pushed ZIP remains in old history. Keep the archive, expanded inputs, .devtools and .codex locally excluded.

## Phase 0 · 14a66b1
Removed presentation server, demos, UI and launchers. Kept dashboard/bridge.py and the engine, tests and active teaching tools. Offline disposable profiles passed before and after cleanup. Independent staged review passed all four checks with `python -m unittest discover -s scripts/tests -p "*bridge*.py"`. Full Windows suite has shell, encoding and path portability failures under investigation. GitHub push failed at Windows credential access. Weekly allowance unavailable.

## A · learning checks
31a3487 fixed Git Bash temp paths and UTF-8 subprocess reads. Git Bash smoke test passed. With Git Bash on PATH, python3 mapped to Python 3.12 and PYTHONUTF8=1, 60 passed and one skipped in `python -m unittest discover -s scripts/tests`. Worker baseline 20be9bf plus preview assistance test passed 10/10 via `python -m unittest worker.test_worker worker.test_voice`. Real isolated bridge and mocked voice/providers. Reviewed 220-word bank and 10 residents via `python scripts/tests/test_village_content.py` (2 passed).

## Next
Finish Fabric build in minecraft/ and run the GameTest. Local .devtools/run.ps1 uses a temporary drive alias for a Windows ZipFS error. All Minecraft and owner playtests pending. Recheck git status and read the local Spain-Handoff/START-HERE.md before resuming. Never repeat cleanup.
