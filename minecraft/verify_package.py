"""Exercise the installable JAR, without the checkout's modules or any player files."""
import json
from pathlib import Path
import subprocess
import sys
import tempfile
import time
import uuid
from zipfile import ZipFile

def uid():
    return str(uuid.uuid4())

def main(jar):
    with ZipFile(jar) as package, tempfile.TemporaryDirectory() as temp:
        root = Path(temp)
        assert package.testzip() is None
        names = package.namelist()
        assert not any(n.startswith(("net/minecraft/", "com/mojang/")) or
                       n.endswith(("VillageTest.class", "ClientCheck.class", ".docx", ".zip"))
                       for n in names)
        assert sum(n.startswith("assets/vecino/textures/tutor/") and n.endswith(".png")
                   for n in names) == 25
        for name in package.read("runtime/index.txt").decode().splitlines():
            target = (root / name).resolve()
            assert target.is_relative_to(root.resolve())
            target.parent.mkdir(exist_ok=True)
            target.write_bytes(package.read("runtime/" + name))
        (root / "words.json").write_bytes(package.read("assets/vecino/words.json"))
        profile = uid()
        session = uid()
        def send(action, **args):
            request = dict(action=action, profile=profile, session=session, v=1, id=uid(),
                           word="torch", threshold=2, **args)
            start = time.monotonic()
            result = subprocess.run([sys.executable, "-I", "-X", "utf8", "worker/worker.py",
                                     str(root / "profiles"), str(root / "words.json")],
                                    cwd=root, input=json.dumps(request), encoding="utf8",
                                    capture_output=True, check=True, timeout=20)
            reply = json.loads(result.stdout)
            assert reply["ok"] and reply["id"] == request["id"] and reply["v"] == 1
            print(action, round(time.monotonic()-start, 3), "s")
            return reply
        opened = send("ask")
        assert opened["pending"] and "antorcha" not in json.dumps(opened)
        hinted = send("hint", rev=opened["rev"], pending=opened["pending"])
        answer = dict(rev=hinted["rev"], pending=hinted["pending"], answer="antorcha")
        result = send("answer", **answer)
        assert result["quality"] == 2 and not result["independent"]
        assert result["levels"] == {"torch": 1}
        assert send("answer", **answer)["rev"] == result["rev"]
        session = uid()
        assert send("sync")["levels"] == {"torch": 1}
        profile = uid()
        assert not send("sync")["levels"]

if __name__ == "__main__":
    main(sys.argv[1])
