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
FACTS = {"log": "wood", "stone": "stone", "torch": "torch", "bread": "bread", "chest": "chest"}
CONTEXT = {"wood": "A builder needs planks.", "stone": "A mason is laying a wall.",
           "torch": "The tunnel is dark.", "bread": "A traveller is hungry.",
           "chest": "Your pockets are full."}
REPAIR = {"wood": "Think of a tree trunk beside a stone wall. Name the wood in Spanish.",
          "stone": "The pickaxe hit rock beneath the soil. Name the stone in Spanish.",
          "torch": "Light the path home. What is the Spanish word for torch?",
          "bread": "A baker has just taken a loaf out of the oven. Name the bread in Spanish.",
          "chest": "Where could a miner store spare tools? Say chest in Spanish."}


def adapter(name):
    # Load only the installed adapter next to this file, never a learner script.
    import importlib.util
    spec = importlib.util.spec_from_file_location(name, Path(__file__).with_name(name + ".py"))
    module = importlib.util.module_from_spec(spec)
    spec.loader.exec_module(module)
    return module


def provider(function, *args, **kwargs):
    return getattr(adapter("codex_tutor"), function)(*args, **kwargs)


def generate(*args, **kwargs):
    return provider("generate", *args, **kwargs)


def assess(*args):
    return provider("assess", *args)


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
        elif attempt["result"] in ("unknown", "fail") and attempt["independent"]:
            failures.add(session)
            if len(failures) >= 2:
                result[word] = 1
    return result


def one_typo(left, right):
    """One edit or swapped neighbours in a substantial word, including its first letter."""
    if min(len(left), len(right)) < 4 or abs(len(left) - len(right)) > 1:
        return False
    if len(left) > len(right):
        left, right = right, left
    i = next((i for i, (a, b) in enumerate(zip(left, right)) if a != b), len(left))
    if len(left) < len(right):
        return left[i:] == right[i+1:]
    return i < len(left) and (left[i+1:] == right[i+1:] or
                              left[i:i+2][::-1] + left[i+2:] == right[i:])


def beginner_match(noun, valid, words):
    # Avoid turning a different item (e.g. pala vs palo) into a typo.
    def bare(value):
        return re.sub(r"^(?:el|la|un|una|los|las) ", "", unstressed(value))

    value = bare(noun)
    targets = {bare(form) for form in valid}
    if value in targets:
        return True
    if not value.isalpha() or not any(one_typo(value, form) for form in targets):
        return False
    return not any(other not in targets and (other == value or one_typo(value, other))
                   for word in words.values() for form in [word["es"], *word.get("aliases", [])]
                   for other in [bare(form)])


def teaching_profile(attempts, starting):
    """Recompute from LFL's history. Repeating a correction can't raise the level."""
    # Keep one first retrieval per word, skill and visit. A review due during
    # the same visit has its own scheduling, but is not another independent visit.
    seen = set()
    recent = []
    for a in attempts:
        visit = a.get("note") or a.get("ts", "")[:10]
        key = visit, a["node"], a["check"]
        if key not in seen:
            seen.add(key)
            recent.append((visit, a))
    recent = recent[-12:]
    wins = [(visit, a) for visit, a in recent if a["independent"] and a["result"] == "pass"]
    n, correct = len(recent), len(wins)
    visits = len({visit for visit, _ in wins})
    words = len({a["node"] for _, a in wins})
    production = len({a["node"] for _, a in wins if a["check"] in ("request", "explain")})
    level = starting
    if n >= 4 and correct * 2 <= n:
        level = "gentle"
    elif n >= 8 and correct * 8 >= n * 7 and visits >= 2 and words >= 3 and production >= 2:
        level = "challenge"
    elif starting == "gentle" and n >= 5 and correct * 5 >= n * 4 and visits >= 2 and words >= 3:
        level = "steady"
    elif starting == "challenge" and n >= 4 and correct * 4 < n * 3:
        level = "steady"
    return level, dict(retrievals=n, independentWins=correct, successfulVisits=visits,
                       successfulWords=words, productionWords=production)


def priority_words(attempts, due, level):
    """Scheduled reviews first, then weak skills and fresh transfer opportunities."""
    histories = {}
    for a in attempts:
        histories.setdefault(a["node"], []).append(a)
    repair, transfer = [], []
    for key in dict.fromkeys(a["node"] for a in reversed(attempts)):
        history = histories[key]
        skill = next_skill(history, level)
        if skill == "review":
            continue
        target = repair if any(a["check"] == skill for a in history) else transfer
        target.append(key)
    return list(dict.fromkeys([c["node"] for c in due] + repair + transfer))


def support_for(attempts, key, difficulty):
    """Use durable evidence across visits, without overwriting the chosen preset."""
    def independent_win(attempt):
        return attempt["result"] == "pass" and attempt["independent"]

    # Optional assisted rehearsal after an independent win neither promotes
    # the learner nor erases the evidence needed to detect a real lapse.
    def rehearsal(a):
        return a.get("kind") == "practice" and a["result"] == "pass" and not a["independent"]

    recent = [a for a in attempts[-3:] if not rehearsal(a)]
    latest = next((a for a in reversed(attempts) if a["node"] == key and not rehearsal(a)), None)
    wins = sum(independent_win(a) for a in recent)
    if (latest and not independent_win(latest)) or len(recent) - wins >= 2:
        return "guided"
    if wins == 3:
        return "stretch"
    return "guided" if difficulty == "gentle" else "standard"


def next_skill(history, difficulty="steady"):
    latest = {}
    wins = {}
    for attempt in history:
        skill = attempt["check"]
        # Extra guided practice doesn't undo an independent success before review.
        if (attempt.get("kind") == "practice" and not attempt["independent"]
                and latest.get(skill, {}).get("independent") and latest[skill]["result"] == "pass"):
            continue
        latest[skill] = attempt
        if attempt["result"] == "pass" and attempt["independent"]:
            wins[skill] = wins.get(skill, 0) + 1
        else:
            wins[skill] = 0
    for skill in ("name", "request", "explain"):
        last = latest.get(skill)
        if not last or last["result"] != "pass" or not last["independent"]:
            return skill
        # A second successful retrieval can confirm meaning without requiring perfect spelling.
        repeat = last.get("quality", 5) < 5 or (difficulty == "gentle" and skill != "explain")
        if repeat and wins[skill] < 2:
            return skill
    return "review"


def progress(attempts, session, difficulty="steady"):
    """Project the engine's durable evidence without maintaining a second score."""
    last = attempts[-1] if attempts else {}
    key = last.get("node", "")
    passed = [a for a in attempts if a["result"] == "pass"]
    independent = sum(bool(a["independent"]) for a in passed)
    return dict(attempts=len(attempts), independent=independent,
                assisted=len(passed)-independent, practiced=len({a["node"] for a in attempts}),
                visit=sum(a.get("note") == session for a in attempts),
                lastWord=key, lastMode=last.get("check", ""), lastResult=last.get("result", ""),
                lastIndependent=bool(last.get("independent")),
                nextMode=next_skill((a for a in attempts if a["node"] == key), difficulty))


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
    def __init__(self, folder, words, deadline, transport=None):
        self.transport = transport
        self.folder = folder
        self.deadline = deadline
        # Keep time for the engine to persist the answer, grade and fresh
        # snapshot even when a transport uses its entire budget.
        self.model_deadline = deadline - 8000
        self.words = words
        if prepare(folder):
            self.call(kind="command", module="state", args=["validate"])
        self.refresh()
        self.initial_rev = self.data["rev"]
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
        # Keep the engine's review priority, independent of card creation order.
        by_id = {card["id"]: card for card in self.data["cards"]}
        self.due = [by_id[i] for i in self.data["due"]["selected"] if i in by_id]

    def write(self, args, data=None):
        self.call(kind="command", module="state", args=args, stdin=data,
                  expected_rev=self.data["rev"])
        self.refresh()

    def learner_state(self, key, assisted):
        # Keep raw answers, profile IDs, dates and session tokens local.
        fields = ("result", "quality", "independent", "misconception", "kind", "check")
        history = [a for a in self.attempts if a["node"] == key]
        due = any(c["node"] == key for c in self.due)
        recent = [a for a in self.attempts[-16:] if a["node"] in self.words]
        return dict(history=[{k: a.get(k) for k in fields} for a in history[-5:]],
                    difficulty=self.difficulty, startingLevel=self.starting, bilingual=self.bilingual,
                    evidence=self.evidence, support=support_for(self.attempts, key, self.difficulty),
                    due=due, assisted=bool(assisted),
                    this_session=[a["node"] for a in recent if a.get("note") == self.session][-5:],
                    previous=[a["node"] for a in recent if a.get("note") != self.session][-5:],
                    review=[c["node"] for c in self.due if c["node"] in self.words][:5],
                    weaknesses=[a["node"] for a in recent if a["result"] != "pass"][-4:])

    def ask(self, req):
        ambient = req["action"] == "opportunity"
        key = FACTS[req["fact"]] if ambient and req["fact"] in FACTS else req["word"]
        if "rev" in req:
            # Initialisation writes its own approved plan under revision checks.
            # Compare the client's view with the state before those writes.
            require(req["rev"] == self.initial_rev)
        word = self.words[key]
        history = [a for a in self.attempts if a["node"] == key]
        difficulty = self.difficulty
        cards = {c["check"]: c for c in self.data["cards"] if c["node"] == key}
        due = [c for c in self.due if c["node"] == key]
        generate_live = ambient and req.get("live") is True and time.time()*1000 < self.model_deadline
        can_explain = generate_live and self.transport is not None and req.get("canExplain", True)
        if not can_explain:
            # A due explanation must not hide a playable review of the same word.
            due = [c for c in due if not c["check"].endswith("/explain")]
        mode = "name"
        if due:
            mode = due[0]["check"].split("/")[-1]
            require(mode in ("name", "request", "explain"))
        elif ambient and self.transport is not None and req.get("live") is True:
            # An independent demonstration unlocks the next production task.
            # A failure or assisted answer keeps the current objective open.
            mode = next_skill(history, difficulty)
            if mode == "review":
                if req["fact"] != "practice":
                    return
                mode = "request"
        elif ambient and next_skill(history, difficulty) != "name":
            mode = "request"
        if mode == "explain" and not can_explain:
            # An explanation needs live grading. Rehearse the same word without
            # consuming or moving the explanation's scheduled review.
            mode = "request"
        prompt = f"How do you say {word['en']} in Spanish?"
        if mode == "request":
            prompt = f"Ask a friend for {word['en']} in Spanish."
        elif len(history) % 2:
            prompt = f"What's the Spanish word for {word['en']}?"
        if ambient and req["fact"] != "activity":
            prompt = CONTEXT.get(key, "One more round.") + " " + prompt
            if history and history[-1]["result"] in ("fail", "unknown") and mode == "name":
                prompt = REPAIR.get(key, prompt)
        hint = "Starts with " + word["es"][:min(2, len(word["es"]) - 1)] + "..."
        if mode == "request":
            hint = "Start with ¿Me das…? · Can you give me…?"
        aliases = word.get("aliases", [])
        live = False
        if generate_live:
            state = self.learner_state(key, req.get("exposed"))
            options = dict(state=state)
            if self.transport is not None:
                if self.folder.with_suffix(".lfl-link.json").is_file():
                    evidence = adapter("link_profile").evidence(self.folder, key)
                    if evidence:
                        state["linked_spanish"] = evidence
                options["transport"] = self.transport
            try:
                turn = generate(key, word["en"], req["fact"], mode,
                                "normal" if difficulty == "steady" else difficulty,
                                [a["result"] for a in history[-3:]], [word["es"], *aliases], self.model_deadline, **options)
                if turn:
                    prompt, hint = turn["prompt"], turn["hint"]
                    live = True
            except (ImportError, OSError, ValueError, KeyError, TypeError, subprocess.SubprocessError):
                pass
        if mode == "explain" and not live:
            # No second model request. Rehearse locally and keep the original
            # explanation on the schedule until live grading is available.
            mode = "request"
            prompt = f"Ask a friend for {word['en']} in Spanish."
            hint = "Start with ¿Me das…? · Can you give me…?"
        prior = cards.get(key + "/" + mode)
        kind = "initial" if not prior else "review" if prior in due else "practice"
        support = support_for(self.attempts, key, difficulty)
        if support == "guided" and mode == "name":
            prompt += " Just the Spanish name is enough."
        elif support == "guided" and mode == "request":
            prompt += " A short request is fine."
        elif support == "stretch" and not live and mode == "name" and not self.bilingual:
            prompt = f"¿Cómo se dice “{word['en']}” en español?"
        required = [word["es"]] + ([mode] if mode != "name" else [])
        # The immutable inline check carries the exact prompt, accepted forms,
        # skill and provenance across restarts, even after a word bank update.
        if ambient and hasattr(self.transport, "before_ask"):
            self.transport.before_ask()
        # Existing worlds keep their approved plan when a mod update adds
        # vocabulary. Extend it only when the new objective is actually used.
        if not any(node["id"] == key for node in self.data["topic"]["plan"]["nodes"]):
            self.write(["node-add", key, "Say " + word["en"]])
        self.write(["ask", key, "--check", mode, "--kind", kind, "--adhoc"],
                   dict(type="short", question=prompt, answer=word["es"], required=required,
                        accepted=aliases, hints=[hint], live=live, exposed=req.get("exposed") is True,
                        fact=req.get("fact") if ambient else None))

    def evaluate(self, pending, text, req):
        rubric = pending["key"]
        word = self.words[pending["node"]]
        mode = pending["check"]
        gentle = (self.difficulty == "gentle" or
                  support_for(self.attempts, pending["node"], self.difficulty) == "guided")
        valid = {normalize(v) for v in [rubric["answer"], *rubric.get("accepted", word.get("aliases", []))]}
        value = normalize(text)
        plain = value.removesuffix(" por favor").rstrip(",")
        request = re.fullmatch(r"(?:me das|me pasas|me puedes dar|puedes darme|dame|pásame|pasame|quiero|necesito|quisiera) (.+)", plain)
        noun = request[1] if request else plain
        if mode == "name" and not request:
            noun = re.sub(r"^(?:es|se dice|tengo|he puesto) ", "", noun)
        matched = gentle and mode in ("name", "request") and beginner_match(noun, valid, self.words)
        if matched:
            if mode == "request" and not request:
                return self.guide(pending, "Right word! Try ¿Me das …? · Can you give me …?")
            self.minor_slip = noun not in valid
        consent = req.get("live") is True and req.get("assessment") is True
        if self.transport is not None and consent:
            review = None
            if time.time()*1000 < self.model_deadline:
                try:
                    review = provider("evaluate", word["en"], mode, pending["question"], text,
                                      self.model_deadline, transport=self.transport,
                                      state=self.learner_state(pending["node"], pending["assistance"]))
                except (OSError, subprocess.SubprocessError):
                    pass
            if not review:
                # An offline prompt must stay playable if Codex is still down.
                # A live assessment stays pending until the player retries.
                if not rubric.get("live") and mode in ("name", "request") and (
                        mode == "name" or request) and (noun in valid or matched):
                    return "pass", "", False
                return None, "Assessment unavailable. Please retry.", False
            verdict = review["verdict"]
            if matched and verdict in ("fail", "partial"):
                # The noun is clear. Model its spelling without penalising an early slip.
                return "pass", "", True
            if verdict == "clarify":
                if review.get("assistance") == "hint" and not pending["assistance"]:
                    self.write(["hint", "--level", "nudge"])
                return None, review["feedback"], True
            require(verdict in ("pass", "partial", "fail"))
            if gentle and verdict != "pass" and not pending["assistance"]:
                return self.guide(pending, review["feedback"], True)
            self.feedback = review["feedback"]
            tag = review.get("misconception", "")
            if tag in ("grammar", "spelling", "register", "word_order"):
                self.minor_slip = True
            return verdict, "" if tag == "none" else tag, True
        if mode == "explain":
            return None, "Reconnect to assess your explanation.", False
        if matched:
            return "pass", "", False
        if noun in valid:
            if mode == "request" and not request:
                return None, "Use the word in a request to a friend.", False
            return "pass", "", False
        if unstressed(noun) in map(unstressed, valid):
            return None, "Check the accent and try again.", False
        if gentle and not pending["assistance"]:
            return self.guide(pending, "Let's try together. " + pending["hints"][0])
        if pending["node"] in ("wood", "stone") and noun in ("madera", "la madera", "piedra", "la piedra"):
            return "fail", "wood-stone", False
        if any(noun in map(normalize, [w["es"], *w.get("aliases", [])]) for w in self.words.values()):
            return "fail", "", False
        if consent and " " in value and time.time()*1000 < self.model_deadline:
            try:
                verdict = assess(word["en"], mode, text, self.model_deadline)
                if verdict in ("pass", "fail"):
                    return verdict, "", True
            except (ImportError, OSError, ValueError, subprocess.SubprocessError):
                pass
        return None, "Could you rephrase that? No grade yet.", False

    def guide(self, pending, message, live=False):
        if not pending["assistance"]:
            self.write(["hint", "--level", "nudge"])
        return None, message, live

    def handle(self, req):
        self.session = req["session"]
        self.starting = req.get("difficulty", "steady")
        if self.starting == "normal":
            self.starting = "steady"
        require(self.starting in ("gentle", "steady", "challenge"))
        self.difficulty, self.evidence = teaching_profile(self.attempts, self.starting)
        self.bilingual = "gentle" in (self.starting, self.difficulty)
        action = req["action"]
        message, attempt = "", {}
        p = self.pending
        self.feedback = ""
        self.minor_slip = False
        clarify = assessed = False
        if action in ("ask", "opportunity") and not p:
            self.ask(req)
            if self.pending and req.get("exposed"):
                self.write(["hint", "--level", "nudge"])
        elif action in ("hint", "answer", "unknown"):
            # A completed pending ID is itself the durable receipt.
            attempt = next((a for a in self.attempts if a["pending"] == req["pending"]), {})
            if not attempt:
                require(p and req["pending"] == p["id"] and req["rev"] == self.data["rev"])
                if action == "hint":
                    if not p["assistance"]:
                        self.write(["hint", "--level", "nudge"])
                    require(self.pending and self.pending["id"] == p["id"] and self.pending["assistance"])
                    message = self.pending["hints"][0]
                else:
                    if (req.get("exposed") or p["key"].get("exposed")) and not p["assistance"]:
                        self.write(["hint", "--level", "nudge"])
                        require(self.pending and self.pending["id"] == p["id"] and self.pending["assistance"])
                    reason = ""
                    # Consent applies only to this submission. Never forward a
                    # stored response from an interrupted older mod version.
                    text = req.get("answer", "")
                    if action == "unknown":
                        text, result = "I don't know", "unknown"
                    else:
                        require(isinstance(text, str) and len(text) <= 160 and normalize(text))
                        result, reason, assessed = self.evaluate(self.pending, text, req)
                    if not result:
                        message, clarify = reason, True
                    else:
                        # record stores the response and grade in one transaction.
                        # Only legacy split writes already have a response that
                        # the engine would otherwise keep instead of this one.
                        if self.data["stage"] == "assessment" and p.get("response") != text:
                            self.write(["answer", "--", text])
                            require(self.pending and self.pending["id"] == p["id"])
                        quality = {"pass": 4 if self.minor_slip else 5, "partial": 2, "fail": 1, "unknown": 0}
                        self.write(["record"], dict(op="spanish-" + p["id"], response=text, misconception=reason,
                                   result=result, quality=quality[result],
                                   note=req["session"], promote=True, practice_history_only=True))
                        attempt = next(a for a in self.attempts if a["pending"] == p["id"])
            if attempt and not self.pending:
                word = self.words[attempt["node"]]
                message = ("¡Bien! " if attempt["result"] == "pass" else "Let's practise this one. ")
                message += word["es"] + " — " + word["example"]
                if self.bilingual:
                    intro = "Nice work!" if attempt["result"] == "pass" else "Let's practise this one."
                    message = f"{intro} {word['es']} · {word['en']}"
                if attempt.get("misconception") == "wood-stone":
                    message = "Piedra is stone. Madera is wood."
                    if not self.bilingual:
                        message += " " + word["example"]
        if self.feedback:
            message = self.feedback
        p = self.pending or {}
        # Report the level after recording the attempt, including on a retry of
        # the same receipt. Reconnecting yields exactly the same recommendation.
        level, _ = teaching_profile(self.attempts, self.starting)
        return dict(ok=True, rev=self.data["rev"], pending=p.get("id", ""),
                    teachingLevel=level, priorityWords=priority_words(self.attempts, self.due, level),
                    progress=progress(self.attempts, self.session, level),
                    question=p.get("question", ""), mode=p.get("check", ""), choices=[],
                    live=assessed if action == "answer" else bool(p.get("key", {}).get("live")),
                    clarify=clarify,
                    word=p.get("node", ""), message=message or p.get("question", ""),
                    levels=levels(self.attempts, req.get("threshold", 2)),
                    due=list(dict.fromkeys(c["node"] for c in self.due)),
                    result=attempt.get("result", ""), quality=attempt.get("quality", 0),
                    independent=attempt.get("independent", False))


def run(req, profiles, bank, *, transport=None):
    require(req["v"] == 1 and req["action"] in ("sync", "ask", "opportunity", "hint", "answer", "unknown"))
    if req["action"] == "opportunity":
        require(req["fact"] in FACTS or req["fact"] in ("craft", "practice", "activity"))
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
    deadline = min(time.time() * 1000 + 80000, req.get("deadline", float("inf")))
    require(deadline > time.time() * 1000)
    return Lesson(profiles.resolve() / req["profile"], words, deadline, transport).handle(req)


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
