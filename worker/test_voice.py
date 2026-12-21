import io
import json
import os
import unittest
from unittest.mock import patch

from worker import voice

REQUEST = dict(action="talk", model="local", line="One torch?",
               context=dict(speaker=dict(name="Inés", private="secret"), scene="mine",
                            memory="one favour", recent=["earlier"] * 4, known=["antorcha"]))
CONFIG = dict(VECINO_LOCAL_URL="http://127.0.0.1:8080/v1/chat/completions",
              VECINO_LOCAL_MODEL="example")
FALLBACK = dict(line="One torch?", expression="talk")


@patch.dict(os.environ, CONFIG, clear=True)
@patch.object(voice, "build_opener")
class Dialogue(unittest.TestCase):
    def test_offline(self, opener):
        self.assertEqual(voice.respond(dict(REQUEST, model="off")), FALLBACK)
        os.environ["VECINO_LOCAL_URL"] = "http://example.org"
        self.assertEqual(voice.respond(REQUEST), FALLBACK)
        os.environ.update(VECINO_HOSTED_URL="https://example.org", VECINO_HOSTED_MODEL="x")
        self.assertEqual(voice.respond(dict(REQUEST, model="hosted")), FALLBACK)
        opener.assert_not_called()

    def test_bounded_data(self, opener):
        def respond(**fields):
            message = dict(content=json.dumps(fields))
            opener.return_value.open.return_value = io.BytesIO(
                json.dumps(dict(choices=[dict(message=message)])).encode())
            return voice.respond(REQUEST)
        good = dict(line="Una antorcha", expression="wink", language="es")
        self.assertEqual(respond(**good), dict(line="Una antorcha", expression="wink"))
        request = opener.return_value.open.call_args.args[0]
        self.assertNotIn("Authorization", request.headers)
        self.assertNotIn(b"secret", request.data)
        self.assertEqual(request.data.count(b"earlier"), 3)
        for change in (dict(line="/give"), dict(expression="other"), dict(intent="trade"),
                       dict(language="fr"), dict(line="a"*161)):
            self.assertEqual(respond(**(good | change)), FALLBACK)

    def test_timeout(self, opener):
        opener.return_value.open.side_effect = TimeoutError()
        self.assertEqual(voice.respond(REQUEST), FALLBACK)

    @patch.object(voice.subprocess, "run")
    def test_windows_voice(self, run, opener):
        with patch.object(voice.sys, "platform", "win32"):
            voice.respond(dict(REQUEST, action="speak", volume=0))
            run.assert_not_called()
            self.assertEqual(voice.respond(dict(REQUEST, action="speak", speed=8)), FALLBACK)
            self.assertEqual(run.call_args.kwargs["env"]["VECINO_RATE"], "3")
            self.assertNotIn(REQUEST["line"], run.call_args.args[0][-1])
            self.assertIn("es-ES", run.call_args.args[0][-1])
            opener.assert_not_called()
