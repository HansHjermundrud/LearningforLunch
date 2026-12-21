"""One terminal tutor operation. See docs/lfl-teach/SKILL.md."""
import io
import json
import os
from pathlib import Path
import sys

# Anchor before learnlib resolves paths, even inside an inherited Claude shell.
os.environ["CLAUDE_PROJECT_DIR"] = str(Path(__file__).resolve().parents[1])
import learnlib as L
import srs as R
import state as S


def selection(deck):
    budget = float(L.config().get("reviewMinutes", 10))
    cards, deferred, minutes = R.select_due(deck["cards"], L.today(), budget, None)
    return cards, deferred, minutes, budget


def question(slug, topic, pending):
    _, v = S._resolve_variant(topic, slug, pending)
    return S._question_text(pending["type"], v, pending["params"].get("order"))


def snapshot(st):
    state = st.state
    slug = state.get("active_topic")
    topics = state["topics"]
    topic = topics.get(slug, {})
    plan = topic.get("plan", {})
    e = S.eligible(topic)
    selected, deferred, minutes, budget = selection(st.deck)

    def card(c):
        return {k: c.get(k) for k in ("id", "topic", "node", "due", "lapses", "reps")}

    p = topic.get("pending") or {}
    pending = None
    if p and p["stage"] != "completed":
        pending = {k: p.get(k) for k in ("id", "stage", "node", "check", "variant", "kind",
                                         "rubric_version", "assistance", "response", "review_card")}
        pending["question"] = question(slug, topic, p)
    return {
        "rev": state.get("rev", 0), "date": L.today(), "active_topic": slug,
        "topics": [{"slug": k, "title": t["title"], "status": t["status"],
                    "pending": (t.get("pending") or {}).get("stage")} for k, t in topics.items()],
        "goal": topic.get("goal"), "edge": topic.get("edge", [])[-3:],
        "summary": topic.get("summary"), "pending": pending,
        "next": topic.get("next", "").replace("python3 scripts/state.py", "python -X utf8 scripts/tutor.py REV"),
        "approved": plan.get("approved", False),
        "nodes": [{k: n.get(k) for k in ("id", "label", "depends", "coverage", "readiness",
                                         "retention", "summary", "prep_status")} for n in plan.get("nodes", [])],
        "eligible": [n["id"] for n in e["eligible"]],
        "blocked": {n["id"]: why for n, why in e["blocked"]},
        "repairs": [n["id"] for n in e["repairs"]],
        "recommended": (e["recommended"] or {}).get("id"),
        "recent": [{k: a.get(k) for k in ("id", "node", "check", "variant", "result", "quality",
                                            "assistance", "note", "kind")} for a in topic.get("attempts", [])[-3:]],
        "due": {"selected": list(map(card, selected)), "deferred": list(map(card, deferred)),
                "minutes": minutes, "budget": budget},
    }


def mirror(slug, topic):
    """Repair interrupted appends on the next visit. Only explicit lesson fields."""
    p = topic.get("pending") or {}
    if "lesson" not in p or not topic.get("note"):
        return
    if p.get("review_card"):
        path = L.dir_path("reviewsDir", create=True) / (p["asked_at"][:10] + " review.md")
    else:
        path = L.resolve(topic["note"])
    existing = path.read_text("utf-8") if path.exists() else ""
    events = [("Tutor", "\n\n".join(filter(None, (p["lesson"], question(slug, topic, p)))))]
    check, _ = S._resolve_variant(topic, slug, p)
    hints = dict(zip(("nudge", "substep", "worked"), check.get("hints", [])))
    for i, level in enumerate(p.get("assistance", []), 1):
        if level in hints:
            events.append((f"Hint {i}", hints[level]))
    if p.get("response") is not None:
        events.append(("Learner", p["response"]))
    if p.get("last_attempt"):
        a = next(a for a in topic["attempts"] if a["id"] == p["last_attempt"])
        if a.get("note"):
            events.append(("Feedback", a["note"]))
    for role, text in events:
        marker = f"<!-- lfl {slug} {p['id']} {role} -->"
        if marker not in existing:
            L.append_text(path, f"\n\n**{role}**\n\n{text}\n{marker}\n")


def read_session():
    # Serialize note recovery with grade commits. Never touch unrelated topics.
    with L.Store(write=True) as st:
        last = st.state.get("last_grade") or {}
        for slug in {st.state.get("active_topic"), last.get("topic")}:
            if slug in st.state["topics"]:
                mirror(slug, st.state["topics"][slug])
        return st


def review(st, card_id):
    cards = st.deck["cards"]
    c = next((c for c in selection(st.deck)[0] if c["id"] == card_id), None)
    if not c or not c.get("check") or not c.get("node"):
        raise L.LearnError("Choose a selected due lesson card by card ID.")
    slug = c["topic"]
    topic = st.state["topics"].get(slug)
    if not topic or R.find_by_check(st.deck, slug, c["node"], c["check"]) is not c:
        raise L.LearnError("Review card has no matching lesson.")
    v = dict(R.pick_variant(c))
    v["required"] = v.get("key_points", [])
    recap = R.recap(c, R.parent_card(cards, c))
    if recap:
        v["question"] = recap + "\n\n" + v["question"]
    check_id = c["check"].removeprefix(c["node"] + "/")
    check = {"id": check_id, "type": c["type"], "variants": [v], "review": True}
    for source in S.all_checks(topic, slug, c["node"]):
        if source["id"] != check_id:
            continue
        for original in source["variants"]:
            if (original["id"] == v["id"] and original["answer"] == v["answer"]
                    and original.get("rubric_version", 1) == v.get("rubric_version", 1)):
                check.update(hints=source["hints"], load_bearing=source["load_bearing"])
                v["disqualifying"] = original.get("disqualifying", [])
    L.validate_check(check, "review")
    args = S.parse_args(["ask", c["node"], "--kind", "review"])
    S.cmd_ask(args, review={"id": card_id, "topic": slug, "check": check}, lesson="")


def grade(slug, topic, p):
    if p.get("stage") != "recorded":
        raise L.LearnError("Record the answer before assessing it.")
    data = S._stdin_json()
    for field in ("assistance", "readiness", "response", "promote", "covered"):
        if field in data:
            raise L.LearnError(f"{field} is determined by the saved interaction.")
    data["op"] = f"tutor-{slug}-{p['id']}"
    check, variant = S._resolve_variant(topic, slug, p)
    if "required_missed" in data and "required_met" not in data:
        raise L.LearnError("List required_met when reporting individual points.")
    if "required_met" in data:
        met = set(data["required_met"])
        missing = [x for x in variant.get("required", []) if x not in met]
        if set(data.get("required_missed", missing)) != set(missing):
            raise L.LearnError("Required points must be either met or missed.")
        data["required_missed"] = missing
    if p.get("type") == "mcq" and check.get("load_bearing") and data.get("result") == "pass":
        data.update(readiness="provisional", reason="Confirm recognition with independent production.")
    sys.stdin = io.StringIO(json.dumps(data))


def dispatch(st, argv):
    slug = st.state.get("active_topic")
    topic = st.state["topics"].get(slug, {})
    p = topic.get("pending") or {}
    cmd = argv[0]
    if cmd == "srs":
        if len(argv) < 2 or argv[1] not in ("forecast", "history", "stats", "replay"):
            raise L.LearnError("Use review to open a card and record to assess it.")
        return R.main(argv[1:])
    if p.get("stage") in ("awaiting", "recorded"):
        if cmd in ("review", "ask", "plan-set", "prep-topic", "prep-node", "plan-approve"):
            raise L.LearnError("Finish the pending question first.")
        if p.get("stage") == "recorded" and cmd in ("answer", "hint"):
            raise L.LearnError("Assess the saved response first.")
    if cmd == "review" and len(argv) == 2:
        return review(st, argv[1])
    if cmd == "answer":
        args = S.parse_args(argv)
        if args.file or not (args.text or "").strip():
            raise L.LearnError("Supply a nonempty learner response as text.")
        return S.cmd_answer(args)
    if cmd == "ask":
        lesson = ""
        if "--lesson" in argv:
            i = argv.index("--lesson")
            if i + 1 >= len(argv):
                raise L.LearnError("Missing explanation.")
            lesson = argv[i + 1]
            del argv[i:i+2]
        args = S.parse_args(argv)
        if args.exit and (args.adhoc or args.kind not in (None, "exit")):
            raise L.LearnError("Use the approved exit check for exit evidence.")
        if args.replace or args.kind == "review" or not topic.get("plan", {}).get("approved"):
            raise L.LearnError("Ask only approved lesson questions. Use review for due cards.")
        if any(n["id"] == args.node for n, _ in S.eligible(topic)["blocked"]):
            raise L.LearnError("Prerequisite missing or needs repair.")
        return S.cmd_ask(args, lesson=lesson)
    if cmd == "record":
        grade(slug, topic, p)
    S.main(argv)


def main(argv):
    if argv == ["status"]:
        print(json.dumps(snapshot(read_session()), ensure_ascii=False))
        return
    if len(argv) < 2 or not argv[0].isdigit():
        raise L.LearnError("Use status or REV COMMAND [ARGS].")
    L.Store.expected_rev = int(argv[0])
    st = read_session()
    dispatch(st, argv[1:])
    L.Store.expected_rev = None
    print("rev", read_session().state.get("rev", 0))


if __name__ == "__main__":
    L.cli_main(lambda: main(sys.argv[1:]))
