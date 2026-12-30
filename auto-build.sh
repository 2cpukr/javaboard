#!/bin/sh
# Takes new code from GitHub and builds it, for cron (INSTALL.md 8.0 "자동으로 받고 빌드하기"). The running site stays
# as it is: putting the new version in place is for the administrator to decide (update-switch.sh).
#
#   ./auto-build.sh       git pull in both folders, then update-build.sh when there is code that was not built yet
#
# Code whose tests on GitHub still run waits for the next time, and what update-build.sh refuses is not built. Without a
# terminal it prints only news: nothing when there is no new code, and what stops it once, not every ten minutes.
# A site repository (2cpu-custom) has a short script of the same name that calls this one with JAVABOARD_SITE_DIR set.
set -eu

core=$(cd "$(dirname "$0")" && pwd)
site=${JAVABOARD_SITE_DIR:-$core}
[ $# = 0 ] || { echo "사용법: $0" >&2; exit 1; }
# root would run files that the site's account can change.
[ "$(id -u)" != 0 ] || { echo "root나 sudo로 실행하지 마세요. 소스 폴더를 가진 계정으로 실행합니다." >&2; exit 1; }
cd "$site"
. "$core/deploy/build-lock.sh"
if [ -t 1 ]; then by_hand=yes; else by_hand=; fi

if ! lock_build; then
    [ -z "$by_hand" ] || echo "다른 빌드나 교체가 진행 중입니다. 끝난 뒤 다시 실행하세요."
    exit 0
fi

commits() {
    git -C "$core" rev-parse HEAD
    git -C "$site" rev-parse HEAD
}

# A connection that hangs must not keep the lock, and nobody is there to type a password.
export GIT_TERMINAL_PROMPT=0
pull() {
    git -C "$1" -c http.lowSpeedLimit=1 -c http.lowSpeedTime=60 pull -q --ff-only 9>&- && return 0
    echo "새 코드를 받지 못했습니다. 까닭을 보려면: git -C $1 pull"
    return 1
}

take_and_build() {
    pull "$core" || return 1
    [ "$core" = "$(pwd)" ] || pull "$(pwd)" || return 1
    # The mark counts only as long as what was built is still there for update-switch.sh.
    if [ -f build/update-ready ] && [ "$(commits)" = "$(cat build/auto-build.done 2> /dev/null)" ]; then
        [ -z "$by_hand" ] || echo "새 코드가 없습니다. 만들어 둔 버전으로 바꾸려면: $site/update-switch.sh"
        return 0
    fi
    building=$(commits)
    "$core/update-build.sh" --auto || return 1
    echo "$building" > build/auto-build.done
}

if [ -n "$by_hand" ]; then
    take_and_build
    exit
fi

result=0
take_and_build > build/auto-build.out 2>&1 || result=$?
if [ -s build/auto-build.out ] && ! cmp -s build/auto-build.out build/auto-build.said; then
    echo
    echo "[$(date '+%Y-%m-%d %H:%M')]"
    cat build/auto-build.out
fi
mv build/auto-build.out build/auto-build.said
exit "$result"
