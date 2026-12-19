#!/bin/sh
# Starts the javaboard jar with a Java AOT cache (Java 25), so a restart takes about 40% less time (INSTALL.md 8.3).
#
#   javaboard-start.sh /opt/javaboard/javaboard.jar -Xms2g -Xmx2g ...      (the systemd ExecStart line)
#
# The jar is unpacked once into app/ beside it (the AOT cache needs plain jars). The first start after a new jar, a
# Java update or other options runs normally and records which classes the site loads; the cache is written when
# the server stops (systemctl stop/restart, about 10-20 seconds longer), and every later start uses it. A cache that
# does not fit is ignored by Java, so the server always starts. Delete app/ to start over.
set -eu

if [ $# -lt 1 ]; then
    echo "usage: $0 <jar> [java options...]" >&2
    exit 2
fi
jar=$1
shift
java=${JAVA:-java}
dir=${JAVABOARD_APP_DIR:-$(dirname "$jar")/app}

# What the cache depends on: the jar's content, the Java version and the options.
source=$(cksum < "$jar")" | "$("$java" -version 2>&1 | head -n 1)" | $*"

if [ ! -f "$dir/.source" ] || [ "$(cat "$dir/.source")" != "$source" ]; then
    rm -rf "$dir.new"
    "$java" -Djarmode=tools -jar "$jar" extract --destination "$dir.new" --application-filename javaboard.jar \
        > /dev/null
    printf '%s\n' "$source" > "$dir.new/.source"
    rm -rf "$dir"
    mv "$dir.new" "$dir"
fi

if [ -f "$dir/app.aot" ]; then
    exec "$java" "$@" -XX:AOTCache="$dir/app.aot" -jar "$dir/javaboard.jar"
fi
exec "$java" "$@" -XX:AOTCacheOutput="$dir/app.aot" -jar "$dir/javaboard.jar"
