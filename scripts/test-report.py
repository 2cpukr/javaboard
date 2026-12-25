#!/usr/bin/env python3
"""Sums up the last test run from Gradle's result files (build/test-results/test/*.xml) as Markdown: how many tests
ran, were skipped or failed (with the reason and the server errors logged in that class), in all and by kind (기능, 성능, 화면, 보안, 데이터: gradle/test-groups.properties), how many Spring contexts started and how long that took, and the slowest classes and
test methods. Run it after ./gradlew test (or testChanged); the CI writes it into the run's summary.

    python3 scripts/test-report.py [--top 20] [--dir build/test-results/test] [--groups gradle/test-groups.properties]
"""
import argparse
import glob
import os
import re
import sys
import xml.etree.ElementTree as ET

STARTED = re.compile(r"Started \w+ in ([0-9.]+) seconds")


GROUPS = os.path.join(os.path.dirname(os.path.abspath(__file__)), "..", "gradle", "test-groups.properties")
REASON = 400  # characters
SERVER_ERROR = re.compile(r"서버 오류 \d+: \S+ \S+")  # ServerErrorLog; the stack trace follows it
SERVER_ERRORS = 5  # of one class
KINDS = {"performance": "성능", "screen": "화면", "security": "보안", "data": "데이터"}  # any other test is 기능


def kind_patterns(groups):
    """[(kind's name, pattern of a test's class or class.method)] of the four listed kinds."""
    with open(groups, encoding="utf-8") as file:
        text = re.sub(r"\\\n\s*", "", "".join(line for line in file if not line.startswith("#")))
    lines = dict(line.split("=", 1) for line in text.splitlines() if "=" in line)
    return [(KINDS[kind], re.compile(".*".join(map(re.escape, pattern.strip().split("*")))))
            for kind in KINDS for pattern in lines.get(kind, "").split(",") if pattern.strip()]


def kind_of(patterns, cls, method):
    # A method named for its kind (*InParallel*) comes before the kind of its class.
    for name in (method, cls.split("$")[0]):  # a nested class is of its outer class
        for kind, pattern in patterns:
            if pattern.fullmatch(name):
                return kind
    return "기능"


def reason(problem):
    """What a failed test said, on one line; of a long one (a whole page) the start and the end, which has the values."""
    said = " ".join((problem.get("message") or problem.text or "").split()).replace("`", "'")
    return said if len(said) <= REASON else f"{said[:REASON // 2]} ... {said[-(REASON // 2):]}"


def server_errors(out):
    """The server errors a class logged, one line each: the request, the exception and what caused it."""
    found, lines = [], out.splitlines()
    for number, line in enumerate(lines):
        request = SERVER_ERROR.search(line)
        if request is None:
            continue
        causes = []
        for said in lines[number + 1:]:
            if not causes and said.strip() or said.startswith("Caused by: "):
                causes.append(said.removeprefix("Caused by: ").strip()[:REASON // 2].replace("`", "'"))
            elif not re.match(r"\s*(at |\.\.\. |Suppressed: |$)", said) and re.match(r"\d{4}-\d\d-\d\d", said):
                break  # the next line of the log
        found.append(" <- ".join([request.group()] + causes))
    return found[:SERVER_ERRORS]


def main():
    parser = argparse.ArgumentParser(description=__doc__.splitlines()[0])
    parser.add_argument("--top", type=int, default=20, help="how many of the slowest classes and methods to list")
    parser.add_argument("--dir", default="build/test-results/test", help="the folder of Gradle's XML results")
    parser.add_argument("--groups", default=GROUPS, help="the file that names the kinds (a site repository has its own)")
    args = parser.parse_args()

    files = sorted(glob.glob(os.path.join(args.dir, "TEST-*.xml")))
    if not files:
        print(f"No test results in {args.dir}.")
        return 0
    classes, methods, failed, errors = [], [], [], []
    tests = skipped = 0
    starts = []
    patterns = kind_patterns(args.groups)
    kinds = {kind: [0, 0, 0, 0.0] for kind in ["기능", *KINDS.values()]}  # tests, failed, skipped, seconds
    for path in files:
        suite = ET.parse(path).getroot()
        name = suite.get("name").rsplit(".", 1)[-1]
        tests += int(suite.get("tests"))
        skipped += int(suite.get("skipped"))
        classes.append((float(suite.get("time")), name, int(suite.get("tests"))))
        for case in suite.findall("testcase"):
            methods.append((float(case.get("time")), f"{name}.{case.get('name')}"))
            kind = kinds[kind_of(patterns, suite.get("name"), case.get("name"))]
            kind[0] += 1
            kind[2] += case.find("skipped") is not None
            kind[3] += float(case.get("time"))
            problem = case.find("failure") if case.find("failure") is not None else case.find("error")
            if problem is not None:
                kind[1] += 1
                failed.append((f"{name}.{case.get('name')}", float(case.get("time")), reason(problem)))
        out = suite.findtext("system-out") or ""
        if suite.find("testcase/failure") is not None or suite.find("testcase/error") is not None:
            errors += [(name, error) for error in server_errors(out)]
        starts += [(float(seconds), name) for seconds in STARTED.findall(out)]

    total = sum(time for time, _, _ in classes)
    print("### Tests")
    print()
    print(f"- {len(classes)} classes, {tests} tests: {tests - skipped - len(failed)} passed, {skipped} skipped, "
          f"{len(failed)} failed; {total:.0f} s in the test classes")
    print(f"- Spring contexts started: {len(starts)}, {sum(s for s, _ in starts):.0f} s in all")
    for name, time, why in failed:
        print(f"- FAILED {name} ({time:.1f} s): `{why}`")
    for name, error in errors:
        print(f"- Server error in {name}: `{error}`")
    print()
    print("| 분류 | 테스트 | 실패 | 생략 | 초 |")
    print("|---|---:|---:|---:|---:|")
    for kind, (count, broken, left_out, time) in kinds.items():
        if count:
            print(f"| {kind} | {count} | {broken} | {left_out} | {time:.1f} |")
    print()
    print(f"| Slowest classes | s | tests |")
    print("|---|---:|---:|")
    for time, name, count in sorted(classes, reverse=True)[:args.top]:
        print(f"| {name} | {time:.1f} | {count} |")
    print()
    print(f"| Slowest tests | s |")
    print("|---|---:|")
    for time, name in sorted(methods, reverse=True)[:args.top]:
        print(f"| {name} | {time:.1f} |")
    return 0


if __name__ == "__main__":
    sys.exit(main())
