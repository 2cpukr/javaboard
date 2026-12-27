#!/usr/bin/env python3
"""Runs the tests for what this branch changed (design review 07): compares with the merge base of origin/main
(commits, staged, unstaged and new files), picks test groups by where each file is, and runs them in one Gradle run,
always with the quick source and template checks. A change to shared ground (build, configuration, security
setup, migrations, test support, shared templates) or to a path it does not know runs every test. Prints what it
picked and why.

A changed class of a feature runs the tests in that feature's folders, the tests elsewhere that use its service
package, and the member app's tests when an app controller uses it. A changed controller also runs the features whose
services it calls (controller/board/PollController -> poll); one under controller/admin also the tests of the whole
admin area. A changed service or template of the boards also runs what their screens are made of (attachments, the
editor, polls, the market and Q&A skins, reports). TestChangedScriptTest checks these choices.

This is the quick local check while working. The pull request still runs every test (.github/workflows/tests.yml),
which is what decides a merge.

    python3 scripts/test-changed.py              # run
    python3 scripts/test-changed.py --dry-run    # only show the plan
    python3 scripts/test-changed.py --browser    # also the browser tests of a changed screen (JAVABOARD_BROWSER_TESTS)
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
# No test runs for these.
NOTHING = ["*.md", "docs/*", "manual/*", "deploy/*", "LICENSE*", ".github/*", ".gitignore", "scripts/loadtest/*",
           "scripts/*.sql"]
# Screens and scripts: the template and asset checks (quick), and the browser tests with --browser.
SCREENS = ["src/main/resources/static/*", "src/main/editor/*", "src/main/tailwind/*",
           "scripts/build-*", "scripts/site-themes/*"]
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
    """The test classes in other folders that import the feature's services (browser tests only run with --browser)."""
    return {str(path.relative_to(ROOT / "src/test/java").with_suffix("")).replace(os.sep, ".")
            for path in TESTS.rglob("*Test.java")
            if not {feature, "browser"} & set(path.relative_to(TESTS).parts) and feature in services_used(path)}


def app_uses(feature):
    """Whether the member app's controllers call the feature, so the tests in controller/app go through it."""
    return any(feature in services_used(path) for path in (ROOT / MAIN_JAVA / "controller/app").glob("*.java"))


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
    if matches(path, NOTHING):
        return set(), "document or tooling"
    if matches(path, EVERYTHING):
        return None, "shared ground"
    if path == "gradle/test-groups.properties" or path.startswith("scripts/test-"):
        return {"quick"}, "test selection"
    if matches(path, SCREENS):
        return {"quick", "browser?"}, "screen asset"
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
            return {folder, "browser?"} | parts_of, f"templates of {folder}"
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
            groups |= {"browser?"} | (services_used(ROOT / path) & packages)
            if features[0] == "admin":
                groups.add(ADMIN_AREA)
        else:
            groups |= tests_using(feature)
            if feature == "settings":
                groups.add("browser?")  # The settings screen shows its groups as tabs.
            if feature == "board":
                groups |= parts_of_boards() & packages
            if app_uses(feature):
                groups.add("app")
        return groups, reason
    return None, "unknown path"


def main():
    parser = argparse.ArgumentParser(description=__doc__.splitlines()[0])
    parser.add_argument("--base", default="origin/main", help="what to compare with (default origin/main)")
    parser.add_argument("--dry-run", action="store_true", help="show the plan without running it")
    parser.add_argument("--browser", action="store_true", help="also run the browser tests when a screen changed")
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
    groups, everything = {"quick"}, []
    def shown(names):
        return ", ".join(sorted(name.rsplit(".", 1)[-1] if name.endswith("Test") else name for name in names))

    for path in files:
        if path == "build.gradle" and merge_base and only_version(merge_base):
            picked, reason = set(), "only the version"
        else:
            picked, reason = plan_for(path, packages)
        if picked is None:
            everything.append(path)
        else:
            groups |= picked
        print(f"  {path}: {reason} -> {'every test' if picked is None else shown(picked) or 'none'}")

    screen = "browser?" in groups
    groups.discard("browser?")
    env = dict(os.environ)
    command = ["./gradlew", "test", *args.gradle_args]
    if everything:
        print(f"Every test: {len(everything)} change(s) on shared or unknown ground.")
    else:
        if screen and args.browser:
            groups.add("browser")
            env["JAVABOARD_BROWSER_TESTS"] = "true"
        command.insert(2, "-Pgroups=" + ",".join(sorted(groups)))
        print("Groups: " + shown(groups))
    if screen and not args.browser:
        print("A screen changed: add --browser to run the browser tests too (headless Chromium).")
    if any(key.startswith("SPRING_DATASOURCE") for key in env):
        sys.exit("SPRING_DATASOURCE_* is set (a sourced .env?): tests must not run against a real database.")
    print("$ " + " ".join(command))
    if args.dry_run or args.files:
        return 0
    return subprocess.run(command, cwd=ROOT, env=env).returncode


if __name__ == "__main__":
    sys.exit(main())
