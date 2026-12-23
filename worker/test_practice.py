"""Exercise voluntary practice and confirmed crafting with a simulated tutor and real LFL."""
import unittest

from worker import test_learning_loop


class PracticeTests(unittest.TestCase):
    def setUp(self):
        self.loop = test_learning_loop.LearningLoopTests()
        self.addCleanup(self.loop.doCleanups)
        self.loop.setUp()

    def question(self, action, mode):
        q = self.loop.call("opportunity", fact=action, word="torch")
        self.assertTrue(q["live"])
        self.assertEqual(q["mode"], mode)
        self.assertEqual(self.loop.calls[-1]["action"], action)
        self.assertEqual(self.loop.calls[-1]["target"], "torch")
        return q

    def master_torch(self):
        for mode, answer in (("name", "Antorcha."), ("request", "¿Me das una antorcha?"),
                             ("explain", "Necesito una antorcha para ver en la cueva.")):
            q = self.question("craft", mode)
            result = self.loop.call("answer", q, answer=answer)
            self.assertTrue(result["independent"])
        self.assertEqual(result["progress"]["nextMode"], "review")

    def test_missing_live_grading_keeps_explanation_ready_for_later(self):
        for answer in ("Antorcha.", "¿Me das una antorcha?"):
            q = self.loop.ask()
            result = self.loop.call("answer", q, answer=answer)
        self.assertEqual(result["progress"]["nextMode"], "explain")
        q = self.loop.call("opportunity", fact="practice", word="torch", canExplain=False)
        self.assertEqual(q["mode"], "request")
        result = self.loop.call("answer", q, answer="¿Me das una antorcha?")
        self.assertEqual(result["progress"]["nextMode"], "explain")
        self.assertEqual(self.loop.ask()["mode"], "explain")

    def test_optional_hint_preserves_mastery_until_due(self):
        self.master_torch()
        schedule = [(c["check"], c["due"], c["reps"]) for c in self.loop.deck()]
        hint = self.loop.call("hint", self.question("practice", "request"))
        guided = self.loop.call("answer", hint, answer="¿Me prestas una antorcha?")
        self.assertFalse(guided["independent"])
        self.assertEqual(guided["progress"]["assisted"], 1)
        self.assertEqual(guided["progress"]["nextMode"], "review")
        self.assertEqual(schedule, [(c["check"], c["due"], c["reps"]) for c in self.loop.deck()])
        calls = len(self.loop.calls)
        self.assertFalse(self.loop.call("opportunity", fact="craft", word="torch")["pending"])
        self.assertEqual(calls, len(self.loop.calls))
        self.loop.date = min(due for _, due, _ in schedule)
        self.assertTrue(self.loop.call("opportunity", fact="craft", word="torch")["pending"])
        self.assertTrue(self.loop.calls[-1]["state"]["due"])

    def test_repeated_craft_and_optional_practice(self):
        self.master_torch()
        calls = len(self.loop.calls)
        self.assertFalse(self.loop.call("opportunity", fact="craft", word="torch")["pending"])
        self.assertEqual(calls, len(self.loop.calls))
        schedule = [(c["check"], c["due"], c["reps"]) for c in self.loop.deck()]
        q = self.question("practice", "request")
        result = self.loop.call("answer", q, answer="¿Me prestas una antorcha?")
        self.assertEqual(result["progress"]["independent"], 4)
        self.assertEqual(result["progress"]["practiced"], 1)
        self.assertEqual(schedule, [(c["check"], c["due"], c["reps"]) for c in self.loop.deck()])

    def test_repair_after_crafting_and_hinted_practice(self):
        q = self.question("craft", "name")
        self.loop.verdict = "fail"
        self.loop.call("answer", q, answer="Piedra.")
        repair = self.question("practice", "name")
        self.assertNotEqual(repair["question"], q["question"])
        self.assertEqual(self.loop.calls[-1]["state"]["history"][-1]["misconception"], "meaning")
        self.loop.verdict = "pass"
        hint = self.loop.call("hint", repair)
        guided = self.loop.call("answer", hint, answer="Antorcha.")
        self.assertEqual(guided["progress"]["assisted"], 1)
        self.assertEqual(guided["progress"]["nextMode"], "name")
        self.assertFalse(guided["independent"])
        self.assertLessEqual(guided["quality"], 2)
        followup = self.question("craft", "name")
        passed = self.loop.call("answer", followup, answer="Una antorcha.")
        self.assertEqual(passed["progress"]["nextMode"], "request")
        self.assertEqual(passed["progress"]["independent"], 1)
        self.assertEqual(passed["progress"]["visit"], 3)
