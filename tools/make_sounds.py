"""Свои мелодии сигналов помодоро — считаются здесь, чужих записей нет.

Запуск (нужен numpy): python tools/make_sounds.py
Пишет iosApp/App/Sounds/<имя>.wav: 44,1 кГц, 16 бит, один канал. Для уведомления iPhone годится
Linear PCM в wav короче 30 секунд (developer.apple.com/documentation/usernotifications/
unnotificationsound, прочитано 22.12.2026). Имена — PomodoroMelody (PhoneAudio.kt).
"""
import pathlib
import wave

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
GONG = [(1, 1, 2.0), (1.48, 0.7, 1.7), (2.05, 0.6, 1.3), (2.63, 0.45, 1.0), (3.4, 0.3, 0.7), (4.6, 0.18, 0.4)]


def drop():
    """Две капли: высота быстро взлетает."""

    def one(low, high):
        t = np.arange(int(RATE * 0.35)) / RATE
        freq = low + (high - low) * (1 - np.exp(-t / 0.03))
        return np.sin(2 * np.pi * np.cumsum(freq) / RATE) * np.exp(-t / 0.07) * np.minimum(1, t / 0.003)

    return mix(1.4, [(0.0, one(500, 1150)), (0.22, one(620, 1450) * 0.8), (0.62, one(500, 1150) * 0.5)])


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
}


def save(name, samples):
    with wave.open(str(OUT / f"{name}.wav"), "wb") as f:
        f.setnchannels(1)
        f.setsampwidth(2)
        f.setframerate(RATE)
        f.writeframes((samples * 32767).astype("<i2").tobytes())


def main():
    OUT.mkdir(parents=True, exist_ok=True)
    for name, make in SOUNDS.items():
        s = make()
        # Конец — плавно в ноль, чтобы не щёлкнуло; громкость у всех одна
        fade = int(RATE * 0.15)
        s[-fade:] *= np.linspace(1, 0, fade)
        save(name, s / np.abs(s).max() * 0.85)
        print(name, round(len(s) / RATE, 1), "с")
    # Тишина: уведомление «без звука, но с вибрацией» — вибрация у iPhone идёт только вместе со звуком
    save("silence", np.zeros(RATE // 2))


if __name__ == "__main__":
    main()
