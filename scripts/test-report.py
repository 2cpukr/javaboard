#!/usr/bin/env python3
"""Sums up the last test run from Gradle's result files (build/test-results/test/*.xml) as Markdown: how many tests
ran, were skipped or failed, how many Spring contexts started and how long that took, and the slowest classes and
test methods. Run it after ./gradlew test (or testChanged); the CI writes it into the run's summary.

    python3 scripts/test-report.py [--top 20] [--dir build/test-results/test]
"""
import argparse
import glob
import os
import re
import sys
import xml.etree.ElementTree as ET

STARTED = re.compile(r"Started \w+ in ([0-9.]+) seconds")


def main():
    parser = argparse.ArgumentParser(description=__doc__.splitlines()[0])
    parser.add_argument("--top", type=int, default=20, help="how many of the slowest classes and methods to list")
    parser.add_argument("--dir", default="build/test-results/test", help="the folder of Gradle's XML results")
    args = parser.parse_args()

    files = sorted(glob.glob(os.path.join(args.dir, "TEST-*.xml")))
    if not files:
        print(f"No test results in {args.dir}.")
        return 0
    classes, methods, failed = [], [], []
    tests = skipped = 0
    starts = []
    for path in files:
        suite = ET.parse(path).getroot()
        name = suite.get("name").rsplit(".", 1)[-1]
        tests += int(suite.get("tests"))
        skipped += int(suite.get("skipped"))
        classes.append((float(suite.get("time")), name, int(suite.get("tests"))))
        for case in suite.findall("testcase"):
            methods.append((float(case.get("time")), f"{name}.{case.get('name')}"))
            if case.find("failure") is not None or case.find("error") is not None:
                failed.append(f"{name}.{case.get('name')}")
        out = suite.findtext("system-out") or ""
        starts += [(float(seconds), name) for seconds in STARTED.findall(out)]

    total = sum(time for time, _, _ in classes)
    print("### Tests")
    print()
    print(f"- {len(classes)} classes, {tests} tests: {tests - skipped - len(failed)} passed, {skipped} skipped, "
          f"{len(failed)} failed; {total:.0f} s in the test classes")
    print(f"- Spring contexts started: {len(starts)}, {sum(s for s, _ in starts):.0f} s in all")
    for name in failed:
        print(f"- FAILED {name}")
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
