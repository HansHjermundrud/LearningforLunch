"""Local Spanish speech only. Captions stay available without a voice."""
import json
import ctypes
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


def spanish_wav(directory, line, volume, speed):
    """Render with an explicitly configured eSpeak NG installation, without playback."""
    base = Path(directory)
    if not base.is_absolute() or not (base / "espeak-ng-data").is_dir():
        raise ValueError("Expected an absolute eSpeak NG installation directory")
    lib = ctypes.CDLL(str(base / "espeak-ng.dll"))
    # Synchronous retrieval mode, returning an error on missing voice data.
    rate = lib.espeak_Initialize(2, 0, str(base).encode("utf-8"), 0x8000)
    if rate <= 0:
        raise ValueError("Speech engine unavailable")
    try:
        if lib.espeak_SetVoiceByName(b"es"):
            raise ValueError("No Spanish voice")

        class Voice(ctypes.Structure):
            _fields_ = [("name", ctypes.c_char_p), ("languages", ctypes.c_char_p),
                        ("identifier", ctypes.c_char_p)]

        lib.espeak_GetCurrentVoice.restype = ctypes.POINTER(Voice)
        current = lib.espeak_GetCurrentVoice().contents
        if current.name != b"Spanish (Spain)" or current.languages[1:] != b"es":
            raise ValueError("The selected voice is not Spain Spanish")
        if lib.espeak_SetParameter(1, 165 + speed * 20, 0) or lib.espeak_SetParameter(2, volume, 0):
            raise ValueError("Invalid speech parameters")
        pcm = bytearray()

        @ctypes.CFUNCTYPE(ctypes.c_int, ctypes.POINTER(ctypes.c_short), ctypes.c_int, ctypes.c_void_p)
        def collect(samples, count, events):
            if samples and count > 0:
                if len(pcm) + count * 2 > rate * 2 * 30:
                    return 1
                pcm.extend(ctypes.string_at(samples, count * 2))
            return 0

        lib.espeak_SetSynthCallback(collect)
        data = line.encode("utf-8")
        # Plain UTF-8 only, no SSML. Keep the callback alive until termination.
        lib.espeak_Synth.argtypes = [ctypes.c_char_p, ctypes.c_size_t, ctypes.c_uint,
                                     ctypes.c_int, ctypes.c_uint, ctypes.c_uint,
                                     ctypes.c_void_p, ctypes.c_void_p]
        if lib.espeak_Synth(data, len(data) + 1, 0, 1, 0, 1, None, None) or not any(pcm):
            raise ValueError("Speech synthesis failed")
        out = io.BytesIO()
        with wave.open(out, "wb") as wav:
            wav.setparams((1, 2, rate, 0, "NONE", "not compressed"))
            wav.writeframes(pcm)
        return out.getvalue()
    finally:
        lib.espeak_Terminate()


def speak(line, volume, speed):
    volume = max(0, min(100, int(volume)))
    speed = max(-3, min(3, int(speed)))
    if not volume:
        return False
    env = {k: v for k, v in os.environ.items() if not k.startswith("VECINO_")}
    text = line
    if sys.platform == "win32":
        env.update(VECINO_CAPTION=line, VECINO_VOLUME=str(volume), VECINO_RATE=str(speed))
        args = ["powershell.exe", "-NoProfile", "-NonInteractive", "-Command", WINDOWS]
    elif sys.platform == "darwin":
        args = ["/usr/bin/say", "-v", "Mónica", "-r", str(165 + speed * 20)]
        text = f"[[volm {volume / 100:.2f}]]" + line.replace("[[", "")
    elif shutil.which("espeak-ng"):
        args = ["espeak-ng", "-v", "es", "-a", str(volume), "-s", str(165 + speed * 20), "--stdin"]
    else:
        return False
    try:
        result = subprocess.run(args, input=text.encode(), stdout=subprocess.PIPE, stderr=subprocess.DEVNULL,
                                timeout=10, env=env, creationflags=getattr(subprocess, "CREATE_NO_WINDOW", 0))
        if result.returncode == 0 and (sys.platform != "win32" or result.stdout.strip() == b"es-ES"):
            return True
    except (OSError, subprocess.TimeoutExpired):
        pass
    if sys.platform == "win32" and os.environ.get("VECINO_ESPEAK_DIR"):
        import winsound
        audio = spanish_wav(os.environ["VECINO_ESPEAK_DIR"], line, volume, speed)
        winsound.PlaySound(audio, winsound.SND_MEMORY | winsound.SND_NODEFAULT)
        return True
    return False


def respond(request):
    result = dict(spoken=False, available=False, voice="")
    if request.get("action") not in ("speak", "probe"):
        return result
    line = "Hola, soy Antonio. ¿Me oyes bien?" if request["action"] == "probe" else request.get("line")
    if safe_line(line, 320):
        try:
            if speak(line, request.get("volume", 70), request.get("speed", 0)):
                result.update(spoken=True, available=True, voice="es-ES")
        except (OSError, ValueError, TypeError, RuntimeError, subprocess.SubprocessError):
            pass
    return result


if __name__ == "__main__":
    try:
        print(json.dumps(respond(json.loads(sys.stdin.read(16385)))))
    except (AttributeError, ValueError):
        print(json.dumps(dict(spoken=False, available=False, voice="")))
