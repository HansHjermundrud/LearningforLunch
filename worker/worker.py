"""One bounded, private lesson request. The engine owns all learning writes."""
import json
import os
from pathlib import Path
import re
import subprocess
import sys
import tempfile
import time
import unicodedata
from uuid import UUID

PROJECT = Path(__file__).resolve().parents[1]


def require(condition):
    if not condition:
        raise ValueError("invalid lesson state or request")


def normalize(value):
    return " ".join(unicodedata.normalize("NFC", value).casefold().split()).strip("¿¡!?.,")


def unstressed(text):
    return normalize(text).translate(str.maketrans("áéíóúü", "aeiouu"))


def levels(attempts, threshold):
    # Replay durable evidence, independently of intervals and bounded op history.
    result, wins, misses = {}, {}, {}
    for attempt in attempts:
        word = attempt["node"]
        session = attempt.get("note") or attempt["ts"][:10]
        result.setdefault(word, 1)
        success = wins.setdefault(word, set())
        failures = misses.setdefault(word, set())
        if attempt["result"] == "pass" and attempt["independent"]:
            failures.clear()
            if attempt["kind"] not in ("practice", "repair"):
                success.add(session)
                if len(success) >= threshold:
                    result[word] = 2
        elif attempt["result"] in ("unknown", "fail"):
            failures.add(session)
            if len(failures) >= 2:
                result[word] = 1
    return result


def prepare(folder):
    folder.mkdir(parents=True, exist_ok=True)
    require(folder.resolve() == folder)
    # Only the dedicated profile may supply config, scripts or recovery paths.
    require(not (folder / "learn.config.json").exists())
    for path in folder.rglob("*"):
        require(path.resolve() == path and not path.is_symlink())
    scripts = folder / "scripts"
    scripts.mkdir(exist_ok=True)
    modules = ("learnlib.py", "state.py", "srs.py")
    require(all(path.name in modules or path.suffix == ".tmp" for path in scripts.iterdir()))
    for name in modules:
        data = (PROJECT / "scripts" / name).read_bytes()
        target = scripts / name
        if not target.exists() or target.read_bytes() != data:
            with tempfile.NamedTemporaryFile(dir=scripts, suffix=".tmp", delete=False) as tmp:
                tmp.write(data)
            os.replace(tmp.name, target)
    state = folder / "state"
    journal = state / ".journal.json"
    if journal.exists():
        writes = json.loads(journal.read_text("utf-8"))["writes"]
        require(set(writes) == {str(state / name) for name in ("state.json", "deck.json")})
        return True
    return False


class Lesson:
    def __init__(self, folder, words, deadline):
        self.folder = folder
        self.deadline = deadline
        self.words = words
        if prepare(folder):
            self.call(kind="command", module="state", args=["validate"])
        self.refresh()
        if not self.data["topics"]:
            require(not self.data["cards"])
            self.write(["start", "Spanish", "--slug", "spain"])
        topic = self.data["topic"]
        if not topic["plan"]["nodes"]:
            nodes = [dict(id=k, label="Say " + w["en"]) for k, w in words.items()]
            self.write(["plan-set"], dict(nodes=nodes))
        if not self.data["topic"]["plan"]["approved"]:
            self.write(["plan-approve"])

    def call(self, **payload):
        remaining = self.deadline / 1000 - time.time()
        require(remaining > 0)
        child = subprocess.run(
            [sys.executable, "-I", "-X", "utf8", str(PROJECT / "dashboard" / "bridge.py")],
            env=dict(os.environ, CLAUDE_PROJECT_DIR=str(self.folder)), cwd=self.folder,
            input=json.dumps(payload), capture_output=True, timeout=min(remaining, 15),
            encoding="utf-8", check=True)
        return child.stdout

    def refresh(self):
        self.data = json.loads(self.call(kind="snapshot", topic="spain"))
        if self.data["topics"]:
            require(self.data["active_topic"] == self.data["selected_topic"] == "spain")
        self.pending = self.data["pending"] if self.data["stage"] in ("question", "assessment") else None
        self.attempts = (self.data["topic"] or {}).get("attempts", [])

    def write(self, args, data=None):
        self.call(kind="command", module="state", args=args, stdin=data,
                  expected_rev=self.data["rev"])
        self.refresh()

    def ask(self, key):
        word = self.words[key]
        prior = [c for c in self.data["cards"] if c["node"] == key]
        kind = "initial"
        if prior:
            kind = "review" if prior[0]["due"] <= self.data["date"] else "practice"
        self.write(["ask", key, "--check", "name", "--kind", kind, "--adhoc"],
                   dict(type="short", question=f"How do you say {word['en']} in Spanish?",
                        answer=word["es"], required=[word["es"]],
                        hints=["Starts with " + word["es"][:min(2, len(word["es"]) - 1)] + "..."]))

    def handle(self, req):
        action = req["action"]
        message, attempt = "", {}
        p = self.pending
        if action == "ask" and not p:
            self.ask(req["word"])
            if req.get("exposed"):
                self.write(["hint", "--level", "nudge"])
        elif action in ("hint", "answer", "unknown"):
            # A completed pending ID is itself the durable receipt.
            attempt = next((a for a in self.attempts if a["pending"] == req["pending"]), {})
            if not attempt:
                require(p and req["pending"] == p["id"] and req["rev"] == self.data["rev"])
                if action == "hint":
                    require(self.data["stage"] == "question")
                    if not p["assistance"]:
                        self.write(["hint", "--level", "nudge"])
                    require(self.pending and self.pending["id"] == p["id"] and self.pending["assistance"])
                    message = self.pending["hints"][0]
                else:
                    if req.get("exposed") and not p["assistance"] and self.data["stage"] == "question":
                        self.write(["hint", "--level", "nudge"])
                        require(self.pending and self.pending["id"] == p["id"] and self.pending["assistance"])
                    key = p["node"]
                    word = self.words[key]
                    text = p["response"] if self.data["stage"] == "assessment" else req.get("answer", "")
                    if action == "unknown":
                        require(self.data["stage"] == "question")
                        text, result = "I don't know", "unknown"
                    else:
                        require(isinstance(text, str) and len(text) <= 160 and normalize(text))
                        valid = [p["key"]["answer"], *word.get("aliases", [])]
                        result = "pass" if normalize(text) in map(normalize, valid) else "fail"
                        if result == "fail" and unstressed(text) in map(unstressed, valid):
                            message = "Check the accent and try again."
                    if not message:
                        self.write(["record"], dict(op="spanish-" + p["id"], response=text,
                                   result=result, quality=5 if result == "pass" else 1,
                                   note=req["session"], promote=True))
                        attempt = next(a for a in self.attempts if a["pending"] == p["id"])
            if attempt:
                word = self.words[attempt["node"]]
                message = ("Correct! " if attempt["result"] == "pass" else "Try again later. ")
                message += word["es"] + " — " + word["example"]
        p = self.pending or {}
        due = set(self.data["due"]["selected"])
        return dict(ok=True, rev=self.data["rev"], pending=p.get("id", ""),
                    word=p.get("node", ""), message=message or p.get("question", ""),
                    levels=levels(self.attempts, req.get("threshold", 2)),
                    due=[c["node"] for c in self.data["cards"] if c["id"] in due],
                    result=attempt.get("result", ""), quality=attempt.get("quality", 0),
                    independent=attempt.get("independent", False))


def run(req, profiles, bank):
    require(req["v"] == 1 and req["action"] in ("sync", "ask", "hint", "answer", "unknown"))
    for key in ("profile", "session", "id"):
        require(str(UUID(req[key])) == req[key])
    require(type(req.get("threshold", 2)) is int and 1 <= req.get("threshold", 2) <= 10)
    rows = json.loads(bank.read_text("utf-8"))
    words = {w["id"]: w for w in rows}
    require(words and len(words) == len(rows))
    for key, word in words.items():
        require(re.fullmatch("[a-zA-Z][a-zA-Z0-9_-]{0,31}", key))
        for text in (word["es"], word["en"], word["example"], *word.get("aliases", [])):
            require(isinstance(text, str) and 0 < len(text.strip()) <= 256)
    deadline = min(time.time() * 1000 + 30000, req.get("deadline", float("inf")))
    return Lesson(profiles.resolve() / req["profile"], words, deadline).handle(req)


if __name__ == "__main__":
    response = dict(v=1, id="", ok=False, message="Lesson unavailable. Sync and retry.")
    try:
        request = json.loads(sys.stdin.read(16385))
        response["id"] = str(UUID(request["id"]))
        response.update(run(request, Path(sys.argv[1]), Path(sys.argv[2])))
    except Exception:
        # Never relay engine errors, paths, snapshots or learner text to the game.
        pass
    print(json.dumps(response))
