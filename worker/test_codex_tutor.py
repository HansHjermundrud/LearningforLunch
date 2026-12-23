"""Offline checks for the installed CLI protocol, with no sign-in or network."""
import json
import os
import subprocess
import sys
import time
import unittest
from pathlib import Path
from unittest.mock import patch

from worker import codex_tutor as tutor

QUESTION = dict(target="wood", mode="name", prompt="What is wood in Spanish?",
                hint="Think of the planks.", reason="action")


def event(value):
    row = dict(type="item.completed", item=dict(type="agent_message", text=json.dumps(value)))
    return (json.dumps(row) + '\n{"type":"turn.completed"}\n').encode()


@patch.dict(os.environ, {"VECINO_CODEX": sys.executable, "OPENAI_API_KEY": "dummy"}, clear=True)
@patch.object(subprocess, "run")
class CodexTutor(unittest.TestCase):
    def test_probe(self, run):
        self.assertFalse(tutor.probe(dict(action="probe", model="off")))
        run.assert_not_called()
        payload = dict(action="probe", model="codex")
        run.return_value.stdout = (b'{"type":"thread.started","thread_id":"test"}\n'
                                  b'{"type":"turn.started"}\n' + event(dict(reply="ready")))
        self.assertTrue(tutor.probe(payload))
        run.return_value.stdout = event(dict(reply="maybe"))
        self.assertFalse(tutor.probe(payload))

    def generate(self, deadline=None):
        return tutor.generate("wood", "wood", "log", "name", "normal",
                              ["fail", "private response"], ["madera"], deadline or time.time()*1000+60000)

    def test_private_context(self, run):
        run.return_value.stdout = event(QUESTION)
        self.assertEqual(self.generate(), dict(prompt=QUESTION["prompt"], hint=QUESTION["hint"]))
        args = run.call_args.args[0]
        kwargs = run.call_args.kwargs
        self.assertLessEqual(kwargs["timeout"], 45)
        self.assertFalse(Path(kwargs["cwd"]).exists())
        self.assertNotIn("OPENAI_API_KEY", kwargs["env"])
        for flag in ("--ignore-user-config", "--ephemeral", "read-only", "--no-subagents", "shell_tool"):
            self.assertIn(flag, args)
        self.assertNotIn("wood", " ".join(args))
        self.assertIn(b"fail", kwargs["input"])
        for secret in (b"madera", b"private response"):
            self.assertNotIn(secret, kwargs["input"])

    def test_scaffolding_changes_without_moving_the_goal(self, run):
        for level, phrase in [("guided", b"indirect clue"), ("stretch", b"test transfer")]:
            run.return_value.stdout = event(QUESTION)
            state = dict(support=level, difficulty="steady")
            self.assertTrue(tutor.generate("wood", "wood", "log", "name", "normal",
                                           [], ["madera"], time.time()*1000+60000, state=state))
            self.assertIn(phrase, run.call_args.kwargs["input"])
            run.return_value.stdout = event(dict(verdict="pass", assistance="none",
                                                  misconception="none", feedback="Bien."))
            self.assertTrue(tutor.evaluate("wood", "name", QUESTION["prompt"], "madera",
                                           time.time()*1000+60000, transport=tutor.request, state=state))
            self.assertIn(phrase, run.call_args.kwargs["input"])

    def test_reject_invalid(self, run):
        for change in (dict(target="stone"), dict(hint="MADERA."), dict(hint="Madéra"), dict(reason="other"),
                       dict(mode="request"), dict(prompt="/give wood?"), dict(extra="cmd"),
                       dict(prompt="What is stone in Spanish?"), dict(hint="a"*90)):
            run.return_value.stdout = event(QUESTION | change)
            self.assertIsNone(self.generate())
        for raw in (b"garbage", b'{"type":"item.completed","item":{"type":"command_execution"}}\n'+event(QUESTION)):
            run.return_value.stdout = raw
            self.assertIsNone(self.generate())

    def test_deadline(self, run):
        self.assertIsNone(self.generate(1))
        run.assert_not_called()
        run.side_effect = subprocess.TimeoutExpired("codex", 45)
        self.assertIsNone(self.generate())

    def test_assessment(self, run):
        for value in ("pass", "fail", "uncertain", "invented"):
            run.return_value.stdout = event(dict(verdict=value))
            self.assertEqual(tutor.assess("wood", "request", "Quiero madera", time.time()*1000+60000),
                             value if value in ("pass", "fail") else None)
