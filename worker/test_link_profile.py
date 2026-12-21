"""Read-only profile links using disposable real LFL state and simulated transport."""
import json
from pathlib import Path
import subprocess
import sys
import tempfile
import unittest
from uuid import uuid4

from worker import link_profile, worker


class LinkTests(unittest.TestCase):
    def setUp(self):
        tmp = tempfile.TemporaryDirectory()
        self.addCleanup(tmp.cleanup)
        self.root = Path(tmp.name).resolve()
        self.source = self.root / str(uuid4())
        self.target = self.root / str(uuid4())
        self.bank = self.root / "bank.json"
        self.bank.write_text(json.dumps([dict(id="torch", en="torch", es="antorcha",
                                              example="Trae una antorcha.")]), "utf8")

    def call(self, profile, action, transport=None, **kwargs):
        req = dict(v=1, id=str(uuid4()), session=str(uuid4()), profile=profile.name,
                   action=action, **kwargs)
        return worker.run(req, self.root, self.bank, transport=transport)

    def cli(self, option):
        subprocess.run([sys.executable, "-I", link_profile.__file__, self.target, option],
                       capture_output=True, check=True)

    def test_read_only_link_and_unlink(self):
        q = self.call(self.source, "ask", word="torch")
        self.call(self.source, "answer", answer="antorcha", rev=q["rev"], pending=q["pending"])
        state = self.source / "state" / "state.json"
        before = state.read_bytes()
        self.call(self.target, "sync")
        self.assertEqual(link_profile.evidence(self.target, "torch"), [])
        self.cli(self.source)
        with self.assertRaises(FileExistsError):
            link_profile.configure(self.target, self.source)
        self.assertEqual(link_profile.evidence(self.target, "wood"), [])
        calls = []

        def model(fields, instruction, context, deadline):
            calls.append(context["state"])
            return None

        result = self.call(self.target, "opportunity", transport=model, fact="torch", live=True)
        self.assertEqual(calls[0]["linked_spanish"], [dict(result="pass", independent=True)])
        self.assertEqual(calls[0]["history"], [])
        self.assertEqual(result["mode"], "name")
        self.assertEqual(result["levels"], {})
        self.assertEqual(state.read_bytes(), before)
        self.cli("--unlink")
        self.assertEqual(link_profile.evidence(self.target, "torch"), [])

    def test_unrecognized_file_is_never_removed(self):
        self.target.mkdir()
        config = self.target.with_suffix(".lfl-link.json")
        config.write_text("{}", encoding="utf8")
        self.assertEqual(link_profile.evidence(self.target, "torch"), [])
        with self.assertRaises(ValueError):
            link_profile.configure(self.target, None)
        self.assertTrue(config.exists())
