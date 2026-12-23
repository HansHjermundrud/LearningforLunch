"""Local Spanish speech only. Captions stay available without a voice."""
import json
import io
import os
from pathlib import Path
import shutil
import subprocess
import sys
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


def spanish_wav(model, line, volume, speed):
    """Render plain text with the explicitly selected local Piper voice."""
    path = Path(model)
    if not path.is_absolute() or not path.is_file() or path.suffix != ".onnx":
        raise ValueError("Expected an absolute Piper model path")
    config = json.loads(Path(str(path) + ".json").read_text("utf-8"))
    if config.get("language", {}).get("code") != "es_ES":
        raise ValueError("Expected a Spain Spanish voice")
    import onnxruntime as ort
    from piper_tts import PiperConfig, PiperVoice, SynthesisConfig
    # Leave CPU capacity for the integrated server and rendering.
    options = ort.SessionOptions()
    options.intra_op_num_threads = 2
    session = ort.InferenceSession(str(path), sess_options=options, providers=["CPUExecutionProvider"])
    voice = PiperVoice(session=session, config=PiperConfig.from_dict(config))
    # Give beginners extra space between sentences as well as slower syllables.
    settings = SynthesisConfig(length_scale=1.08 - speed * 0.13, volume=volume / 100,
                               sentence_silence=0.25 + max(0, -speed) * 0.13)
    # Disable inline phoneme directives in untrusted text.
    plain = line.replace("[", " ").replace("]", " ").strip()
    if not plain:
        raise ValueError("No text to speak")
    out = io.BytesIO()
    with wave.open(out, "wb") as wav:
        voice.synthesize_wav(plain, wav, syn_config=settings)
    return out.getvalue()


def speak(line, volume, speed):
    volume = max(0, min(100, int(volume)))
    speed = max(-3, min(3, int(speed)))
    if not volume:
        return False
    model = os.environ.get("VECINO_PIPER_MODEL")
    if model:
        # A broken model must stay silent instead of switching voices.
        audio = spanish_wav(model, line, volume, speed)
        if sys.platform == "win32":
            import winsound
            winsound.PlaySound(audio, winsound.SND_MEMORY | winsound.SND_NODEFAULT)
            return True
        if shutil.which("aplay"):
            return subprocess.run(["aplay", "-q"], input=audio, timeout=65).returncode == 0
        return False
    env = {k: v for k, v in os.environ.items() if not k.startswith("VECINO_")}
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
    result = dict(spoken=False, available=False, voice="")
    if request.get("action") not in ("speak", "probe"):
        return result
    line = "Hola, soy Antonio. ¿Me oyes bien?" if request["action"] == "probe" else request.get("line")
    # Captions may contain explicit line breaks. Validate each line so joining
    # them cannot disguise a slash command, control character or oversized text.
    if isinstance(line, str) and 0 < len(line) <= 320:
        parts = [part for part in line.replace("\r\n", "\n").split("\n") if part.strip(" ")]
        if not parts or not all(safe_line(part, 320) for part in parts):
            return result
        line = " ".join(part.strip() for part in parts)
        try:
            if os.environ.get("VECINO_RENDER_ONLY") == "1":
                audio = spanish_wav(os.environ.get("VECINO_PIPER_MODEL", ""), line,
                                    request.get("volume", 70), request.get("speed", 0))
                with wave.open(io.BytesIO(audio)) as wav:
                    result["rendered"] = any(wav.readframes(wav.getnframes()))
            elif speak(line, request.get("volume", 70), request.get("speed", 0)):
                result.update(spoken=True, available=True, voice="es-ES")
        except (ImportError, OSError, ValueError, TypeError, RuntimeError, subprocess.SubprocessError, wave.Error):
            pass
    return result


if __name__ == "__main__":
    try:
        print(json.dumps(respond(json.loads(sys.stdin.read(16385)))))
    except (AttributeError, ValueError):
        print(json.dumps(dict(spoken=False, available=False, voice="")))
