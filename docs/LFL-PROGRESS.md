# Standalone tutor checkpoints

## Stage 0

The clean starting tip of spanish-minecraft-mod and its origin tracking branch was 3fffb31. Local branch recovery/lfl-first-3fffb31 protects that commit. No pending merge or owner edits. Compared the shared base with origin/main and checked changes in the Claude instructions.

Removed an unused bridge import, two unreferenced helpers and the competing game-first entry point after independent review. The README links the private mod guide. Keep dashboard/bridge.py for the worker and package. It accepts one JSON request on stdin with CLAUDE_PROJECT_DIR pointing at the isolated project. Its raw output includes keys and paths. Keep tools for render.py and Claude hooks for existing clients. No tracked generated archives found. Notes now have Git exclusions.

Tests use disposable git archives in paths containing spaces and Å. Run python -m unittest discover -s scripts/tests -v and python -m unittest worker.test_voice worker.test_worker from their root. Add Git for Windows bin to PATH for Bash and set PYTHONUTF8=1. Without Bash the baseline failed the retry-file and selftest checks. Worker discovery by directory shadows the package, so use the module names. Check packaging with gradlew.bat build verifyPackage --offline from minecraft using the cached local JDK and Gradle setup.

Before and after, 71 passed, one GCC skip, 10 worker passes and successful build and verifyPackage. Gradle stale output cleanup failed on the incremental run. An ignored init script redirected buildDirectory to fresh output and all 12 tasks ran successfully. Independent disposable fixture matched 5 ready, 1 repair and 2 provisional. Next implement native tutor, enforce the dependency gate and persist lesson text.
