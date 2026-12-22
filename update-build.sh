#!/bin/sh
# Builds the new version while the site keeps running (INSTALL.md 10.1): after git pull, run this in the source folder
# as the account that owns it, then update-switch.sh to put the new version in place.
#
#   ./update-build.sh
#
# It makes the jar and, for a site that the server's administrator installed (JAVABOARD_HOME, /opt/javaboard), its
# start-up cache in app.next/, so that the first start is already fast. The running site, its database and its .env are not touched.
# A site repository (2cpu-custom) has a short script of the same name that calls this one with JAVABOARD_SITE_DIR set
# to its folder and JAVABOARD_BUILD_TASKS to what it builds.
set -eu

core=$(cd "$(dirname "$0")" && pwd)
site=${JAVABOARD_SITE_DIR:-$core}
home=${JAVABOARD_HOME:-/opt/javaboard}
cd "$site"

# update-switch.sh takes only the jar noted here, so never one of a build that failed.
rm -f build/update-ready
# The license report in the jar does not support the configuration cache, which ~/.gradle/gradle.properties may turn on:
# without it Gradle does not end with a problem that is none.
# shellcheck disable=SC2086
JAVABOARD_DIR=$core ./gradlew --no-configuration-cache ${JAVABOARD_BUILD_TASKS:-bootJar}
# shellcheck disable=SC2012
jar=$(ls -t build/libs/*.jar | grep -v -e '-plain\.jar$' -e '-test-fixtures\.jar$' | head -n 1)
cksum "$jar" > build/update-ready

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
elif JAVABOARD_APP_DIR="$home/app" "$core/deploy/javaboard-start.sh" --prepare "$jar"; then
    echo "새 jar와 기동 캐시를 만들었습니다."
else
    echo "새 jar는 만들었지만 기동 캐시는 만들지 못했습니다. 바꿔도 되고, 첫 기동만 더 걸립니다."
fi
echo "운영 사이트를 새 버전으로 바꾸려면: $site/update-switch.sh"
