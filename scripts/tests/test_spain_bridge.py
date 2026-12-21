"""Offline acceptance through the real process boundary, using disposable profiles."""
import json
import os
from pathlib import Path
import shutil
import subprocess
import sys
import tempfile
import unittest

ROOT = Path(__file__).resolve().parents[2]
BRIDGE = ROOT / "dashboard" / "bridge.py"


class SpainBridge(unittest.TestCase):
    def setUp(self):
        temp = tempfile.TemporaryDirectory()
        self.addCleanup(temp.cleanup)
        self.profile = Path(temp.name) / "first"
        self.other = Path(temp.name) / "second"
        for folder in (self.profile, self.other):
            (folder / "scripts").mkdir(parents=True)
            for script in (ROOT / "scripts").glob("*.py"):
                shutil.copyfile(script, folder / "scripts" / script.name)
        self.now = "2026-09-25T12:00:00Z"

    def call(self, request, *, profile=None, failure=None):
        folder = profile or self.profile
        proc = subprocess.run(
            [sys.executable, "-I", "-X", "utf8", str(BRIDGE)],
            input=json.dumps(request), cwd=folder,
            env=dict(os.environ, CLAUDE_PROJECT_DIR=str(folder), LEARN_NOW=self.now),
            capture_output=True, encoding="utf-8", timeout=15)
        if failure:
            self.assertNotEqual(proc.returncode, 0)
            self.assertIn(failure, proc.stderr)
        else:
            self.assertEqual(proc.returncode, 0, proc.stderr)
            return proc.stdout

    def snapshot(self, profile=None):
        return json.loads(self.call({"kind": "snapshot", "topic": "spain"}, profile=profile))

    def command(self, args, data=None, module="state"):
        self.call(dict(kind="command", module=module, args=args, stdin=data,
                       expected_rev=self.snapshot()["rev"]))
        return self.snapshot()

    def test_rehearsal(self):
        self.command(["validate"])
        self.command(["start", "Spanish", "--slug", "spain"])
        self.command(["plan-set"], {"nodes": [{"id": "torch", "label": "Name a torch"}]})
        self.command(["plan-approve"])
        ask = ["ask", "torch", "--check", "torch-name", "--adhoc"]
        question = dict(type="short", question="Torch in Spanish?", answer="antorcha",
                        required=["antorcha"], hints=["Starts with an-"])
        opened = self.command(ask, question)
        self.assertEqual(opened["stage"], "question")
        self.assertEqual(opened["active_topic"], "spain")
        self.assertEqual(opened["selected_topic"], "spain")
        hint = ["hint", "--level", "nudge"]
        helped = self.command(hint)
        self.call(dict(kind="command", module="state", args=hint,
                       expected_rev=opened["rev"]), failure="The lesson changed")
        self.assertEqual(helped["pending"], self.snapshot()["pending"])
        answer = dict(op="test-torch-001", response="antorcha", result="pass",
                      quality=5, promote=True)
        self.command(["record"], answer)
        saved = self.command(["record"], answer)
        attempt, = saved["topic"]["attempts"]
        self.assertFalse(attempt["independent"])
        self.assertEqual(attempt["quality"], 2)
        self.assertEqual(saved["topic"]["plan"]["nodes"][0]["readiness"], "provisional")
        card, = saved["cards"]
        self.assertEqual(card["node"], "torch")
        self.now = "2026-09-27T12:00:00Z"
        self.assertEqual(self.snapshot()["due"]["selected"], [card["id"]])
        reviewed = self.command(["grade", card["id"], "5", "--kind", "review",
                                 "--op", "review-1"], module="srs")
        self.assertEqual(reviewed["cards"][0]["history"][-1]["kind"], "review")
        self.command(ask, question)
        assessed = self.command(["answer", "antorcha"])
        self.assertEqual(assessed["stage"], "assessment")
        final = self.command(["record"], dict(answer, op="test-torch-002", promote=False))
        self.assertTrue(final["topic"]["attempts"][-1]["independent"])

        journal = self.profile / "state" / ".journal.json"
        self.assertEqual(Path(final["state_path"]), journal.parent / "state.json")
        self.assertEqual(Path(final["deck_path"]), journal.parent / "deck.json")
        writes = {final["state_path"]: final["raw_state"], final["deck_path"]: final["raw_deck"]}
        journal.write_text(json.dumps(dict(op="crash", ts=self.now, writes=writes)), "utf-8")
        Path(final["deck_path"]).write_text(json.dumps(saved["raw_deck"]), "utf-8")
        self.call({"kind": "snapshot"}, failure="journal")
        self.call(dict(kind="command", module="state", args=["validate"]))
        self.assertFalse(journal.exists())
        self.assertEqual(self.snapshot()["cards"], final["cards"])
        empty = self.snapshot(self.other)
        self.assertFalse(empty["topics"])
        self.assertFalse(empty["cards"])


if __name__ == "__main__":
    unittest.main()
