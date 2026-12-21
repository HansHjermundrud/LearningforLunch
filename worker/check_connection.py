"""One synthetic educational turn. Never open an LFL profile."""
import json
from pathlib import Path
import sys
import time

if __name__ == "__main__":
    sys.path.insert(0, str(Path(__file__).resolve().parents[1]))

from worker import codex_tutor
from worker.app_server import AppServer
from worker.codex_tutor import login_status


def probe():
    binary, env = codex_tutor.installation()
    if not binary:
        return dict(status="offline", transport="none")
    deadline = time.time() * 1000 + 46000

    def question(send):
        return codex_tutor.generate("wood", "wood", "log", "name", "normal", [],
                                    ["madera"], deadline, transport=send)

    transport = "app-server"
    with AppServer(binary, env) as server:
        answer = question(server.request)
        status = server.status
        submitted = server.submitted
    if not answer and status == "connection_failure" and not submitted and time.time()*1000 < deadline:
        status = login_status(binary, env)
        if status == "chatgpt":
            transport = "exec"
            answer = question(codex_tutor.request)
            status = "connection_failure"
    if answer:
        return dict(status="live", transport=transport, **answer)
    if status not in ("usage_limit", "auth_required"):
        status = "connection_failure"
    return dict(status=status, transport=transport)


def main():
    start = time.monotonic()
    report = probe()
    report.update(timestamp=int(time.time()), latency_ms=round(1000*(time.monotonic()-start)))
    output = json.dumps(report, indent=2)
    print(output)
    if "--report" in sys.argv:
        path = Path(__file__).resolve().parents[1] / ".devtools" / "2b-check.json"
        path.parent.mkdir(exist_ok=True)
        path.write_text(output, encoding="utf-8")
    return int(report["status"] != "live")


if __name__ == "__main__":
    sys.exit(main())
