#!/bin/sh
# Starts the javaboard jar with a Java AOT cache (Java 25), so a restart takes about 40% less time (INSTALL.md 8.3).
#
#   javaboard-start.sh /opt/javaboard/javaboard.jar -Xms2g -Xmx2g ...      (the systemd ExecStart line)
#   javaboard-start.sh --prepare <new jar> [java options...]               (before an update, INSTALL.md 10.1)
#
# The jar is unpacked once into app/ beside it (the AOT cache needs plain jars). The first start after a new jar, a
# Java update or other options runs normally and records which classes the site loads; the cache is written when
# the server stops (systemctl stop/restart, about 10-20 seconds longer), and every later start uses it. A cache that
# does not fit is ignored by Java, so the server always starts. Delete app/ to start over.
#
# --prepare makes the new jar's app/ and cache ahead, in app.next/ beside this script, while the site keeps running: it
# starts the new jar up to the point where it would open its port, on an empty in-memory database, and stops. The site's
# own database, files and .env are not used. The first start of that jar then takes app.next/ over and is already fast.
# Without java options it uses those of the running site.
set -eu

usage() {
    echo "usage: $0 <jar> [java options...]" >&2
    echo "       $0 --prepare <new jar> [java options...]" >&2
    exit 2
}

# What the cache depends on: the jar's content, the Java version and the options.
source_of() {
    from=$1
    shift
    # Not simply the first line: with JAVA_TOOL_OPTIONS set, Java first prints those.
    echo "$(cksum < "$from") | $("$java" -version 2>&1 | grep -m 1 ' version ') | $*"
}

# unpack <jar> <folder>
unpack() {
    rm -rf "$2"
    "$java" -Djarmode=tools -jar "$1" extract --destination "$2" --application-filename javaboard.jar > /dev/null
}

prepare() {
    jar=$1
    shift
    dir=${JAVABOARD_APP_DIR:-$(cd "$(dirname "$0")" && pwd)/app}
    if [ $# -eq 0 ]; then
        if [ ! -f "$dir/.source" ]; then
            echo "$dir/.source not found: give the java options of ExecStart after the jar" >&2
            exit 2
        fi
        # The options have no spaces inside (they come from the ExecStart line), so they split where they were joined.
        set -f
        # shellcheck disable=SC2046
        set -- $(cut -d '|' -f 3- "$dir/.source")
    fi
    work=$(mktemp -d)
    trap 'rm -rf "$work" "$dir.next.new"' EXIT
    trap 'exit 1' HUP INT TERM
    unpack "$jar" "$dir.next.new"
    source=$(source_of "$jar" "$@")
    # The heap options after the site's own win: the training needs far less memory than the site.
    if ! (cd "$work" && env -u SPRING_PROFILES_ACTIVE \
            SPRING_DATASOURCE_URL='jdbc:h2:mem:prepare;MODE=PostgreSQL;DB_CLOSE_DELAY=-1' \
            SPRING_DATASOURCE_USERNAME=sa SPRING_DATASOURCE_PASSWORD= \
            "$java" "$@" -Xms256m -Xmx1g -XX:AOTCacheOutput="$dir.next.new/app.aot" \
            -Dspring.context.exit=onRefresh -Dserver.port=-1 -jar "$dir.next.new/javaboard.jar") > "$work/log" 2>&1 \
            || [ ! -f "$dir.next.new/app.aot" ]; then
        tail -n 40 "$work/log" >&2
        echo "The cache could not be made; the running site is untouched. The update still works, with a slower first start." >&2
        exit 1
    fi
    printf '%s\n' "$source" > "$dir.next.new/.source"
    rm -rf "$dir.next"
    mv "$dir.next.new" "$dir.next"
    echo "Prepared $dir.next: the first start of this jar will use it."
}

java=${JAVA:-java}
if [ "${1:-}" = "--prepare" ]; then
    shift
    [ $# -ge 1 ] || usage
    prepare "$@"
    exit 0
fi
[ $# -ge 1 ] || usage

jar=$1
shift
dir=${JAVABOARD_APP_DIR:-$(dirname "$jar")/app}
source=$(source_of "$jar" "$@")

# fits <folder>: made from this jar, Java and options.
fits() {
    [ -f "$1/.source" ] && [ "$(cat "$1/.source")" = "$source" ]
}

if ! fits "$dir"; then
    if ! fits "$dir.next"; then
        unpack "$jar" "$dir.next"
        printf '%s\n' "$source" > "$dir.next/.source"
    fi
    rm -rf "$dir"
    mv "$dir.next" "$dir"
fi

if [ -f "$dir/app.aot" ]; then
    exec "$java" "$@" -XX:AOTCache="$dir/app.aot" -jar "$dir/javaboard.jar"
fi
exec "$java" "$@" -XX:AOTCacheOutput="$dir/app.aot" -jar "$dir/javaboard.jar"
