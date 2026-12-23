"""Verify a packaged JAR offline, or run the launcher's opt-in live lesson probe."""
import argparse
import json
from pathlib import Path
import subprocess
import sys
import tempfile
import time
from uuid import uuid4

ROOT = Path(__file__).resolve().parents[1]
if __name__ == "__main__":
    sys.path.insert(0, str(ROOT))

BANK = ROOT / "minecraft/src/main/resources/assets/vecino/words.json"


def verify(server, folder):
    from worker.worker import run

    base = dict(v=1, profile=str(uuid4()), session=str(uuid4()), live=True, assessment=True)
    report = dict(status="failed", turns=0)

    def send(fields, instruction, context, deadline):
        if report["turns"] >= 3:
            raise RuntimeError("Budget exceeded")
        report["turns"] += 1
        if report["turns"] == 3:
            history = context["state"]["history"]
            report["history"] = bool(history and history[-1]["result"] == "pass")
        return server.request(fields, instruction, context, deadline)

    def call(action, **kw):
        return run(dict(base, action=action, id=str(uuid4()), **kw), folder, BANK, transport=send)

    q = call("opportunity", fact="torch")
    if not q["live"] or q["mode"] != "name":
        return report
    report["question"] = q["question"]
    answer = "Para iluminar la cueva, llevo una antorcha en la mochila."
    submission = dict(pending=q["pending"], rev=q["rev"], answer=answer)
    result = call("answer", **submission)
    if not result["live"] or not result["independent"] or result["result"] != "pass":
        return report
    report.update(answer=answer, feedback=result["message"])
    base["session"] = str(uuid4())
    replay = call("answer", **submission)
    if replay["rev"] != result["rev"] or replay["result"] != "pass" or report["turns"] != 2:
        return report
    follow = call("opportunity", fact="torch")
    if follow["live"] and follow["mode"] == "request" and report.get("history"):
        report.update(status="verified", follow_up=follow["question"])
    return report


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--jar", type=Path, help="Verify the embedded LFL bridge without contacting Codex")
    args = parser.parse_args()
    if args.jar is not None:
        return subprocess.run([sys.executable, "-I", "-B", "-X", "utf8",
                               str(ROOT / "minecraft/verify_package.py"), str(args.jar.resolve())]).returncode

    from worker.app_server import AppServer
    from worker.codex_tutor import installation

    binary, env = installation()
    report = dict(status="offline")
    if binary:
        with AppServer(binary, env) as server, tempfile.TemporaryDirectory() as folder:
            try:
                report = verify(server, Path(folder))
            except Exception as exc:
                report = dict(status="failed", error=type(exc).__name__)
            report["connection"] = server.status
    report["timestamp"] = int(time.time())
    data = json.dumps(report, indent=2)
    print(data)
    path = ROOT / ".devtools/2b-lesson.json"
    path.parent.mkdir(exist_ok=True)
    path.write_text(data, encoding="utf-8")
    return int(report["status"] != "verified")


if __name__ == "__main__":
    sys.exit(main())
