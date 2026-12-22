"""Свои мелодии сигналов помодоро — считаются здесь, чужих записей нет.

Запуск (нужны numpy и ffmpeg): python tools/make_sounds.py
Пишет iosApp/App/Sounds/<имя>.caf: 44,1 кГц, один канал, короче 30 секунд. Для уведомления iPhone годятся
Linear PCM, IMA4, µLaw и aLaw в caf (developer.apple.com/documentation/usernotifications/unnotificationsound,
прочитано 22.12.2026). IMA4 вчетверо меньше PCM; где он заметно шумит — µLaw, вдвое меньше.
Имена — PomodoroMelody (PhoneAudio.kt).
"""
import pathlib
import subprocess

import numpy as np

RATE = 44_100
OUT = pathlib.Path(__file__).resolve().parent.parent / "iosApp" / "App" / "Sounds"


def tone(freq, seconds, partials, attack=0.004):
    """Звон: призвуки (во сколько раз выше, громкость, за сколько секунд затихает втрое)."""
    t = np.arange(int(RATE * seconds)) / RATE
    out = sum(a * np.sin(2 * np.pi * freq * k * t) * np.exp(-t / d) for k, a, d in partials)
    return out * np.minimum(1, t / attack)


def mix(seconds, notes):
    """Ноты (когда, звук) — в одну дорожку."""
    out = np.zeros(int(RATE * seconds))
    for start, sound in notes:
        at = int(RATE * start)
        part = sound[: len(out) - at]
        out[at : at + len(part)] += part
    return out


BELL = [(1, 1, 0.9), (2.0, 0.6, 0.6), (3.0, 0.25, 0.35), (4.2, 0.25, 0.2), (5.4, 0.12, 0.12)]
CHIME = [(1, 1, 1.0), (2.76, 0.35, 0.5), (5.4, 0.12, 0.2)]
BOWL = [(1, 1, 2.2), (1.004, 0.7, 2.2), (2.71, 0.45, 1.3), (2.72, 0.3, 1.3), (5.1, 0.12, 0.6)]
MARIMBA = [(1, 1, 0.28), (3.93, 0.3, 0.09), (9.2, 0.08, 0.03)]
HARP = [(1, 1, 0.8), (2, 0.5, 0.5), (3, 0.28, 0.35), (4, 0.15, 0.22), (5, 0.08, 0.15)]
MUSIC_BOX = [(1, 1, 0.55), (3.0, 0.3, 0.3), (6.3, 0.15, 0.08)]
PIANO = [(1, 1, 0.9), (2.001, 0.45, 0.6), (3.004, 0.25, 0.4), (4.01, 0.12, 0.25), (5.02, 0.07, 0.15)]
KALIMBA = [(1, 1, 0.6), (2.0, 0.12, 0.3), (5.9, 0.2, 0.06), (9.1, 0.06, 0.03)]
GONG = [(1, 1, 2.0), (1.48, 0.7, 1.7), (2.05, 0.6, 1.3), (2.63, 0.45, 1.0), (3.4, 0.3, 0.7), (4.6, 0.18, 0.4)]


def drop():
    """Две капли: высота быстро взлетает."""

    def one(low, high):
        t = np.arange(int(RATE * 0.35)) / RATE
        freq = low + (high - low) * (1 - np.exp(-t / 0.03))
        return np.sin(2 * np.pi * np.cumsum(freq) / RATE) * np.exp(-t / 0.07) * np.minimum(1, t / 0.003)

    return mix(1.4, [(0.0, one(500, 1150)), (0.22, one(620, 1450) * 0.8), (0.62, one(500, 1150) * 0.5)])


def smooth(noise, seconds):
    """Шум без высоких частот: скользящее среднее."""
    n = max(1, int(RATE * seconds))
    return np.convolve(noise, np.ones(n) / n, mode="same")


def swell(n, attack, release):
    """Громкость духового звука: плавно вошёл, держится, плавно вышел."""
    t = np.arange(n) / RATE
    return np.clip(t / attack, 0, 1) * np.clip((n / RATE - t) / release, 0, 1)


def flute(freq, seconds):
    """Мягкая нота с дыханием; вибрато появляется не сразу."""
    n = int(RATE * seconds)
    t = np.arange(n) / RATE
    bend = 1 + 0.004 * np.clip(t / 0.5, 0, 1) * np.sin(2 * np.pi * 5 * t)
    phase = 2 * np.pi * np.cumsum(freq * bend) / RATE
    breath = smooth(np.random.default_rng(1).standard_normal(n), 0.0004) * 0.05
    return (np.sin(phase) + 0.22 * np.sin(2 * phase) + 0.07 * np.sin(3 * phase) + breath) * swell(n, 0.08, 0.3)


def pluck(freq, seconds):
    """Струна по Карплусу — Стронгу: щипок шумом, дальше струна гасит себя сама."""
    period = int(round(RATE / freq))
    line = smooth(np.random.default_rng(2).uniform(-1, 1, period), 0.00012)
    line -= line.mean()
    turns = int(RATE * seconds) // period + 1
    out = np.empty(turns * period)
    for i in range(turns):
        out[i * period : (i + 1) * period] = line
        line = 0.998 * 0.5 * (line + np.roll(line, 1))
    return out


def brass(freq, seconds):
    """Труба: призвуки разгораются вслед за громкостью."""
    n = int(RATE * seconds)
    t = np.arange(n) / RATE
    loud = swell(n, 0.04, 0.12)
    return sum(np.sin(2 * np.pi * freq * k * t) * loud ** (1 + 0.4 * k) / k**1.3 for k in range(1, 8))


def chirp(start, end, seconds, trill=0.0):
    """Птичий свист: высота скользит, trill — дрожание в герцах."""
    n = int(RATE * seconds)
    t = np.arange(n) / RATE
    freq = start + (end - start) * t / seconds + trill * np.sin(2 * np.pi * 28 * t)
    return np.sin(2 * np.pi * np.cumsum(freq) / RATE) * np.sin(np.pi * t / seconds) ** 1.5


def birds():
    one = [(0.0, chirp(3200, 4300, 0.12)), (0.16, chirp(4200, 3300, 0.14)), (0.36, chirp(3700, 3900, 0.42, 350))]
    two = [(1.0, chirp(2600, 3400, 0.11) * 0.6), (1.15, chirp(2600, 3400, 0.11) * 0.6), (1.3, chirp(2700, 3500, 0.13) * 0.6)]
    three = [(1.75, chirp(3300, 4400, 0.12) * 0.8), (1.92, chirp(4300, 3100, 0.24) * 0.8)]
    return mix(2.4, one + two + three)


def cuckoo():
    def call(freq, seconds):
        n = int(RATE * seconds)
        t = np.arange(n) / RATE
        return (np.sin(2 * np.pi * freq * t) + 0.18 * np.sin(4 * np.pi * freq * t)) * swell(n, 0.04, 0.12)

    return mix(2.6, [(at + shift, call(f, d)) for at in (0.0, 1.2) for shift, f, d in ((0.0, 659.26, 0.28), (0.4, 523.25, 0.45))])


def surf():
    """Волна: накатила и отхлынула; уходя, шипит выше."""
    n = int(RATE * 5)
    t = np.arange(n) / RATE
    noise = np.random.default_rng(3).standard_normal(n)
    low, high = smooth(noise, 0.0012), smooth(noise, 0.00015)
    low, high = low / low.std(), high / high.std()
    return low * np.exp(-(((t - 1.7) / 0.8) ** 2)) + 0.45 * high * np.exp(-(((t - 2.5) / 1.0) ** 2))


SOUNDS = {
    "bell": lambda: mix(2.6, [(0, tone(1046.5, 2.6, BELL)), (0.28, tone(1318.5, 2.3, BELL))]),
    "chime": lambda: mix(3.2, [(i * 0.2, tone(f, 3.0, CHIME)) for i, f in enumerate((783.99, 987.77, 1174.66, 1567.98))]),
    "bowl": lambda: mix(4.5, [(0, tone(261.63, 4.5, BOWL, attack=0.02))]),
    "marimba": lambda: mix(1.8, [(i * 0.16, tone(f, 1.2, MARIMBA, 0.002)) for i, f in enumerate((523.25, 659.26, 783.99, 1046.5))]),
    "harp": lambda: mix(2.8, [(i * 0.09, tone(f, 2.2, HARP, 0.003)) for i, f in enumerate((392.0, 493.88, 587.33, 783.99, 987.77, 1174.66))]),
    "music_box": lambda: mix(
        2.8, [(i * 0.2, tone(f, 1.6, MUSIC_BOX, 0.002)) for i, f in enumerate((1318.5, 1567.98, 2093.0, 1567.98, 1760.0, 2093.0))]
    ),
    "drop": drop,
    "gong": lambda: mix(4.5, [(0, tone(130.81, 4.5, GONG, attack=0.015))]),
    "flute": lambda: mix(3.2, [(0, flute(783.99, 0.7)), (0.6, flute(659.26, 0.7)), (1.2, flute(587.33, 1.9))]),
    "guitar": lambda: mix(3.4, [(i * 0.07, pluck(f, 3.3)) for i, f in enumerate((130.81, 164.81, 196.0, 261.63, 329.63, 392.0))]),
    "piano": lambda: mix(3.4, [(at, tone(f, 2.6, PIANO, 0.003)) for at, f in ((0, 349.23), (0.22, 440.0), (0.44, 523.25), (0.66, 659.26), (1.1, 587.33), (1.1, 349.23))]),
    "kalimba": lambda: mix(2.8, [(i * 0.18, tone(f, 1.6, KALIMBA, 0.002)) for i, f in enumerate((880.0, 659.26, 783.99, 523.25, 587.33, 440.0, 523.25))]),
    "birds": birds,
    "cuckoo": cuckoo,
    "surf": surf,
    "fanfare": lambda: mix(2.0, [(0, brass(523.25, 0.16)), (0.18, brass(523.25, 0.16)), (0.36, brass(659.26, 0.2)), (0.58, brass(783.99, 1.1)), (0.58, brass(523.25, 1.1) * 0.5)]),
}


PCM = ["-f", "s16le", "-ac", "1", "-ar", str(RATE)]
MIN_SNR_DB = 25


def ffmpeg(args, data=None):
    return subprocess.run(["ffmpeg", "-v", "error", "-y", *args], input=data, stdout=subprocess.PIPE, check=True).stdout


def save(path, samples):
    """Сжать в IMA4; потери слышны (сигнал к шуму ниже MIN_SNR_DB) — в µLaw."""
    pcm = (samples * 32767).astype("<i2")
    for codec in ("adpcm_ima_qt", "pcm_mulaw"):
        ffmpeg([*PCM, "-i", "-", "-c:a", codec, "-fflags", "+bitexact", "-flags:a", "+bitexact", str(path)], pcm.tobytes())
        back = np.frombuffer(ffmpeg(["-i", str(path), *PCM, "-"]), "<i2")[: len(pcm)]
        noise = np.mean((pcm.astype(float) - back) ** 2)
        if noise == 0 or 10 * np.log10(np.mean(pcm.astype(float) ** 2) / noise) >= MIN_SNR_DB:
            break
    print(path.stem, round(len(pcm) / RATE, 1), "с,", path.stat().st_size // 1024, "КБ,", codec)


def main():
    OUT.mkdir(parents=True, exist_ok=True)
    for name, make in SOUNDS.items():
        s = make()
        # Конец — плавно в ноль, чтобы не щёлкнуло; громкость у всех примерно одна: тянущийся звук
        # (флейта) при том же пике втрое громче звона, поэтому ограничена и средняя
        fade = int(RATE * 0.15)
        s[-fade:] *= np.linspace(1, 0, fade)
        save(OUT / f"{name}.caf", s * min(0.85 / np.abs(s).max(), 0.2 / np.sqrt(np.mean(s**2))))
    # Тишина: уведомление «без звука, но с вибрацией» — вибрация у iPhone идёт только вместе со звуком
    save(OUT / "silence.caf", np.zeros(RATE // 2))


if __name__ == "__main__":
    main()
