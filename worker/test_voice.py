import io
import json
import os
import subprocess
import sys
import unittest
from unittest.mock import patch

from worker import voice

REQUEST = dict(action="speak", line="Una antorcha")


@patch.dict(os.environ, {}, clear=True)
class VoiceControls(unittest.TestCase):
    @patch.object(voice, "speak")
    def test_only_bounded_local_speech(self, speak):
        for action, line in (("other", "Hola"), ("speak", "/give"), ("speak", "a"*321),
                             ("speak", "https://example.org")):
            self.assertFalse(voice.respond(dict(action=action, line=line))["spoken"])
        speak.assert_not_called()

    @patch.object(voice, "speak", return_value=True)
    def test_multiline_caption_keeps_model_answer_and_speed(self, speak):
        result = voice.respond(dict(REQUEST, line="¡Bien!\r\n\nHe cortado madera.", speed=-3))
        self.assertTrue(result["spoken"])
        speak.assert_called_once_with("¡Bien! He cortado madera.", 70, -3)
        for line in ("Hola\n/give", "Hola\nhttps://example.org", "Hola\t", "a\n" * 161):
            self.assertFalse(voice.respond(dict(REQUEST, line=line))["spoken"])
        self.assertEqual(speak.call_count, 1)

    @patch.object(voice.subprocess, "run")
    def test_windows_voice(self, run):
        with patch.object(voice.sys, "platform", "win32"):
            voice.respond(dict(REQUEST, action="speak", volume=0))
            run.assert_not_called()
            run.return_value.returncode = 0
            run.return_value.stdout = b"es-ES"
            result = voice.respond(dict(REQUEST, action="speak", speed=8))
            self.assertTrue(result["spoken"])
            self.assertEqual(run.call_args.kwargs["env"]["VECINO_RATE"], "3")
            self.assertNotIn(REQUEST["line"], run.call_args.args[0][-1])
            self.assertIn("es-ES", run.call_args.args[0][-1])

    @patch.object(voice.subprocess, "run")
    def test_probe_reports_failure(self, run):
        with patch.object(voice.sys, "platform", "win32"):
            run.return_value.returncode = 0
            run.return_value.stdout = b""
            self.assertFalse(voice.respond(dict(action="probe"))["available"])
            run.side_effect = TimeoutError()
            self.assertFalse(voice.respond(dict(action="probe"))["spoken"])


class SpanishSpeech(unittest.TestCase):
    @patch.dict(os.environ, VECINO_RENDER_ONLY="1", VECINO_PIPER_MODEL="test.onnx")
    @patch.object(voice, "speak")
    def test_client_checks_never_play_sound(self, speak):
        import wave
        for audible in (False, True):
            data = io.BytesIO()
            with wave.open(data, "wb") as wav:
                wav.setparams((1, 2, 22050, 0, "NONE", ""))
                wav.writeframes(bytes([0, int(audible)]) * 100)
            with patch.object(voice, "spanish_wav", return_value=data.getvalue()):
                result = voice.respond(REQUEST)
                self.assertEqual(result["rendered"], audible)
                self.assertFalse(result["spoken"])
                with patch.dict(os.environ, VECINO_SIMULATE_PLAYBACK="1"), patch.object(voice.time, "sleep") as wait:
                    voice.respond(REQUEST)
                    if audible:
                        wait.assert_called_once_with(100 / 22050)
                    else:
                        wait.assert_not_called()
        speak.assert_not_called()

    def test_no_implicit_native_library(self):
        with self.assertRaises(ValueError):
            voice.spanish_wav("relative", "Hola", 70, 0)

    @unittest.skipUnless(os.name == "nt", "Windows sound fallback")
    @patch.dict(os.environ, VECINO_PIPER_MODEL="configured")
    @patch("winsound.PlaySound")
    @patch.object(voice, "spanish_wav", return_value=b"mock WAV")
    @patch.object(voice.subprocess, "run")
    def test_neural_voice_has_priority(self, run, generate, playback):
        run.return_value.returncode = 2
        result = voice.respond(dict(action="speak", line="Hola", speed=-2))
        self.assertTrue(result["spoken"])
        generate.assert_called_once_with("configured", "Hola", 70, -2)
        run.assert_not_called()
        playback.assert_called_once()
        self.assertEqual(playback.call_args.args[0], b"mock WAV")

    @patch.dict(os.environ, VECINO_PIPER_MODEL="missing.onnx")
    @patch.object(voice.subprocess, "run")
    def test_broken_model_does_not_change_voice(self, run):
        response = voice.respond(REQUEST)
        self.assertFalse(response["spoken"])
        self.assertIn("Piper", response["error"])
        run.assert_not_called()

    @unittest.skipUnless(os.environ.get("VECINO_PIPER_MODEL"), "Optional Piper model not configured")
    def test_worker_serves_burst_and_recovers_after_invalid_request(self):
        lines = ["He cortado madera.", "¡Bien!\n¿Me das pan?", "Una antorcha."] * 3
        requests = [json.dumps(dict(REQUEST, line=line, speed=-3)) for line in lines]
        requests.insert(2, "{broken")
        child = subprocess.run([sys.executable, "-I", "-B", "-X", "utf8", voice.__file__, "--serve"],
                               input="\n".join(requests) + "\n", capture_output=True, encoding="utf-8",
                               env=dict(os.environ, VECINO_RENDER_ONLY="1"), timeout=45, check=True)
        replies = [json.loads(row) for row in child.stdout.splitlines()]
        self.assertEqual(len(replies), len(requests))
        self.assertIn("error", replies.pop(2))
        for response in replies:
            self.assertTrue(response["rendered"])
            self.assertFalse(response["spoken"])
            self.assertNotIn("error", response)

    @unittest.skipUnless(os.name == "nt" and os.environ.get("VECINO_PIPER_MODEL"),
                         "Optional Piper model not configured")
    def test_emotions_are_distinct_and_repeatable(self):
        import wave
        model = os.environ["VECINO_PIPER_MODEL"]
        outputs = {}
        for emotion in ["neutral", *voice.TONES]:
            args = model, "¡Otra vez en casa!", 70, -1, emotion
            data = voice.spanish_wav(*args)
            self.assertEqual(data, voice.spanish_wav(*args))
            with wave.open(io.BytesIO(data)) as wav:
                self.assertTrue(any(wav.readframes(wav.getnframes())))
                outputs[emotion] = wav.getnframes()
        self.assertGreater(outputs["sad"], outputs["neutral"])
        self.assertEqual(len(outputs), len(set(outputs.values())))

    @unittest.skipUnless(os.name == "nt" and os.environ.get("VECINO_PIPER_MODEL"),
                         "Optional Piper model not configured")
    def test_render_pcm_without_playback(self):
        import wave
        rendered = []
        for speed in (0, -1, -3):
            data = voice.spanish_wav(os.environ["VECINO_PIPER_MODEL"], "He cortado madera.", 70, speed)
            with wave.open(io.BytesIO(data)) as wav:
                self.assertEqual(wav.getnchannels(), 1)
                self.assertEqual(wav.getsampwidth(), 2)
                self.assertGreater(wav.getframerate(), 0)
                samples = wav.readframes(wav.getnframes())
                self.assertTrue(any(samples))
                rendered.append(samples)
        self.assertGreater(len(rendered[1]), len(rendered[0]))
        self.assertGreater(len(rendered[2]), len(rendered[1]))
        hits = voice.spanish_wav.cache_info().hits
        for _ in range(5):
            replay = voice.spanish_wav(os.environ["VECINO_PIPER_MODEL"], "He cortado madera.", 70, -3)
            self.assertEqual(replay, data)
        self.assertEqual(voice.spanish_wav.cache_info().hits, hits + 5)
