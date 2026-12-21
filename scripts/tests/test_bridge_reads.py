"""Regression coverage for the retired dashboard's read-only bridge boundary."""
import json
import os
from pathlib import Path
import shutil
import subprocess
import sys
import tempfile
import unittest

PROJECT = Path(__file__).resolve().parents[2]


class BridgeReads(unittest.TestCase):
    def setUp(self):
        temp = tempfile.TemporaryDirectory()
        self.addCleanup(temp.cleanup)
        self.root = Path(temp.name)
        scripts = self.root / "scripts"
        scripts.mkdir()
        for module in (PROJECT / "scripts").glob("*.py"):
            shutil.copy2(module, scripts)
        self.state = self.root / "state"
        self.state.mkdir()

    def request(self, **request):
        return subprocess.run(
            [sys.executable, "-I", "-X", "utf8", str(PROJECT / "dashboard" / "bridge.py")],
            cwd=self.root, env=dict(os.environ, CLAUDE_PROJECT_DIR=str(self.root),
                                    LEARN_NOW="2026-06-01T12:00:00+00:00"),
            input=json.dumps(request), encoding="utf-8", capture_output=True, timeout=15,
        )

    def contents(self):
        return {p: (p.stat().st_mtime_ns, p.read_bytes())
                for p in self.state.rglob("*") if p.is_file()}

    def test_snapshot_does_not_write(self):
        started = self.request(kind="command", module="state",
                               args=["start", "Spanish", "--slug", "spain"])
        self.assertEqual(started.returncode, 0, started.stderr)
        before = self.contents()
        result = self.request(kind="snapshot")
        self.assertEqual(result.returncode, 0, result.stderr)
        self.assertEqual(json.loads(result.stdout)["active_topic"], "spain")
        self.assertEqual(before, self.contents())

    def test_corrupt_state_untouched(self):
        (self.state / "state.json").write_bytes(b"{")
        before = self.contents()
        self.assertNotEqual(self.request(kind="snapshot").returncode, 0)
        self.assertEqual(before, self.contents())

    def test_reject_unknown_module(self):
        result = self.request(kind="command", module="hook", args=[])
        self.assertNotEqual(result.returncode, 0)
        self.assertIn("Unsupported engine module", result.stderr)
        self.assertFalse(self.contents())
