#!/bin/sh
# Makes the first super administrator (INSTALL.md 6): asks for the username, nickname and password on this terminal.
#
#   ./create-admin.sh
#
# The same as ./gradlew bootRun --args=--create-admin with the same .env, except that Gradle only compiles and is gone
# before the questions: its progress lines were drawn over them, and the password was shown while typed.
# A site repository (2cpu-custom) has a short script of the same name that calls this one with JAVABOARD_SITE_DIR set
# to its folder.
set -eu

core=$(cd "$(dirname "$0")" && pwd)
site=${JAVABOARD_SITE_DIR:-$core}
cd "$site"
refuse() {
    echo "$1" >&2
    exit 1
}
[ $# -eq 0 ] || refuse "사용법: ./create-admin.sh"
. "$core/deploy/env-file.sh"
check_env

echo "== 준비합니다. 보통 1분 안에 끝나고, 처음이면 더 걸립니다. 끝나면 아이디부터 묻습니다."
JAVABOARD_DIR=$core ./gradlew -q --no-configuration-cache -I "$core/deploy/run-command.gradle" writeRunCommand
{ read -r java && read -r classpath; } < build/run-command
export_env
"$java" -XX:TieredStopAtLevel=1 -cp "$classpath" com.javaboard.JavaboardApplication --create-admin || exit $?

# There is a super administrator now. git pull and update-build.sh go on without the file (deploy/check-source.sh).
echo
echo "이 파일은 이제 쓸 일이 없으니 지우세요:"
echo "  rm $site/create-admin.sh"
[ "$site" = "$core" ] || echo "  rm $core/create-admin.sh"
