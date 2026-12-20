#!/usr/bin/env bash
# Prints the Java libraries in the release jar (runtimeClasspath) with their licenses, read from the POM files Gradle
# downloaded, as Markdown table rows for docs/LICENSES.md. Run after changing build.gradle and paste the rows into
# the "Java" table. Needs Python 3.
set -euo pipefail
cd "$(dirname "$0")/.."
./gradlew -q dependencies --configuration runtimeClasspath \
    | grep -oE '[-+\\] [^ ]+:[^ ]+:[^ ]+( -> [^ ]+)?' | sed -E 's/^[-+\\] //; s/:([^:]+) -> (.+)$/:\2/' \
    | sed -E 's/ \([*cn]\)$//' | sort -u \
    | python3 -I scripts/license-rows.py
