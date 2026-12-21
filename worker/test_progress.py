"""Read-only progress projection from LFL attempt histories."""
import unittest

from worker.worker import progress


class ProgressTest(unittest.TestCase):
    def test_new_profile(self):
        self.assertEqual(progress([], "visit"), dict(
            attempts=0, independent=0, assisted=0, practiced=0, visit=0,
            lastWord="", lastMode="", lastResult="", lastIndependent=False, nextMode="name"))

    def test_independent_credit_and_assistance_are_distinct(self):
        records = [
            dict(node="wood", check="name", result="pass", independent=True, note="old"),
            dict(node="torch", check="name", result="fail", independent=True, note="new"),
            dict(node="wood", check="request", result="pass", independent=False, note="new"),
        ]
        self.assertEqual(progress(records, "new"), dict(
            attempts=3, independent=1, assisted=1, practiced=2, visit=2, lastWord="wood",
            lastMode="request", lastResult="pass", lastIndependent=False, nextMode="request"))
        self.assertEqual(progress(records, "reopened")["visit"], 0)

    def test_transfer_review_and_repair(self):
        records = []
        for mode, expected in (("name", "request"), ("request", "explain"), ("explain", "review")):
            records.append(dict(node="wood", check=mode, result="pass", independent=True))
            self.assertEqual(progress(records, "new")["nextMode"], expected)
        records.append(dict(node="wood", check="request", result="partial", independent=True))
        summary = progress(records, "new")
        self.assertEqual(summary["nextMode"], "request")
        self.assertEqual(summary["independent"], 3)
        self.assertEqual(summary["assisted"], 0)
