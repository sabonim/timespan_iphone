"""Звуки помодоро из библиотеки Sonniss #GameAudioGDC 2026 (часть 9): обрезать, сжать, зашифровать.

Лицензия разрешает звуки внутри приложения, в том числе платного, без указания авторов; авторство —
за их создателями. Раздавать сами файлы она не разрешает, а репозиторий открытый: в нём лежит только
шифрованный iosApp/biblioteka.tar.gpg. Сервер сборки открывает его паролем из секрета SOUNDS_PASSWORD
(docs.github.com/en/actions/how-tos/write-workflows/choose-what-workflows-do/use-secrets, «Storing
large secrets», прочитано 22.12.2026). Папка iosApp/App/Sounds/biblioteka — в .gitignore.

Запуск (нужны numpy, ffmpeg, gpg): python tools/make_library.py <папка библиотеки> <файл с паролем>
Файла с паролем нет — создаётся. Имена — PomodoroMelody (PhoneAudio.kt).
"""
import io
import pathlib
import secrets
import subprocess
import sys
import tarfile

import numpy as np

from make_sounds import OUT, PCM, RATE, ffmpeg, save

LIBRARY = OUT / "biblioteka"
ARCHIVE = OUT.parent.parent / "biblioteka.tar.gpg"

# Имя: часть имени файла в библиотеке, с какой секунды, сколько секунд брать самое большее
SOUNDS = {
    "kalimba_up": ("UIMisc_Kalimba 3 Up", 0, 6),
    "xylophone": ("Xylophone Ringtone 2", 0, 8),
    "bird_flutes": ("Bird Flutes 3", 0, 6),
    "sleigh_bells": ("Magic Christmas Bells 2", 0, 8),
    "twinkle": ("Button Arp Twinkle", 0, 6),
    "magic": ("Magic Creation 23", 0, 6),
    "coins": ("Ting Coins", 0, 6),
    "church_bells": ("04 Church Bells", 5, 9),
    "frog": ("Animal Frog Echo Short Squished Frequency Formant 03", 0, 6),
}


def cut(source, start, limit):
    trim = "" if start else "silenceremove=start_periods=1:start_threshold=-50dB,"
    raw = ffmpeg(["-ss", str(start), "-i", str(source), "-af", f"{trim}atrim=0:{limit}", *PCM, "-"])
    x = np.frombuffer(raw, "<i2") / 32768
    whole = len(x) < RATE * (limit - 0.1)
    x = x[: np.nonzero(np.abs(x) > 0.002)[0][-1] + 1].copy()
    # Обрезанный звук гаснет секунду, целый — только чтобы не щёлкнуло
    fade = min(len(x) // 4, int(RATE * (0.1 if whole else 1.0)))
    x[-fade:] *= np.linspace(1, 0, fade)
    if start:
        x[: RATE // 20] *= np.linspace(0, 1, RATE // 20)
    return x * min(0.85 / np.abs(x).max(), 0.2 / np.sqrt(np.mean(x**2)))


def main():
    source, password = pathlib.Path(sys.argv[1]), pathlib.Path(sys.argv[2])
    files = list(source.rglob("*.wav"))
    LIBRARY.mkdir(parents=True, exist_ok=True)
    pack = io.BytesIO()
    with tarfile.open(fileobj=pack, mode="w") as tar:
        for name, (part, start, limit) in SOUNDS.items():
            found = [f for f in files if part in f.name]
            assert len(found) == 1, (part, found)
            out = LIBRARY / f"{name}.caf"
            save(out, cut(found[0], start, limit))
            info = tarfile.TarInfo(out.name)
            info.size = out.stat().st_size
            tar.addfile(info, io.BytesIO(out.read_bytes()))
    if not password.exists():
        password.write_text(secrets.token_urlsafe(32), encoding="ascii")
        print("создан пароль:", password)
    gpg = ["gpg", "--batch", "--yes", "--quiet", "--pinentry-mode", "loopback", "--no-symkey-cache", "--passphrase-file", password.as_posix()]
    ARCHIVE.write_bytes(subprocess.run([*gpg, "--symmetric", "--cipher-algo", "AES256"], input=pack.getvalue(), stdout=subprocess.PIPE, check=True).stdout)
    # Проверка: архив открывается и внутри то же самое
    back = subprocess.run([*gpg, "--decrypt"], input=ARCHIVE.read_bytes(), stdout=subprocess.PIPE, check=True).stdout
    assert back == pack.getvalue()
    print(ARCHIVE.name, ARCHIVE.stat().st_size // 1024, "КБ, открывается")


if __name__ == "__main__":
    main()
