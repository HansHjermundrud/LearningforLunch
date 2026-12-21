import unittest
from unittest.mock import patch

from worker import check_connection as check


class ConnectionTest(unittest.TestCase):
    def setUp(self):
        def mock(obj, name):
            p = patch.object(obj, name)
            self.addCleanup(p.stop)
            return p.start()

        mock(check.codex_tutor, "installation").return_value = ("codex", {})
        self.server = mock(check, "AppServer").return_value.__enter__.return_value
        self.server.request.return_value = None
        self.server.status = "connection_failure"
        self.server.submitted = False
        self.login = mock(check, "login_status")
        self.login.return_value = "chatgpt"
        self.fallback = mock(check.codex_tutor, "request")
        self.valid = dict(target="wood", mode="name", reason="action",
                          prompt="What is wood in Spanish?", hint="Think of trees.")
        self.fallback.return_value = self.valid

    def test_preferred_transport(self):
        self.server.request.return_value = self.valid
        report = check.probe()
        self.assertEqual(report, dict(status="live", transport="app-server",
                                      prompt=self.valid["prompt"], hint=self.valid["hint"]))
        self.fallback.assert_not_called()

    def test_no_replay(self):
        self.server.submitted = True
        self.assertEqual(check.probe()["status"], "connection_failure")
        self.fallback.assert_not_called()

    def test_rejected_output_is_not_live(self):
        self.server.request.return_value = dict(self.valid, hint="Madera")
        self.server.status = "live"
        self.assertEqual(check.probe()["status"], "connection_failure")
        self.fallback.assert_not_called()

    def test_fallback_requires_chatgpt(self):
        self.login.return_value = "auth_required"
        self.assertEqual(check.probe()["status"], "auth_required")
        self.fallback.assert_not_called()
        self.login.return_value = "chatgpt"
        self.assertEqual(check.probe()["transport"], "exec")
        self.fallback.assert_called_once()

    def test_no_retry_on_limit_or_auth(self):
        for status in ("usage_limit", "auth_required"):
            self.server.status = status
            self.assertEqual(check.probe()["status"], status)
        self.login.assert_not_called()
        self.fallback.assert_not_called()
