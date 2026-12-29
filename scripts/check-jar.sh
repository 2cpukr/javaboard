#!/usr/bin/env bash
# Starts a built jar the way a server does and opens its main pages: the tests start the app from the classes, without
# the beans worked out at the build (com.javaboard.config.PreparedStart), so only this sees whether the delivered jar
# comes up. Uses an empty in-memory database and a free port; nothing is left behind.
#
#   ./gradlew bootJar && scripts/check-jar.sh build/libs/javaboard.jar
set -euo pipefail

jar=$(realpath "${1:?usage: $0 <jar>}")
java=${JAVA_HOME:+$JAVA_HOME/bin/}java
jcmd=${JAVA_HOME:+$JAVA_HOME/bin/}jcmd
work=$(mktemp -d)
pid=
trap '[ -z "$pid" ] || kill "$pid" 2>/dev/null || true; wait 2>/dev/null || true; rm -rf "$work"' EXIT
cd "$work"

port=$(python3 -c 'import socket; s = socket.socket(); s.bind(("127.0.0.1", 0)); print(s.getsockname()[1])')
site=http://127.0.0.1:$port
# A person's browser: robots are not counted among the current visitors.
browser='Mozilla/5.0 (X11; Linux x86_64) Chrome/140.0.0.0 Safari/537.36'

# start <settings...>: starts the jar with these environment variables and waits until it is up.
start() {
    env SPRING_DATASOURCE_URL='jdbc:h2:mem:check;MODE=PostgreSQL;DB_CLOSE_DELAY=-1' SPRING_DATASOURCE_USERNAME=sa \
        SPRING_DATASOURCE_PASSWORD= SERVER_PORT="$port" SERVER_ADDRESS=127.0.0.1 "$@" "$java" -jar "$jar" > log 2>&1 &
    pid=$!
    for _ in $(seq 1 240); do
        if grep -q 'Started JavaboardApplication' log; then
            grep -o 'Started JavaboardApplication.*' log
            started
            return
        fi
        kill -0 "$pid" 2>/dev/null || break
        sleep 0.5
    done
    tail -n 60 log >&2
    fail "the jar did not start"
}

# Waits until the start is over: "Started" is logged before the work done once at every start (the initializers,
# what listens for the application being ready), which the main thread goes on with for a few seconds on a slow
# machine. Stopped in the middle of it, that work now and then meets a closed database and the log ends with
# "Application run failed", an error that only the stop made. The main thread ends when all of it is done.
started() {
    for _ in $(seq 1 240); do
        "$jcmd" "$pid" Thread.print 2>/dev/null > threads || { sleep 0.5; continue; }
        grep -q '^"main" ' threads || return 0
        sleep 0.5
    done
    tail -n 60 log >&2
    fail "the jar did not finish its start"
}

stop() {
    kill "$pid"
    wait "$pid" || true
    pid=
}

fail() {
    echo "FAILED: $1" >&2
    exit 1
}

# opens <status> <path> [text]
opens() {
    local status
    status=$(curl -s -o page -D headers -w '%{http_code}' -A "$browser" -H 'Accept: text/html' "$site$2")
    [ "$status" = "$1" ] || { tail -n 40 log >&2; fail "$2 answered $status, expected $1"; }
    [ -z "${3:-}" ] || grep -q -- "$3" page || fail "$2 has no \"$3\""
}

echo "Default settings"
start
grep -q 'Starting AOT-processed JavaboardApplication' log || fail "the jar does not start from the beans worked out at the build"
opens 200 / '</html>'
opens 200 /login 'name="password"'
opens 200 /register
opens 200 /legal/privacy
opens 200 /search
opens 200 /healthz
opens 404 /boards/no-such-board '</html>'
opens 302 /admin
opens 200 /admin/login 'name="password"'
stop
if grep -q ' ERROR ' log; then
    grep ' ERROR ' log >&2
    fail "errors in the log"
fi

# What a server chooses in its .env still counts at the start, though the beans were worked out before.
echo "The prod profile, current visitors in Redis (nothing listens there), another folder and language"
start SPRING_PROFILES_ACTIVE=prod JAVABOARD_PRESENCE_STORE=redis SPRING_DATA_REDIS_PORT=1 \
    JAVABOARD_ATTACHMENT_UPLOAD_DIR="$work/files"
opens 200 / '</html>'
grep -q 'Could not record a current visitor' log || fail "JAVABOARD_PRESENCE_STORE=redis was not used"
status=$(curl -s -o page -D headers -w '%{http_code}' -H 'X-Forwarded-Proto: https' "$site/login")
[ "$status" = 200 ] || fail "/login answered $status with the prod profile"
grep -qi '^strict-transport-security' headers || fail "the prod profile does not see https behind the proxy"
stop

echo "OK: $jar"
