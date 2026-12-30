#!/bin/sh
# Builds the new version while the site keeps running (INSTALL.md 10.1): after git pull, run this in the source folder
# as the account that owns it, then update-switch.sh to put the new version in place.
#
#   ./update-build.sh            check the code (deploy/check-source.sh), then build
#   ./update-build.sh --anyway   build also when the check finds something: after looking at it, or without internet
#   ./update-build.sh --auto     for auto-build.sh, which holds the lock: code whose tests on GitHub still run is not built yet
#
# It makes the jar and, for a site that the server's administrator installed (JAVABOARD_HOME, /opt/javaboard), its
# start-up cache in app.next/, so that the first start is already fast. The running site, its database and its .env are not touched.
# A site repository (2cpu-custom) has a short script of the same name that calls this one with JAVABOARD_SITE_DIR set
# to its folder. No tests here: GitHub ran them on this very code, and the check below says so when it did not.
set -eu

core=$(cd "$(dirname "$0")" && pwd)
site=${JAVABOARD_SITE_DIR:-$core}
home=${JAVABOARD_HOME:-/opt/javaboard}
anyway=
auto=
case ${1:-} in
    '') ;;
    --anyway) anyway=yes ;;
    --auto) auto=yes ;;
    *) echo "사용법: $0 [--anyway]" >&2; exit 1 ;;
esac
cd "$site"

. "$core/deploy/build-lock.sh"
if [ -z "$auto" ]; then
    lock_build || { echo "다른 빌드(auto-build.sh)나 교체가 진행 중입니다. 끝난 뒤 다시 실행하세요." >&2; exit 1; }
    # update-switch.sh takes only the jar noted here, so never one of a build that failed. By hand it is the next command,
    # which must not find an older version when this one stops below.
    rm -f build/update-ready
fi

# Before Gradle runs any of it. The core and the site are one folder without a site repository.
if [ "$core" = "$(pwd)" ]; then set -- "$core"; else set -- "$core" "$(pwd)"; fi
echo "== 빌드할 코드를 GitHub와 견주어 봅니다."
found=0
"$core/deploy/check-source.sh" ${auto:+--tested} "$@" 9>&- || found=$?
if [ "$found" != 0 ]; then
    echo
    if [ -z "$anyway" ]; then
        if [ "$found" = 3 ]; then
            echo "아직 빌드하지 않았습니다. GitHub 테스트가 끝나면 다음번에 만듭니다."
            exit 1
        fi
        if [ "$found" = 2 ]; then
            echo "빌드하지 않았습니다. 새 코드를 받지 않아서입니다. 위의 git pull을 한 뒤 다시 실행하세요: $site/update-build.sh" >&2
            exit 1
        fi
        echo "빌드하지 않았습니다. 위 내용을 확인했고 그대로 빌드하려면: $site/update-build.sh --anyway" >&2
        exit 1
    fi
    echo "--anyway로 그대로 빌드합니다. GitHub 테스트를 통과하지 않은 코드일 수 있습니다."
fi

# The license report in the jar does not support the configuration cache, which ~/.gradle/gradle.properties may turn on:
# without it Gradle does not end with a problem that is none.
# Said first: Gradle prints nothing for a minute or more and looked as if it had stopped.
echo
echo "== 새 jar를 만듭니다. 보통 1분 안에 끝나고, 처음이면 더 걸립니다. 화면이 멈춘 듯해도 진행 중이니 기다려 주세요."
rm -f build/update-ready
JAVABOARD_DIR=$core ./gradlew --no-configuration-cache bootJar 9>&-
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
