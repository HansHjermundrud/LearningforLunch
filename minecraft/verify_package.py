"""Exercise the installable JAR, without the checkout's modules or any player files."""
import json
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
    assert all(row["item"].startswith("minecraft:") for row in words if "item" in row)
    controls = {"key.vecino." + k for k in ("phrases", "settings", "answer", "quiet", "later", "replay")}
    for locale in ("en_us", "es_es"):
        labels = json.loads(package.read("assets/vecino/lang/" + locale + ".json"))
        assert set(labels) == controls | {"category.vecino"}
    index = package.read("runtime/index.txt").decode().splitlines()
    assert len(index) == len(RUNTIME) and set(index) == RUNTIME


def uid():
    return str(uuid.uuid4())

def main(jar):
    with ZipFile(jar) as package, tempfile.TemporaryDirectory() as temp:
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
        profile = uid()
        session = uid()
        def send(action, **args):
            request = dict(action=action, profile=profile, session=session, v=1, id=uid(),
                           word="torch", threshold=2, **args)
            start = time.monotonic()
            result = subprocess.run([sys.executable, "-I", "-X", "utf8", "worker/bridge.py",
                                     str(root / "profiles"), str(root / "words.json")],
                                    cwd=root, input=json.dumps(request)+"\n", encoding="utf8",
                                    capture_output=True, check=True, timeout=20)
            reply = json.loads(result.stdout)
            assert reply["ok"] and reply["id"] == request["id"] and reply["v"] == 1
            print(action, round(time.monotonic()-start, 3), "s")
            return reply
        opened = send("ask", rev=0)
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
        fresh = send("sync")
        assert not fresh["levels"]
        question = send("opportunity", fact="log", rev=fresh["rev"], live=False)
        assert question["word"] == "wood" and not question["live"]
        assert "madera" not in json.dumps(question, ensure_ascii=False).casefold()
        session = uid()
        restored = send("sync")
        assert all(restored[k] == question[k] for k in ("pending", "question", "rev", "mode"))
        answer = dict(rev=question["rev"], pending=question["pending"], answer="piedra")
        correction = send("answer", **answer)
        assert correction["result"] == "fail" and "madera" in correction["message"].casefold()
        assert send("answer", **answer)["rev"] == correction["rev"]
        repair = send("opportunity", fact="log", rev=correction["rev"], live=False)
        assert repair["pending"] != restored["pending"] and repair["question"] != restored["question"]
        assert "madera" not in repair["question"].casefold()
        passed = send("answer", rev=repair["rev"], pending=repair["pending"], answer="Necesito madera.")
        assert passed["result"] == "pass" and passed["independent"]
        assert passed["levels"] == {"wood": 1}
        print("Client-only package and isolated lesson checks passed.")

if __name__ == "__main__":
    if not __debug__:
        raise SystemExit("Package verification requires assertions. Run without -O.")
    main(sys.argv[1])
