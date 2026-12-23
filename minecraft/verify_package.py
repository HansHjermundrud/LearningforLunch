"""Exercise the installable JAR, without the checkout's modules or any player files."""
from concurrent.futures import ThreadPoolExecutor
from contextlib import contextmanager
import json
import os
from pathlib import Path
import subprocess
import sys
import tempfile
import time
import uuid
from zipfile import ZipFile

RUNTIME = {"worker/link_profile.py", "worker/__init__.py", "worker/app_server.py", "worker/bridge.py", "worker/worker.py", "worker/voice.py", "worker/codex_tutor.py", "dashboard/bridge.py",
           "scripts/learnlib.py", "scripts/srs.py", "scripts/state.py"}
POSES = set(("annoyed cheer confused doubt explain facepalm hint laugh listen panic pout proud ready "
             "relief shock side_eye sleep sorry talk tease think wink wow yes antonio").split())
MIXINS = {"AdvancementToastMixin", "SoundVolumeMixin", "StackNameMixin", "PauseMenuMixin", "CreativeSearchMixin"}


def check_contents(package):
    files = [entry.filename for entry in package.infolist() if not entry.is_dir()]
    assert len(files) == len(set(files)), "Duplicate JAR entry"
    manifest = json.loads(package.read("fabric.mod.json"))
    assert manifest["id"] == "vecino" and manifest["version"] != "${version}"
    assert manifest["environment"] == "client"
    assert manifest["entrypoints"] == {"client": ["es.vecino.VecinoClient"]}
    assert manifest["mixins"] == ["vecino.mixins.json"]
    mixins = json.loads(package.read("vecino.mixins.json"))
    assert not mixins.get("server") and not mixins.get("mixins")
    assert set(mixins["client"]) == MIXINS
    assert mixins["package"] == "es.vecino.mixin"
    remapped = json.loads(package.read("vecino-refmap.json"))
    assert set(remapped["mappings"]) == {"es/vecino/mixin/" + name for name in MIXINS}
    expected = {"fabric.mod.json", "vecino.mixins.json", "vecino-refmap.json", "META-INF/MANIFEST.MF",
                "runtime/index.txt", "assets/vecino/words.json"}
    expected.update("runtime/" + path for path in RUNTIME)
    expected.update("assets/vecino/textures/tutor/" + pose + ".png" for pose in POSES)
    expected.update("assets/vecino/lang/" + locale + ".json" for locale in ("en_us", "es_es"))
    classes = {"TutorMusic", "Advancements", "TutorHud", "Activities", "Laugh", "Personality", "ActivityHistory", "GameplayContext", "Vecino", "VecinoClient", "Lessons", "PhraseCard", "AnswerScreen", "Options",
               "SettingsScreen", "TutorialScreen", "FeedbackScreen", "Pacing", "ClientNames", "Antonio"} | {"mixin/" + c for c in MIXINS}
    compiled = {p for p in files if p.startswith("es/vecino/") and p.endswith(".class")}
    assert {p[len("es/vecino/"):-6].split("$")[0] for p in compiled} == classes, compiled
    assert all("es/vecino/" + c + ".class" in compiled for c in classes)
    assert set(files) == expected | compiled, set(files) ^ (expected | compiled)
    retired = (b"vecino-v1.json", b"es/vecino/Vecino$Local", b"es/vecino/Village",
               b"es/vecino/Foods", b"es/vecino/Journal", b"es/vecino/LocalSkins")
    for path in compiled:
        data = package.read(path)
        assert not any(token in data for token in retired), path
    words = json.loads(package.read("assets/vecino/words.json"))
    assert len({row["id"] for row in words}) == len(words) == 220
    assert all(row["englishExample"].strip() for row in words)
    assert all(row["item"].startswith("minecraft:") for row in words if "item" in row)
    controls = {"key.vecino." + k for k in ("phrases", "settings", "answer", "quiet", "later", "replay")}
    for locale in ("en_us", "es_es"):
        labels = json.loads(package.read("assets/vecino/lang/" + locale + ".json"))
        assert set(labels) == controls | {"category.vecino"}
    index = package.read("runtime/index.txt").decode().splitlines()
    assert len(index) == len(RUNTIME) and set(index) == RUNTIME


def uid():
    return str(uuid.uuid4())


@contextmanager
def visit(root, profile):
    """Match Lessons.exchange: one isolated JSON-lines process per world visit."""
    # No ambient CLI, config, token, learner path, or account. Even the outage
    # case can only attempt an absent executable inside the disposable root.
    env = {k: os.environ[k] for k in ("SYSTEMROOT", "WINDIR") if k in os.environ}
    env.update({k: str(root) for k in ("HOME", "USERPROFILE", "APPDATA", "LOCALAPPDATA",
                                       "TEMP", "TMP", "TMPDIR", "CODEX_HOME", "PATH")})
    env["VECINO_CODEX"] = str(root / "absent-provider.exe")
    args = [sys.executable, "-I", "-B", "-X", "utf8", str(root / "worker/bridge.py"),
            str(root / "profiles"), str(root / "words.json")]
    session = uid()
    with ThreadPoolExecutor(max_workers=1) as reader, subprocess.Popen(
            args, cwd=root, env=env, stdin=subprocess.PIPE, stdout=subprocess.PIPE,
            stderr=subprocess.DEVNULL, encoding="utf8") as child:

        def send(action, *, live=False, **fields):
            request = dict(v=1, action=action, profile=profile, session=session, id=uid(),
                           live=live, model="codex" if live else "off",
                           assessment=live and action in ("answer", "chat"), threshold=2,
                           deadline=int(time.time()*1000)+18000, **fields)
            child.stdin.write(json.dumps(request, ensure_ascii=False, separators=(",", ":"))+"\n")
            child.stdin.flush()
            line = reader.submit(child.stdout.readline, 65537).result(timeout=25)
            assert line.endswith("\n") and len(line) <= 65536, f"Invalid response to {action}"
            reply = json.loads(line)
            assert reply["id"] == request["id"] and reply["v"] == 1
            assert not reply["submitted"] and not reply.get("live"), "Provider must stay offline"
            if action != "probe":
                assert reply["ok"], f"Packaged bridge failed on {action}"
            return reply

        try:
            yield send
            child.stdin.close()
            assert child.wait(timeout=10) == 0, "Bridge failed at EOF"
            assert not child.stdout.read(), "Unexpected extra bridge reply"
        finally:
            if child.poll() is None:
                child.kill()


def check_lessons(root):
    first, second = uid(), uid()
    with visit(root, first) as send:
        opened = send("ask", word="torch", rev=0)
        assert opened["pending"] and "antorcha" not in json.dumps(opened)
        hinted = send("hint", rev=opened["rev"], pending=opened["pending"])
        assert hinted["pending"] == opened["pending"] and hinted["message"]
    with visit(root, first) as send:
        resumed = send("sync")
        assert all(resumed[k] == hinted[k] for k in ("pending", "question", "rev", "mode"))
        answer = dict(rev=resumed["rev"], pending=resumed["pending"], answer="¡La antorcha!")
        result = send("answer", **answer)
        assert result["result"] == "pass" and result["quality"] == 2 and not result["independent"]
        assert result["levels"] == {"torch": 1}
        assert result["progress"]["assisted"] == result["progress"]["attempts"] == 1
        assert send("answer", **answer)["rev"] == result["rev"]
    with visit(root, second) as send:
        fresh = send("sync")
        assert not fresh["levels"] and not fresh["pending"] and not fresh["progress"]["attempts"]
        outage = send("probe", live=True)
        assert not outage["ok"] and outage["status"] == "connection_failure"
        question = send("opportunity", fact="log", word="wood", rev=fresh["rev"], live=True)
        assert question["pending"] and question["word"] == "wood"
        assert "madera" not in json.dumps(question, ensure_ascii=False).casefold()
        guarded = send("chat", live=True, answer="Help me with Spanish.")
        assert guarded["pending"] == question["pending"] and guarded["rev"] == question["rev"]
    with visit(root, second) as send:
        restored = send("sync")
        assert all(restored[k] == question[k] for k in ("pending", "question", "rev", "mode"))
        answer = dict(rev=question["rev"], pending=question["pending"], answer="piedra")
        correction = send("answer", **answer)
        assert correction["result"] == "fail" and "madera" in correction["message"].casefold()
        assert send("answer", **answer)["rev"] == correction["rev"]
        repair = send("opportunity", fact="log", word="wood", rev=correction["rev"], live=True)
        assert repair["pending"] != restored["pending"] and repair["question"] != restored["question"]
        assert "madera" not in repair["question"].casefold()
        # Even when the client still requests live grading, an offline prompt
        # must accept a clear local answer during the same outage.
        answer = dict(rev=repair["rev"], pending=repair["pending"], answer="Necesito madera.")
        passed = send("answer", live=True, **answer)
        assert passed["result"] == "pass" and passed["independent"]
        assert passed["levels"] == {"wood": 1}
    with visit(root, second) as send:
        synced = send("sync")
        assert synced["progress"]["visit"] == 0 and synced["progress"]["attempts"] == 2
        assert synced["teachingLevel"] == passed["teachingLevel"]
        receipt = send("answer", live=True, **answer)
        assert receipt["rev"] == passed["rev"] and receipt["progress"] == synced["progress"]
        transfer = send("opportunity", fact="practice", word="wood", rev=receipt["rev"])
        assert transfer["mode"] == "request" and transfer["pending"]
    with visit(root, first) as send:
        synced = send("sync")
        assert synced["levels"] == {"torch": 1} and not synced["pending"]
        assert synced["progress"]["attempts"] == 1 and synced["progress"]["visit"] == 0
    print("Packaged LFL bridge passed six visits, two worlds, outage, assisted recovery and transfer.")


def main(jar):
    with ZipFile(jar) as package, tempfile.TemporaryDirectory(prefix="Antonio español ") as temp:
        root = Path(temp)
        assert package.testzip() is None
        check_contents(package)
        for name in RUNTIME:
            target = (root / name).resolve()
            assert target.is_relative_to(root.resolve())
            target.parent.mkdir(exist_ok=True)
            target.write_bytes(package.read("runtime/" + name))
        (root / "words.json").write_bytes(package.read("assets/vecino/words.json"))
        assert (root / "worker/codex_tutor.py").is_file()
        check_lessons(root)
        print("Client-only package and isolated lesson checks passed.")

if __name__ == "__main__":
    if not __debug__:
        raise SystemExit("Package verification requires assertions. Run without -O.")
    main(sys.argv[1])
