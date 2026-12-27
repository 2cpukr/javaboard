#!/usr/bin/env python3
"""Runs the tests for what this branch changed (design review 07): compares with the merge base of origin/main
(commits, staged, unstaged and new files), picks test groups by where each file is, and runs them in one Gradle run,
always with the quick source and template checks. A change to shared ground (build, configuration, security
setup, migrations, test support, shared templates) or to a path it does not know runs every test. Prints what it
picked and why.

With --browser the browser tests run too: all of them when what screens are made of changed, only the changed ones when
nothing but browser tests did. If every test runs, they come after it in a second run (both in one run out of memory),
and only when the first one passed. Without --browser it says that they are left out.

A changed class of a feature runs the tests in that feature's folders, the tests elsewhere that use its service
package, and the member app's tests when an app controller uses it. A changed controller also runs the features whose
services it calls (controller/board/PollController -> poll); one under controller/admin also the tests of the whole
admin area. A changed service or template of the boards also runs what their screens are made of (attachments, the
editor, polls, the market and Q&A skins, reports). TestChangedScriptTest checks these choices.

This is the quick local check while working. The pull request still runs every test (.github/workflows/tests.yml),
which is what decides a merge.

    python3 scripts/test-changed.py              # run
    python3 scripts/test-changed.py --dry-run    # only show the plan
    python3 scripts/test-changed.py --browser    # also the browser tests (headless Chromium)
    python3 scripts/test-changed.py --base origin/main -- -PtestForks=2
    python3 scripts/test-changed.py --files src/main/java/com/javaboard/service/poll/PollService.java  # plan only
"""
import argparse
import fnmatch
import os
import re
import subprocess
import sys
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
TESTS = ROOT / "src/test/java/com/javaboard"
MAIN_JAVA = "src/main/java/com/javaboard/"
TEMPLATES = "src/main/resources/templates/"

# Shared ground: a change here can break any test.
EVERYTHING = [
    "build.gradle", "settings.gradle", "gradle.properties", "gradlew", "gradlew.bat", "gradle/wrapper/*", "gradle/*.gradle",
    "src/main/resources/application*.yml", "src/main/resources/config/*", "src/main/resources/db/*",
    "src/main/resources/META-INF/*", "src/main/java/com/javaboard/JavaboardApplication.java",
    "src/main/java/com/javaboard/config/*", "src/main/java/com/javaboard/exception/*",
    "src/main/java/com/javaboard/*/common/*", "src/main/java/com/javaboard/controller/support/*",
    "src/main/resources/templates/fragments/*", "src/main/resources/templates/layouts/*",
    "src/main/resources/templates/admin/layout.html", "src/testFixtures/*", "src/test/resources/*",
    "src/test/java/com/javaboard/support/*",
]
# The list of the API, and the test that compares it with the addresses the controllers answer.
API_LIST = "docs/API.md"
API_LIST_TEST = "com.javaboard.config.ApiListTest"
# No test runs for these.
NOTHING = ["*.md", "docs/*", "manual/*", "deploy/*", "LICENSE*", ".github/*", ".gitignore", "scripts/loadtest/*",
           "scripts/*.sql"]
# Screens and scripts: the template and asset checks (quick).
ASSETS = ["src/main/resources/static/*", "src/main/editor/*", "src/main/tailwind/*",
          "scripts/build-*", "scripts/site-themes/*"]
# What screens are made of, so a change there needs the browser tests: the same as in .github/workflows/tests.yml, and
# the sources of the built assets. Kept apart from which other tests run (every test, or some groups).
SCREENS = ["build.gradle", "gradle/*.gradle", "src/main/resources/templates/*", "src/main/resources/db/migration/*",
           MAIN_JAVA + "controller/*", MAIN_JAVA + "config/*", MAIN_JAVA + "service/settings/*", "src/testFixtures/*", *ASSETS]
BROWSER_SWITCH = "JAVABOARD_BROWSER_TESTS"  # support/BrowserTest skips the browser tests without it.
BROWSER_TESTS = "src/test/java/com/javaboard/browser/"
# Template folders named differently from their test package.
TEMPLATE_GROUPS = {"my": "member", "messages": "message", "notifications": "notification", "games": "minigame",
                   "oauth": "social", "search": "search"}


SERVICE_IMPORT = re.compile(r"^import (?:static )?com\.javaboard\.service\.([a-z]+)\.", re.MULTILINE)
# The tests of the whole admin area (page rules, query counts, refusals), beside the folders of its features.
ADMIN_AREA = "com.javaboard.controller.admin.Admin*"


def services_used(path):
    """The features whose service packages a Java file imports."""
    return set(SERVICE_IMPORT.findall(path.read_text(encoding="utf-8"))) if path.is_file() else set()


def tests_using(feature):
    """The test classes in other folders that import the feature's services (browser tests are chosen by browser_tests_for)."""
    return {str(path.relative_to(ROOT / "src/test/java").with_suffix("")).replace(os.sep, ".")
            for path in TESTS.rglob("*Test.java")
            if not {feature, "browser"} & set(path.relative_to(TESTS).parts) and feature in services_used(path)}


def app_uses(feature):
    """Whether the member app's controllers call the feature, so the tests in controller/app go through it."""
    return any(feature in services_used(path) for path in (ROOT / MAIN_JAVA / "controller/app").rglob("*.java"))


def parts_of_boards():
    """The features the board screens are made of: whose services the controllers of the boards call."""
    controllers = (ROOT / MAIN_JAVA / "controller/board").glob("*.java")
    return set().union(*(services_used(path) for path in controllers)) - {"app"}


def test_packages():
    return {path.name for path in TESTS.rglob("*") if path.is_dir()}


def changed_files(base):
    merge_base = git("merge-base", base, "HEAD").strip()
    names = set(git("diff", "--name-only", "--no-renames", merge_base).split())  # commits and the working tree
    names |= set(git("ls-files", "--others", "--exclude-standard").split())
    return merge_base, sorted(names)


def git(*args):
    return subprocess.run(["git", *args], cwd=ROOT, check=True, capture_output=True, text=True).stdout


def only_version(base, path="build.gradle"):
    """Whether all that changed in build.gradle is its version line, which every pull request raises (AGENTS.md "5")."""
    lines = [line for line in git("diff", "--unified=0", base, "--", path).splitlines()
             if line[:1] in "+-" and not line.startswith(("+++", "---"))]
    return bool(lines) and all(line[1:].startswith("version = ") for line in lines)


def matches(path, patterns):
    return any(fnmatch.fnmatch(path, pattern) for pattern in patterns)


def plan_for(path, packages):
    """(groups, reason) for one changed file; groups None means every test, an empty set means none."""
    if path == API_LIST:
        return {API_LIST_TEST}, "list of the API"
    if matches(path, NOTHING):
        return set(), "document or tooling"
    if matches(path, EVERYTHING):
        return None, "shared ground"
    if path.startswith(("gradle/test-", "scripts/test-")):
        return {"quick"}, "test selection"
    if matches(path, ASSETS):
        return {"quick"}, "screen asset"
    if path.startswith("src/test/java/") and path.endswith(".java"):
        name = path[len("src/test/java/"):-len(".java")].replace("/", ".")
        source = (ROOT / path).read_text(encoding="utf-8") if (ROOT / path).is_file() else ""
        if name.endswith("Test") and "\npublic abstract class " in source:
            return None, "base of other tests"  # e.g. BoardWebTest
        return ({name} if name.endswith("Test") else {name.rsplit(".", 1)[0] + ".*"}), "changed test"
    if path.startswith(TEMPLATES):
        parts = path[len(TEMPLATES):].split("/")
        folder = TEMPLATE_GROUPS.get(parts[0], parts[0]) if len(parts) > 1 else None
        if folder in packages:
            parts_of = parts_of_boards() & packages if folder == "board" else set()
            return {folder} | parts_of, f"templates of {folder}"
        return None, "template outside a feature folder"
    if path.startswith(MAIN_JAVA) and path.endswith(".java"):
        parts = path[len(MAIN_JAVA):].split("/")[:-1]  # layer, feature, sub-feature...
        if len(parts) < 2:
            return None, "class at the top of a layer"
        layer, features = parts[0], [part for part in parts[1:] if part in packages]
        if not features:
            return None, "no test package for " + "/".join(parts)
        # The feature's own package takes in its sub-packages (board covers board.skin); under admin, the admin
        # screen's feature (controller/admin/acl -> acl) rather than every admin test.
        feature = features[1] if features[0] == "admin" and len(features) > 1 else features[0]
        groups = {feature}
        reason = f"{layer} of {feature}"
        if layer == "repository":
            groups.add("performance")
            reason += " (queries)"
        if layer == "domain":
            groups.add("rules")
            reason += " (entity: schema check)"
        if layer == "controller":
            groups |= services_used(ROOT / path) & packages
            groups.add(API_LIST_TEST)
            if features[0] == "admin":
                groups.add(ADMIN_AREA)
        else:
            groups |= tests_using(feature)
            if feature == "board":
                groups |= parts_of_boards() & packages
            if app_uses(feature):
                groups.add("app")
        return groups, reason
    return None, "unknown path"


def browser_tests_for(path, picked):
    """The browser tests one changed file needs: a changed browser test itself, "browser" (all) for a screen, or none."""
    if path.startswith(BROWSER_TESTS):
        return (picked or {"browser"}) if (ROOT / path).is_file() else set()
    return {"browser"} if matches(path, SCREENS) and not matches(path, NOTHING) else set()


def main():
    parser = argparse.ArgumentParser(description=__doc__.splitlines()[0])
    parser.add_argument("--base", default="origin/main", help="what to compare with (default origin/main)")
    parser.add_argument("--dry-run", action="store_true", help="show the plan without running it")
    parser.add_argument("--browser", action="store_true", help="also run the browser tests the change needs")
    parser.add_argument("--files", nargs="+", metavar="FILE", help="show the plan for these files instead of the changes")
    parser.add_argument("gradle_args", nargs="*", help="more Gradle arguments, after --")
    args = parser.parse_args()

    if args.files:
        merge_base, files = None, args.files
        print("Plan for:")
    else:
        merge_base, files = changed_files(args.base)
        print(f"Changes since {args.base} ({merge_base[:8]}):")
    packages = test_packages()
    groups, everything, browser = {"quick"}, [], set()
    def shown(names):
        return ", ".join(sorted(name.rsplit(".", 1)[-1] if name.endswith("Test") else name for name in names))

    for path in files:
        if path == "build.gradle" and merge_base and only_version(merge_base):
            picked, reason = set(), "only the version"
        else:
            picked, reason = plan_for(path, packages)
            browser |= browser_tests_for(path, picked)
        if picked is None:
            everything.append(path)
        else:
            groups |= picked
        print(f"  {path}: {reason} -> {'every test' if picked is None else shown(picked) or 'none'}")

    if "browser" in browser:
        browser = {"browser"}
    if everything:
        print(f"Every test: {len(everything)} change(s) on shared or unknown ground.")
        runs = [(set(), False)] + ([(browser, True)] if browser and args.browser else [])
    else:
        with_browser = bool(browser) and args.browser
        runs = [(groups | browser if with_browser else groups, with_browser)]
        print("Groups: " + shown(runs[0][0]))
    if browser and not args.browser:
        which = "all of them" if browser == {"browser"} else shown(browser)
        print(f"Left out: the browser tests ({which}). Add --browser to run them (headless Chromium).")
    if any(key.startswith("SPRING_DATASOURCE") for key in os.environ):
        sys.exit("SPRING_DATASOURCE_* is set (a sourced .env?): tests must not run against a real database.")
    commands = []
    for names, with_browser in runs:
        command = ["./gradlew", "test", *(["-Pgroups=" + ",".join(sorted(names))] if names else []), *args.gradle_args]
        env = dict(os.environ)
        if with_browser:
            env[BROWSER_SWITCH] = "true"
        elif args.browser:
            env.pop(BROWSER_SWITCH, None)
        commands.append((command, env))
        print("$ " + (f"{BROWSER_SWITCH}=true " if with_browser else "") + " ".join(command), flush=True)
    if args.dry_run or args.files:
        return 0
    for number, (command, env) in enumerate(commands, 1):
        failed = subprocess.run(command, cwd=ROOT, env=env).returncode
        if failed:
            if number < len(commands):
                print("The browser tests did not run: the tests before them failed.")
            return failed
    return 0


if __name__ == "__main__":
    sys.exit(main())
