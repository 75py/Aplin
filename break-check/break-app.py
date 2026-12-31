#!/usr/bin/env python3
"""Breaks the app on purpose, to see whether the acceptance tests notice.

Copy to break-check/break-app.py on a branch that is never merged. Run it from the repository root.
The breaks are in acceptance/breaks.json, or in the file named by the variable BREAKS.

  verify                       every break fits the code. Changes nothing.
  list                         ids=[...] for the matrix of the workflow
  apply <id>...                breaks the app
  check <id> <report>          fails unless every expected test failed, and prints why each test failed
                               and whether something crashed. <report> is the README.md that
                               scripts/acceptance-report.py wrote. The device logs are beside it.
  table                        reads job logs from stdin and prints the results as a Markdown table
"""
import json
import os
import pathlib
import re
import sys

command, *args = sys.argv[1:] or ["help"]
if command not in ("verify", "list", "apply", "check", "table"):
    sys.exit(__doc__)
source = pathlib.Path(os.environ.get("BREAKS", "acceptance/breaks.json"))
listed = json.loads(source.read_text(encoding="utf-8"))
breaks = {b["id"]: b for b in listed}
if len(breaks) != len(listed):
    sys.exit(f"{source} uses an id twice")


def broken(b):
    """The new content of each file that the break changes."""
    files = {}
    for path, old, new in b["edits"]:
        text = files.get(path) or pathlib.Path(path).read_text(encoding="utf-8")
        if text.count(old) != 1:
            raise ValueError(f"{b['id']}: the text to replace is {text.count(old)} times in {path}")
        files[path] = text.replace(old, new)
    return files


def why(name, text, folder):
    """The first line of the failure, and the processes that crashed during the test."""
    found = re.search(rf"^### ❌ {name}\n+```\n(.*)", text, re.M)
    log = folder / f"{name}-log.txt"
    lines = log.read_text(encoding="utf-8", errors="replace") if log.exists() else ""
    crashed = sorted(set(re.findall(r"FATAL EXCEPTION.*\n.*Process: ([\w.:]+)", lines)))
    if "FATAL EXCEPTION" in lines and not crashed:
        crashed = ["unknown"]
    return {"reason": found[1].strip()[:200] if found else "", "crashed": crashed}


if command == "verify":
    problems = []
    for b in listed:
        try:
            broken(b)
        except (OSError, ValueError) as e:
            problems.append(str(e))
    print(f"{len(listed) - len(problems)} of {len(listed)} breaks fit the code.")
    sys.exit("\n".join(problems) or 0)
elif command == "list":
    print("ids=" + json.dumps(list(breaks)))
elif command == "apply":
    for id in args:
        for path, text in broken(breaks[id]).items():
            pathlib.Path(path).write_text(text, encoding="utf-8")
elif command == "check":
    b, report = breaks[args[0]], pathlib.Path(args[1])
    text = report.read_text(encoding="utf-8") if report.exists() else ""
    results = re.findall(r"^### (✅|❌|⚪) (\w+)$", text, re.M)
    results = [r for r in results if r[0] != "⚪"]  # A skipped test noticed nothing.
    failed = [name for mark, name in results if mark == "❌"]
    missed = [name for name in b["expect"] if name not in failed]
    reasons = {name: why(name, text, report.parent) for name in failed}
    print("BREAK-RESULT " + json.dumps({"id": b["id"], "ran": len(results), "failed": failed, "why": reasons}, ensure_ascii=False))
    if not results:
        sys.exit("No test ran")
    if missed:
        sys.exit(f"Not noticed by {missed}")
elif command == "table":
    results = {}
    for line in sys.stdin:
        if "BREAK-RESULT {" in line:
            result = json.loads(line.split("BREAK-RESULT ", 1)[1])
            results[result["id"]] = result
    print("| 壊し方 | 失敗した試験と理由 | 結果 |\n| --- | --- | --- |")
    for id, b in breaks.items():
        if id not in results:
            continue
        failed, ran = results[id]["failed"], results[id]["ran"]
        missed = [name for name in b["expect"] if name not in failed]
        if not ran:
            verdict = "試験が動かなかった"
        elif not b["expect"]:
            # No test is expected to notice, so a failure has most likely another reason.
            verdict = "画像の比較で見る" + ("(予想外の試験が失敗。理由を確かめる)" if failed else "")
        elif missed:
            verdict = "見逃した: " + "、".join(f"`{name}`" for name in missed)
        else:
            verdict = "気づいた"
        if ran and len(failed) == ran:
            verdict += "(全試験が失敗。壊し方を確かめる)"
        reasons, shown = results[id].get("why", {}), []
        for name in failed:
            reason = reasons.get(name, {})
            detail = reason.get("reason", "").replace("|", "\\|")
            if crashed := reason.get("crashed"):
                detail += f" **異常終了: {', '.join(crashed)}**"
                if "異常終了" not in verdict:
                    verdict += "(異常終了あり。理由を確かめる)"
            shown.append(f"`{name}`{'' if name in b['expect'] else '(予想外)'} {detail}".strip())
        print(f"| {b['what']} | {'<br>'.join(shown) or 'なし'} | {verdict} |")
    if missing := [id for id in breaks if id not in results]:
        print(f"\n結果がない壊し方: {', '.join(missing)}")
