# Упавшие тесты — заметками сборки (::error), их видно и без входа на GitHub (API annotations).
# Синтаксис ::error title=...::сообщение — docs.github.com/en/actions/reference/workflows-and-actions/workflow-commands
# (прочитано 19.12.2026). Правил экранирования страница не даёт — поэтому одна строка, без % и двоеточий подряд.
import glob
import xml.etree.ElementTree as ET


def clean(text: str, limit: int) -> str:
    text = " ".join((text or "").split()).replace("%", " ").replace("::", ": ")
    return text[:limit]


shown = 0
for path in sorted(glob.glob("shared/build/test-results/*/*.xml")):
    for case in ET.parse(path).getroot().iter("testcase"):
        for bad in list(case.findall("failure")) + list(case.findall("error")):
            if shown >= 10:
                break
            title = clean(case.get("classname", "").split(".")[-1] + " / " + case.get("name", ""), 150).replace(",", " ")
            message = clean(bad.get("message") or bad.text or "", 600)
            print(f"::error title={title}::{message}")
            shown += 1
if shown == 0:
    print("::error title=Тесты::упали, но отчётов о тестах нет (сбой сборки тестов?)")
