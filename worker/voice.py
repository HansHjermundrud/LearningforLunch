"""Local Spanish speech only. Captions stay available without a voice."""
import json
import io
from functools import lru_cache
import os
from pathlib import Path
import shutil
import subprocess
import sys
import time
import wave


def safe_line(value, limit=160):
    return (isinstance(value, str) and 0 < len(value) <= limit and value.isprintable()
            and bool(value.strip()) and not value.lstrip().startswith("/")
            and not any(mark in value for mark in ("§", "://", "www.")))


WINDOWS = r"""
$ErrorActionPreference = 'Stop'
try {
    Add-Type -AssemblyName System.Speech
    $speaker = New-Object System.Speech.Synthesis.SpeechSynthesizer
    $voice = $speaker.GetInstalledVoices() | Where-Object {
        $_.Enabled -and $_.VoiceInfo.Culture.Name -eq 'es-ES'
    } | Select-Object -First 1
    if ($voice) {
        $speaker.SelectVoice($voice.VoiceInfo.Name)
        $speaker.Volume = [int]$env:VECINO_VOLUME
        $speaker.Rate = [int]$env:VECINO_RATE
        $speaker.Speak($env:VECINO_CAPTION)
        Write-Output 'es-ES'
        exit 0
    }
} catch {
    # OneCore voices can be available even without desktop SAPI.
} finally { if ($speaker) { $speaker.Dispose() } }
Add-Type -AssemblyName System.Runtime.WindowsRuntime
$engine = [Windows.Media.SpeechSynthesis.SpeechSynthesizer,Windows.Media.SpeechSynthesis,ContentType=WindowsRuntime]
$spanish = $engine::AllVoices | Where-Object { $_.Language -eq 'es-ES' } | Select-Object -First 1
if (!$spanish) { exit 2 }
$synth = $engine::new()
try {
    $synth.Voice = $spanish
    $synth.Options.AudioVolume = [double]$env:VECINO_VOLUME / 100
    $synth.Options.SpeakingRate = 1.0 + [double]$env:VECINO_RATE / 10
    $action = $synth.SynthesizeTextToStreamAsync($env:VECINO_CAPTION)
    $asTask = [System.WindowsRuntimeSystemExtensions].GetMethods() | Where-Object {
        $_.Name -eq 'AsTask' -and $_.IsGenericMethod -and $_.GetGenericArguments().Count -eq 1 -and
        $_.GetParameters().Count -eq 1 -and $_.GetParameters()[0].ParameterType.Name -eq 'IAsyncOperation`1'
    } | Select-Object -First 1
    $type = [Windows.Media.SpeechSynthesis.SpeechSynthesisStream,Windows.Media.SpeechSynthesis,ContentType=WindowsRuntime]
    $stream = $asTask.MakeGenericMethod($type).Invoke($null, @($action)).Result
    $audio = [System.IO.WindowsRuntimeStreamExtensions]::AsStreamForRead($stream)
    $player = New-Object System.Media.SoundPlayer
    $player.Stream = $audio
    $player.PlaySync()
    Write-Output 'es-ES'
} finally { $synth.Dispose() }
"""


@lru_cache(maxsize=1)
def load_piper(model):
    path = Path(model)
    if not path.is_absolute() or not path.is_file() or path.suffix != ".onnx":
        raise ValueError("Expected an absolute Piper model path")
    config = json.loads(Path(str(path) + ".json").read_text("utf-8"))
    if config.get("language", {}).get("code") != "es_ES":
        raise ValueError("Expected a Spain Spanish voice")
    import onnxruntime as ort
    from piper_tts import PiperConfig, PiperVoice
    # Leave CPU capacity for the integrated server and rendering.
    options = ort.SessionOptions()
    options.intra_op_num_threads = 2
    session = ort.InferenceSession(str(path), sess_options=options, providers=["CPUExecutionProvider"])
    return PiperVoice(session=session, config=PiperConfig.from_dict(config))


# Relative pitch at the start, middle and end, articulation length, gain.
# Keep the selected learner rate as the baseline and avoid boosting peaks.
TONES = {
    "laugh": (1.06, 1.13, 1.02, 1.05, 1.0),
    "sad": (0.99, 0.94, 0.88, 1.09, 0.86),
    "angry": (0.94, 1.04, 0.93, 0.95, 1.0),
    "startled": (1.14, 1.05, 1.01, 1.02, 1.0),
    "happy": (1.01, 1.11, 1.04, 1.03, 1.0),
    "sleepy": (0.98, 0.91, 0.86, 1.12, 0.88),
    "skeptical": (0.96, 0.92, 1.13, 1.04, 0.97),
    "relief": (1.09, 0.98, 0.91, 1.06, 0.94),
    "playful": (1.02, 1.12, 0.98, 1.04, 1.0),
    "exasperated": (1.11, 0.94, 0.89, 1.02, 0.96),
}


def contour(data, rate, emotion):
    import numpy as np
    start, middle, end, _, gain = TONES[emotion]
    samples = np.frombuffer(data, dtype="<i2")
    # Integrate a continuous playback-rate curve to avoid clicks at joins.
    pos = np.arange(int(len(samples)/min(start, middle, end, .83)) + 1)
    u = pos / max(len(samples), 1)
    ratio = np.interp(u, [0, .48, 1], [start, middle, end])
    if emotion == "laugh":
        ratio += .035 * np.sin(2*np.pi*4.6*pos/rate)
    elif emotion == "sad":
        ratio += .018 * np.sin(2*np.pi*5.2*pos/rate) * np.minimum(u*2, 1)
    elif emotion == "angry":
        ratio += .065 * np.exp(-pos/(.12*rate))
    elif emotion == "playful":
        ratio += .034 * np.sin(2*np.pi*2.1*pos/rate)
    index = np.cumsum(ratio) - ratio[0]
    index = index[index < len(samples)]
    out = np.interp(index, np.arange(len(samples)), samples)
    return (out * gain).astype("<i2").tobytes()


@lru_cache(maxsize=5)
def spanish_wav(model, line, volume, speed, emotion="neutral"):
    """Replay the same samples. Keep a few clips in memory for this visit only."""
    voice = load_piper(model)
    from piper_tts import SynthesisConfig
    # Give beginners extra space between sentences as well as slower syllables.
    length = 1.08 - speed * 0.13
    if emotion in TONES:
        length *= TONES[emotion][3]
    settings = SynthesisConfig(length_scale=length, volume=volume / 100,
                               noise_w_scale=0.0,
                               sentence_silence=0.25 + max(0, -speed) * 0.13)
    # Disable inline phoneme directives in untrusted text.
    plain = line.replace("[", " ").replace("]", " ").strip()
    if not plain:
        raise ValueError("No text to speak")
    out = io.BytesIO()
    with wave.open(out, "wb") as wav:
        # A little lead-in keeps the first syllable away from device startup.
        rate = voice.config.sample_rate
        wav.setparams((1, 2, rate, 0, "NONE", ""))
        silence = bytes((rate // 8) * 2)
        wav.writeframes(silence)
        voice.synthesize_wav(plain, wav, syn_config=settings, set_wav_format=False)
        wav.writeframes(silence)
    with wave.open(io.BytesIO(out.getvalue())) as wav:
        samples = wav.readframes(wav.getnframes())
        if not any(samples):
            raise ValueError("No speech samples")
    if emotion in TONES:
        out = io.BytesIO()
        with wave.open(out, "wb") as wav:
            wav.setparams((1, 2, rate, 0, "NONE", ""))
            wav.writeframes(contour(samples, rate, emotion))
    return out.getvalue()


def speak(line, volume, speed, emotion="neutral"):
    volume = max(0, min(100, int(volume)))
    speed = max(-3, min(3, int(speed)))
    if not volume:
        return False
    model = os.environ.get("VECINO_PIPER_MODEL")
    if model:
        # A broken model must stay silent instead of switching voices.
        audio = spanish_wav(model, line, volume, speed, *([emotion] if emotion in TONES else []))
        if sys.platform == "win32":
            import winsound
            winsound.PlaySound(audio, winsound.SND_MEMORY | winsound.SND_NODEFAULT)
            return True
        if shutil.which("aplay"):
            return subprocess.run(["aplay", "-q"], input=audio, timeout=65).returncode == 0
        return False
    env = {k: v for k, v in os.environ.items() if not k.startswith("VECINO_")}
    if emotion in TONES:
        speed = max(-3, min(3, speed + (-1 if emotion == "sad" else 1)))
    text = line
    if sys.platform == "win32":
        env.update(VECINO_CAPTION=line, VECINO_VOLUME=str(volume), VECINO_RATE=str(speed))
        args = ["powershell.exe", "-NoProfile", "-NonInteractive", "-Command", WINDOWS]
    elif sys.platform == "darwin":
        args = ["/usr/bin/say", "-v", "Mónica", "-r", str(165 + speed * 20)]
        text = f"[[volm {volume / 100:.2f}]]" + line.replace("[[", "")
    else:
        return False
    try:
        result = subprocess.run(args, input=text.encode(), stdout=subprocess.PIPE, stderr=subprocess.DEVNULL,
                                timeout=65, env=env, creationflags=getattr(subprocess, "CREATE_NO_WINDOW", 0))
        if result.returncode == 0 and (sys.platform != "win32" or result.stdout.strip() == b"es-ES"):
            return True
    except (OSError, subprocess.TimeoutExpired):
        pass
    return False


def respond(request):
    result = dict(spoken=False, available=False, voice="", error="No speakable text")
    if request.get("action") not in ("speak", "probe"):
        return result
    line = "Buenas, soy Antonio y vamos a jugar juntos." if request["action"] == "probe" else request.get("line")
    # Captions may contain explicit line breaks. Validate each line so joining
    # them cannot disguise a slash command, control character or oversized text.
    if isinstance(line, str) and 0 < len(line) <= 320:
        parts = [part for part in line.replace("\r\n", "\n").split("\n") if part.strip(" ")]
        if not parts or not all(safe_line(part, 320) for part in parts):
            return result
        line = " ".join(part.strip() for part in parts)
        try:
            volume = max(0, min(100, int(request.get("volume", 70))))
            speed = max(-3, min(3, int(request.get("speed", 0))))
            if not volume:
                result["error"] = "Voice muted"
                return result
            emotion = request.get("emotion", "neutral")
            tone = (emotion,) if emotion in TONES else ()
            if os.environ.get("VECINO_RENDER_ONLY") == "1":
                audio = spanish_wav(os.environ.get("VECINO_PIPER_MODEL", ""), line, volume, speed, *tone)
                with wave.open(io.BytesIO(audio)) as wav:
                    result["rendered"] = any(wav.readframes(wav.getnframes()))
                    # Keep cancellation testable even when synthesis finishes in a few ticks.
                    if result["rendered"] and os.environ.get("VECINO_SIMULATE_PLAYBACK") == "1":
                        time.sleep(wav.getnframes() / wav.getframerate())
                if not result["rendered"]:
                    result["error"] = "Silent voice sample"
                    return result
            elif speak(line, volume, speed, *tone):
                result.update(spoken=True, available=True, voice="es-ES")
            else:
                result["error"] = "Check Spanish voice setup"
                return result
            del result["error"]
        except (ImportError, FileNotFoundError, ValueError, TypeError, KeyError, wave.Error):
            result["error"] = "Check Piper installation"
        except (OSError, RuntimeError, subprocess.SubprocessError):
            result["error"] = "Check sound output"
    return result


def reply(raw):
    try:
        return respond(json.loads(raw))
    except Exception:
        # A native synthesis failure must not end the session or expose paths.
        return dict(spoken=False, available=False, voice="", error="Check voice setup")


if __name__ == "__main__":
    if sys.argv[1:] == ["--serve"]:
        while raw := sys.stdin.readline(16385):
            if len(raw) > 16384:
                break
            print(json.dumps(reply(raw)), flush=True)
    else:
        print(json.dumps(reply(sys.stdin.read(16385))))
