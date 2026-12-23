"""Offline JSONL transport tests. All server traffic goes to an in-memory double."""
import io
import json
from pathlib import Path
import queue
import threading
import time
import unittest
from unittest.mock import patch

from worker.app_server import AppServer


class Output:
    """Block like a subprocess pipe until a line arrives or the peer exits."""
    def __init__(self):
        self.lines = queue.Queue()
        self.closed = False

    def readline(self, limit=-1):
        if self.closed:
            return b""
        line = self.lines.get(timeout=5)
        return line if limit < 0 else line[:limit]

    def __iter__(self):
        return iter(self.readline, b"")

    def close(self):
        self.closed = True
        self.lines.put(b"")


class Input(io.BytesIO):
    def __init__(self, peer):
        super().__init__()
        self.peer = peer

    def flush(self):
        for raw in self.getvalue().splitlines():
            self.peer.receive(json.loads(raw))
        self.seek(0)
        self.truncate()

    def close(self):
        self.peer.terminate()
        super().close()


class Peer:
    """Script one reply per turn, including refusals and broken transport."""
    def __init__(self, scenarios, args, options, account):
        self.scenarios = iter(scenarios)
        self.args, self.options = args, options
        self.stdin, self.stdout = Input(self), Output()
        self.returncode = None
        self.received = []
        self.number = 0
        self.account = account

    def poll(self):
        return self.returncode

    def terminate(self):
        self.returncode = 0
        self.stdout.close()

    kill = terminate

    def wait(self, timeout=None):
        self.terminate()
        return self.returncode

    def emit(self, **obj):
        self.stdout.lines.put(json.dumps(obj).encode() + b"\n")

    def receive(self, req):
        self.received.append(req)
        method = req.get("method")
        if method == "initialize":
            self.emit(id=req["id"], result={"userAgent": "test"})
        elif method == "account/read":
            self.emit(id=req["id"], result=dict(account=self.account, requiresOpenaiAuth=True))
        elif method == "thread/start":
            self.emit(id=req["id"], result={"thread": {"id": "test-thread"}})
        elif method == "turn/start":
            self.number += 1
            turn = "turn-" + str(self.number)
            case = next(self.scenarios)
            if isinstance(case, int):
                self.emit(id=req["id"], error={"code": case, "message": "private diagnostic"})
                return
            ids = dict(threadId="test-thread", turnId=turn)
            if case == "early_tool":
                self.emit(method="item/started", params=dict(ids, item={"type": "commandExecution"}))
            self.emit(id=req["id"], result={"turn": {"id": turn}})
            if case == "changed_account":
                self.emit(method="account/updated", params={"authMode": "apiKey"})
            if isinstance(case, threading.Event):
                case.set()
                return
            if case == "blocked":
                return
            if case == "disconnect":
                self.terminate()
                return
            if case == "broken":
                self.stdout.lines.put(b"not JSON\n")
                return
            if case == "oversize":
                self.stdout.lines.put(b"x" * 1048576 + b"\n")
                return
            if case == "approval":
                self.emit(id=975, method="item/commandExecution/requestApproval", params=ids)
            if case == "dynamic":
                self.emit(id=976, method="item/tool/call", params=dict(ids, tool="unavailable"))
            if case == "quota":
                self.emit(method="account/rateLimits/updated",
                          params=dict(rateLimits=dict(secondary=dict(usedPercent=100, resetsAt=time.time()+1800))))
            if case == "tool":
                self.emit(method="item/started", params=dict(ids, item={"type": "commandExecution"}))
            item = {"type": "agentMessage", "id": "answer", "text": json.dumps({"verdict": "pass"})}
            if case == "foreign":
                ids["threadId"] = "other-thread"
            if case == "stale":
                ids["turnId"] = "old-turn"
            if isinstance(case, dict):
                item["text"] = json.dumps(case)
            if case == "malformed":
                item["text"] = "a reply without JSON"
            if case == "duplicate":
                item["text"] = '{"verdict":"pass","verdict":"fail"}'
            if case == "multiple":
                self.emit(method="item/completed", params=dict(ids, item=item))
            self.emit(method="item/completed", params=dict(ids, item=item))
            status = "failed" if case == "failed" else "completed"
            self.emit(method="turn/completed", params=dict(threadId="test-thread", turn=dict(id=turn, status=status)))


class AppServerTests(unittest.TestCase):
    def setUp(self):
        no_processes = patch("subprocess.Popen", side_effect=AssertionError("Unexpected real process"))
        no_processes.start()
        self.addCleanup(no_processes.stop)

    def connect(self, *scenarios, account="chatgpt"):
        self.peers = []
        scripts = iter(scenarios)

        def factory(args, **kwargs):
            proc = Peer(next(scripts), args, kwargs, dict(type=account) if account else None)
            self.peers.append(proc)
            return proc

        server = AppServer(Path(__file__).resolve().with_name("mock-codex.exe"),
                           {"OPENAI_API_KEY": "fixture-only", "UNRELATED": "private"},
                           process_factory=factory)
        self.addCleanup(server.close)
        return server

    def ask(self, server, seconds=1):
        return server.request({"verdict": ["pass", "fail", "uncertain"]},
                              "Compare this expression to the lesson objective.",
                              {"response": "¿Me das una antorcha?"}, (time.time() + seconds) * 1000)

    def test_two_structured_turns_share_one_transport(self):
        with self.connect(["ok", {"verdict": "uncertain"}]) as server:
            self.assertEqual(self.ask(server), {"verdict": "pass"})
            self.assertEqual(server.status, "live")
            self.assertEqual(self.ask(server), {"verdict": "uncertain"})
            peer, = self.peers
            methods = [req.get("method") for req in peer.received]
            self.assertEqual(methods, ["initialize", "initialized", "account/read",
                                       "thread/start", "turn/start", "turn/start"])
            self.assertEqual(peer.options["env"], {})
            self.assertIs(peer.received[2]["params"]["refreshToken"], False)
            self.assertTrue(server.submitted)
            thread = peer.received[3]["params"]
            self.assertTrue(thread["ephemeral"])
            self.assertEqual(thread["sandbox"], "read-only")
            self.assertEqual(thread["approvalPolicy"], "never")
            self.assertFalse(peer.received[4]["params"]["outputSchema"]["additionalProperties"])
            self.assertNotIn("antorcha", " ".join(peer.args))
            self.assertNotIn("antorcha", json.dumps(peer.received[:4]))
            self.assertIn("antorcha", json.dumps(peer.received[4]))
            self.assertFalse(peer.options.get("shell"))
        self.assertIsNotNone(peer.poll())
        self.assertFalse(Path(peer.options["cwd"]).exists())

    def test_long_visit_rotates_context_without_replaying_a_turn(self):
        with self.connect(["ok"] * 32, ["ok"]) as server:
            for _ in range(33):
                self.assertEqual(self.ask(server), {"verdict": "pass"})
            self.assertEqual(len(self.peers), 2)
            self.assertIsNotNone(self.peers[0].poll())
            self.assertEqual([sum(r.get("method") == "turn/start" for r in p.received)
                              for p in self.peers], [32, 1])

    def test_reject_bad_data_and_tools(self):
        for case in ("broken", "oversize", "malformed", "duplicate", "multiple", "failed", "tool",
                     "early_tool", "foreign", "stale",
                     {}, {"verdict": 3}, {"verdict": "other"}, {"verdict": "pass", "extra": "command"}):
            with self.subTest(case=case), self.connect([case]) as server:
                self.assertIsNone(self.ask(server))
                self.assertNotEqual(server.status, "live")

    def test_decline_approval_even_if_valid_message_follows(self):
        with self.connect(["approval"]) as server:
            self.assertIsNone(self.ask(server))
            response, = [r for r in self.peers[-1].received if r.get("id") == 975]
            self.assertTrue("error" in response or response["result"]["decision"] in ("decline", "cancel"))
        with self.connect(["dynamic"]) as server:
            self.assertIsNone(self.ask(server))
            self.assertNotEqual(server.status, "live")

    def test_expired_deadline_never_sends_a_prompt(self):
        with self.connect(["ok"]) as server:
            self.assertIsNone(self.ask(server, -1))
            self.assertFalse(server.submitted)
            self.assertFalse(any(r.get("method") == "turn/start"
                                 for peer in self.peers for r in peer.received))

    def test_authentication_and_usage_errors(self):
        for code, status in ((401, "auth_required"), (429, "usage_limit"), ("quota", "usage_limit"),
                             ("changed_account", "auth_required")):
            with self.subTest(code=code), self.connect([code]) as server:
                self.assertIsNone(self.ask(server))
                self.assertEqual(server.status, status)

    def test_no_prompt_without_chatgpt_sign_in(self):
        for account in (None, "apiKey", "unknown"):
            with self.subTest(account=account), self.connect(["ok"], account=account) as server:
                self.assertIsNone(self.ask(server))
                self.assertEqual(server.status, "auth_required")
                self.assertFalse(server.submitted)
                self.assertNotIn("antorcha", json.dumps(self.peers[0].received))

    def test_inflight_request_can_be_cancelled_without_queuing_other_work(self):
        blocked = threading.Event()
        got = []
        with self.connect([blocked], ["ok"]) as server:
            caller = threading.Thread(target=lambda: got.append(self.ask(server, 3)))
            caller.start()
            self.assertTrue(blocked.wait(2))
            self.assertIsNone(self.ask(server))
            self.assertEqual(self.peers[0].number, 1)
            server.close()
            caller.join(timeout=2)
            self.assertEqual(got, [None])
            self.assertEqual(server.status, "offline")
            self.assertEqual(self.ask(server), {"verdict": "pass"})

    def test_timeout_and_disconnect_reconnect_only_on_next_request(self):
        for case in ("blocked", "disconnect"):
            with self.subTest(case=case), self.connect([case], ["ok"]) as server:
                start = time.monotonic()
                self.assertIsNone(self.ask(server, 0.3))
                self.assertLess(time.monotonic() - start, 3)
                self.assertEqual(server.status, "connection_failure")
                first, = self.peers
                self.assertIsNotNone(first.poll())
                self.assertEqual(self.ask(server), {"verdict": "pass"})
                self.assertEqual(len(self.peers), 2)


if __name__ == "__main__":
    unittest.main()
