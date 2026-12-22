#!/bin/sh
# Builds the new version while the site keeps running (INSTALL.md 10.1): after git pull, run this in the source folder
# as the account that owns it, then update-switch.sh to put the new version in place.
#
#   ./update-build.sh            check the code (deploy/check-source.sh), then build
#   ./update-build.sh --anyway   build also when the check finds something: after looking at it, or without internet
#
# It makes the jar and, for a site that the server's administrator installed (JAVABOARD_HOME, /opt/javaboard), its
# start-up cache in app.next/, so that the first start is already fast. The running site, its database and its .env are not touched.
# A site repository (2cpu-custom) has a short script of the same name that calls this one with JAVABOARD_SITE_DIR set
# to its folder and JAVABOARD_BUILD_TASKS to what it builds.
set -eu

core=$(cd "$(dirname "$0")" && pwd)
site=${JAVABOARD_SITE_DIR:-$core}
home=${JAVABOARD_HOME:-/opt/javaboard}
anyway=
case ${1:-} in
    '') ;;
    --anyway) anyway=yes ;;
    *) echo "사용법: $0 [--anyway]" >&2; exit 1 ;;
esac
cd "$site"

# update-switch.sh takes only the jar noted here, so never one of a build that failed.
rm -f build/update-ready

# Before Gradle runs any of it. The core and the site are one folder without a site repository.
if [ "$core" = "$(pwd)" ]; then set -- "$core"; else set -- "$core" "$(pwd)"; fi
echo "== 빌드할 코드를 GitHub와 견주어 봅니다."
if ! "$core/deploy/check-source.sh" "$@" && [ -z "$anyway" ]; then
    echo
    echo "빌드하지 않았습니다. 위 내용을 확인했고 그대로 빌드하려면: $site/update-build.sh --anyway" >&2
    exit 1
fi

# The license report in the jar does not support the configuration cache, which ~/.gradle/gradle.properties may turn on:
# without it Gradle does not end with a problem that is none.
# One task at a time, each said first: Gradle prints nothing for a minute or more and looked as if it had stopped.
for task in ${JAVABOARD_BUILD_TASKS:-bootJar}; do
    case $task in
        test) step="테스트를 돌립니다" ;;
        bootJar) step="새 jar를 만듭니다" ;;
        *) step="$task 작업을 합니다" ;;
    esac
    echo
    echo "== $step. 보통 1~3분 걸리고, 처음이면 더 걸립니다. 화면이 멈춘 듯해도 진행 중이니 기다려 주세요."
    JAVABOARD_DIR=$core ./gradlew --no-configuration-cache "$task"
done
# shellcheck disable=SC2012
jar=$(ls -t build/libs/*.jar | grep -v -e '-plain\.jar$' -e '-test-fixtures\.jar$' | head -n 1)
cksum "$jar" > build/update-ready
"$core/deploy/check-source.sh" --built "$@"

if [ ! -f "$home/javaboard.jar" ] || [ ! -w "$home" ]; then
    echo "새 jar를 만들었습니다: $site/$jar"
    echo "이 버전으로 켜려면(켜져 있으면 바꿔 켬): $site/update-switch.sh"
    exit 0
elif [ ! -f "$home/app/.source" ]; then
    echo "새 jar를 만들었습니다: $site/$jar"
    echo "$home 에서 켠 적이 없어 기동 캐시는 만들지 않았습니다."
elif [ "$(cksum < "$jar")" = "$(cksum < "$home/javaboard.jar")" ]; then
    echo "지금 켜진 것과 같은 버전입니다. 바꿀 것이 없습니다."
    exit 0
elif echo "== 기동 캐시를 만듭니다. 1분쯤 걸립니다." && JAVABOARD_APP_DIR="$home/app" "$core/deploy/javaboard-start.sh" --prepare "$jar"; then
    echo "새 jar와 기동 캐시를 만들었습니다."
else
    echo "새 jar는 만들었지만 기동 캐시는 만들지 못했습니다. 바꿔도 되고, 첫 기동만 더 걸립니다."
fi
echo "운영 사이트를 새 버전으로 바꾸려면: $site/update-switch.sh"
