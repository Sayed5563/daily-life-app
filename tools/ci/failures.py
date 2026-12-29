"""Says which tests failed, in the run's summary and as annotations. python3 tools/ci/failures.py <folder with the JUnit xml files>..."""
import glob
import os
import sys
import xml.etree.ElementTree as ET

count, slow, failed = 0, [], []
for folder in sys.argv[1:]:
    for path in sorted(glob.glob(f"{folder}/**/*.xml", recursive=True)):
        try:
            suite = ET.parse(path).getroot()
        except ET.ParseError as e:
            failed.append((path, f"The report can't be read, the test process may have died: {e}"))
            continue
        for case in suite.iter("testcase"):
            count += 1
            name = f'{case.get("classname", "").split(".")[-1]}: {case.get("name")}'
            slow.append((float(case.get("time") or 0), name))
            for bad in case.findall("failure") + case.findall("error"):
                failed.append((f'{name} ({case.get("time")} s)', bad.text or bad.get("message") or ""))

lines = [f"{count} tests, {len(failed)} failed"]
for name, text in failed:
    lines += ["", f"### {name}", "```", *text.splitlines()[:40], "```"]
lines += ["", "Slowest:", *[f"- {t:.0f} s {n}" for t, n in sorted(slow, reverse=True)[:10]]]
print("\n".join(lines))
if "GITHUB_STEP_SUMMARY" in os.environ:
    with open(os.environ["GITHUB_STEP_SUMMARY"], "a") as f:
        f.write("\n".join(lines) + "\n")


def escape(text):
    return text.replace("%", "%25").replace("\r", "%0D").replace("\n", "%0A")


# GitHub shows ten annotations of a step at most: the first is the whole list, the others say more.
if failed:
    print("::error title=Failed tests::" + escape("\n".join([lines[0]] + [n for n, _ in failed])))
    for name, text in failed[:9]:
        title = escape(name).replace(":", "%3A").replace(",", "%2C")
        print(f"::error title={title}::" + escape("\n".join(text.splitlines()[:40])))
else:
    print(f"::notice title=Tests::{lines[0]}")
