# Упавшие тесты — заметками сборки (::error), их видно и без входа на GitHub (API annotations).
# Синтаксис ::error title=...::сообщение — docs.github.com/en/actions/reference/workflows-and-actions/workflow-commands
# (прочитано 19.12.2026). Правил экранирования страница не даёт — поэтому одна строка, без % и двоеточий подряд.
import glob
import xml.etree.ElementTree as ET


def clean(text: str, limit: int) -> str:
    text = " ".join((text or "").split()).replace("%", " ").replace("::", ": ")
    return text[:limit]


def reasons(trace: str) -> str:
    """Настоящая причина бывает глубже: «Suppressed:», «Caused by:» и первые наши строки следа."""
    lines = [line.strip() for line in (trace or "").splitlines()]
    return " | ".join(line for line in lines if line.startswith(("Suppressed:", "Caused by:")) or "sabonim" in line)


shown = 0
for path in sorted(glob.glob("shared/build/test-results/*/*.xml")):
    for case in ET.parse(path).getroot().iter("testcase"):
        for bad in list(case.findall("failure")) + list(case.findall("error")):
            if shown >= 10:
                break
            title = clean(case.get("classname", "").split(".")[-1] + " / " + case.get("name", ""), 150).replace(",", " ")
            message = clean((bad.get("message") or "") + " " + (reasons(bad.text) or bad.text or ""), 1500)
            print(f"::error title={title}::{message}")
            shown += 1
# Код не собрался — строки компилятора «e: файл:строка:столбец текст» из журнала шага
try:
    with open("gradle-tests.log", encoding="utf-8", errors="replace") as log:
        for line in log:
            if line.startswith("e: ") and shown < 20:
                print(f"::error title=Компилятор::{clean(line[3:].split('timespan/')[-1], 600)}")
                shown += 1
except FileNotFoundError:
    pass
if shown == 0:
    print("::error title=Тесты::упали, но отчётов о тестах нет (сбой сборки тестов?)")
