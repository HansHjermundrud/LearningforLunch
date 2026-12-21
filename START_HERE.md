# De guiri a vecino

Start with the [private playtest and build guide](minecraft/README.md).
See [development progress](docs/spain/PROGRESS.md) for the branch checkpoint.
The original learning engine is documented in [README](README.md) and
[the grading rules](docs/SYSTEM.md).

The former dashboard directory retains the private Python bridge only.
Each invocation accepts one JSON request on standard input. Run the bridge
inside an isolated profile with its own scripts and CLAUDE_PROJECT_DIR.
Snapshots include paths and answer keys. Keep them inside the local adapter.
After a command, check its exit status and request a fresh snapshot.

Run the disposable bridge checks from the repository root with Python 3.10+.

    python -m unittest scripts.tests.test_bridge_reads scripts.tests.test_spain_bridge
