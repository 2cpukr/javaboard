#!/bin/sh
# Puts the version made by update-build.sh in place of the running one and starts it (INSTALL.md 8.0, 10.1).
#
#   ./update-switch.sh                  the new version, or a restart with a changed .env
#   ./update-switch.sh --no-backup      the same without the backup of the database
#   ./update-switch.sh --backup         the database and the uploaded files, for every day (cron); the site stays up
#   ./update-switch.sh --stop
#   ./update-switch.sh --start          the version that ran last, for example after the computer was off
#
# The site runs in this folder as this account, without root: deploy/run-here.sh.
#
# Where the server's administrator installed it in /opt/javaboard for this account (INSTALL.md 8.2, 8.3), that site is
# updated instead: maintenance page on, stop, backup, keep the old jar, new jar, start, wait until it answers, page off.
# The few steps there that need root (systemctl, the backup, the maintenance page) go through the exact commands that
# /etc/sudoers.d/javaboard allows. Nothing is replaced when the backup fails. When the new version does not start,
# nothing is put back by itself: its migrations may already have changed the database (INSTALL.md 10.2, 10.3).
set -eu

core=$(cd "$(dirname "$0")" && pwd)
site=${JAVABOARD_SITE_DIR:-$core}
home=${JAVABOARD_HOME:-/opt/javaboard}
pages=${JAVABOARD_PAGES_DIR:-/var/www/javaboard-pages}
# How long the new version may take to answer; migrations of a large database take minutes.
wait_seconds=${JAVABOARD_START_WAIT:-600}
mode=${1:-}
cd "$site"

# A closed terminal must not end the script between stop and start.
trap '' HUP
say() {
    echo "$1" || :
}
refuse() {
    say "$1" >&2
    exit 1
}

case $mode in
    '' | --no-backup | --backup | --stop | --start) ;;
    *) refuse "사용법: ./update-switch.sh [--no-backup | --backup | --stop | --start]" ;;
esac
# root would run files that the site's account can change.
[ "$(id -u)" != 0 ] || refuse "root나 sudo로 실행하지 마세요. 사이트를 켜는 계정으로 실행합니다."

. "$core/deploy/build-lock.sh"
# Sets jar: what update-build.sh made, and only that.
check_build() {
    lock_build || refuse "지금 새 버전을 만드는 중입니다(auto-build.sh나 update-build.sh). 1~2분 뒤 끝나면 다시 실행하세요. 바꾼 것은 없습니다."
    [ -f build/update-ready ] || refuse "만들어 둔 새 버전이 없습니다. 먼저 ./update-build.sh를 실행하세요."
    jar=$(cut -d ' ' -f 3- build/update-ready)
    [ "$(cksum "$jar" 2> /dev/null)" = "$(cat build/update-ready)" ] || refuse "update-build.sh 뒤에 jar가 바뀌었습니다. ./update-build.sh를 다시 실행하세요."
}

port=$(sed -n 's/^[[:space:]]*SERVER_PORT=\([0-9]*\).*/\1/p' "$home/.env" 2> /dev/null | tail -n 1)
answers() {
    [ "$(curl -s -m 5 -o /dev/null -w '%{http_code}' "http://127.0.0.1:${port:-8080}/healthz")" = 200 ]
}

# has_run <jar in use>: whether that version has run normally: it answers now, or answered after it was started here (.ok).
# Only such a version is kept as javaboard.jar.prev. A process alone does not tell: a version can hang while it starts.
has_run() {
    answers || [ "$(cksum < "$1")" = "$(cat "$1.ok" 2> /dev/null)" ]
}
note_run() {
    cksum < "$1" > "$1.ok" || :
}

if [ ! -f "$home/javaboard.jar" ] || [ ! -w "$home" ]; then
    . "$core/deploy/run-here.sh"
    exit 0
fi

[ -z "$mode" ] || refuse "$home 에 설치된 사이트는 서버 관리자가 systemctl로 켜고 끕니다(매일 백업은 INSTALL.md 8.7)."
check_build
[ "$(cksum < "$jar")" != "$(cksum < "$home/javaboard.jar")" ] || refuse "이미 이 버전입니다. 바꿀 것이 없습니다."
for allowed in "/usr/bin/systemctl stop javaboard" "/usr/bin/systemctl start javaboard" /usr/local/bin/javaboard-backup.sh; do
    # shellcheck disable=SC2086
    sudo -l $allowed > /dev/null || refuse "sudo로 '$allowed'를 실행할 권한이 없거나 그 파일이 없습니다. INSTALL.md 10.1의 /etc/sudoers.d/javaboard와 8.7의 백업 스크립트를 먼저 준비하세요."
done

maintenance() {
    [ -d "$pages" ] || return 0
    case $1 in
        on) sudo /usr/bin/touch "$pages/maintenance.on" ;;
        off) sudo /usr/bin/rm -f "$pages/maintenance.on" ;;
    esac || say "점검 화면을 바꾸지 못했습니다($1). 업데이트는 이어서 합니다."
}
# Before the new jar is in place: everything goes on as it was, also a site that did not answer (the database was down: it
# comes back by itself with the database) and a maintenance page left on by an update that failed before.
give_up() {
    trap '' INT TERM
    rm -f "$home/javaboard.jar.new"
    say "$1 새 버전으로 바꾸지 않았습니다." >&2
    if [ "$was_running" = yes ]; then
        if sudo /usr/bin/systemctl start javaboard; then
            say "이전 버전을 다시 켰습니다." >&2
        else
            say "이전 버전을 다시 켜지 못했습니다. 관리자 계정에서 systemctl status javaboard로 이유를 보세요." >&2
        fi
    else
        say "사이트는 전처럼 꺼져 있습니다." >&2
    fi
    [ "$page_was" = on ] || maintenance off
    exit 1
}

if has_run "$home/javaboard.jar"; then worth_keeping=yes; else worth_keeping=no; fi
case $(systemctl is-active javaboard || :) in
    active | activating | reloading) was_running=yes ;;
    *) was_running=no ;;
esac
if [ -f "$pages/maintenance.on" ]; then page_was=on; else page_was=off; fi
# The large copy is made while the site still runs.
cp "$jar" "$home/javaboard.jar.new" || refuse "$home 에 새 jar를 복사하지 못했습니다. 사이트는 그대로입니다."

trap 'give_up "중단했습니다."' INT TERM
say "1/4 점검 화면을 켜고 사이트를 멈춥니다."
maintenance on
sudo /usr/bin/systemctl stop javaboard || give_up "사이트를 멈추지 못했습니다."
say "2/4 백업합니다."
sudo /usr/local/bin/javaboard-backup.sh || give_up "백업이 실패했습니다."

say "3/4 새 버전으로 바꾸고 켭니다."
trap '' INT TERM
# A version that did not start is not worth keeping: javaboard.jar.prev stays the last one that ran. Copied right after the
# backup, so the time of the file also tells which backup belongs to it (the folder of the backups is open to root only).
if [ "$worth_keeping" = yes ] || [ ! -f "$home/javaboard.jar.prev" ]; then
    cp "$home/javaboard.jar" "$home/javaboard.jar.prev" || give_up "이전 jar를 남겨 두지 못했습니다."
else
    say "쓰던 버전은 정상으로 켜진 적이 없으므로 javaboard.jar.prev는 전에 남긴 것을 그대로 둡니다."
fi
if ! cmp -s "$core/deploy/javaboard-start.sh" "$home/javaboard-start.sh"; then
    { cp "$core/deploy/javaboard-start.sh" "$home/javaboard-start.sh.new" && chmod 755 "$home/javaboard-start.sh.new" \
        && mv "$home/javaboard-start.sh.new" "$home/javaboard-start.sh"; } || give_up "시작 스크립트를 바꾸지 못했습니다."
fi
mv "$home/javaboard.jar.new" "$home/javaboard.jar" || give_up "새 jar로 바꾸지 못했습니다."
trap - INT TERM
sudo /usr/bin/systemctl start javaboard || :

say "4/4 켜질 때까지 기다립니다(DB가 바뀌는 업데이트는 몇 분 걸릴 수 있음)."
waited=0
until answers; do
    if [ "$waited" -ge "$wait_seconds" ]; then
        say "새 버전이 아직 응답하지 않습니다. 점검 화면은 켜 두었습니다." >&2
        say "관리자 계정에서 journalctl -u javaboard -n 100으로 이유를 보고, INSTALL.md 10.2대로 고치거나 10.3대로 되돌리세요." >&2
        say "DB가 바뀌었을 수 있어 자동으로 되돌리지 않습니다. 되돌릴 때 쓸 이전 jar: $home/javaboard.jar.prev" >&2
        say "그 jar와 맞는 백업: $(date -r "$home/javaboard.jar.prev" '+%Y-%m-%d %H:%M:%S') 전에 만든 것 중 가장 새것(그 뒤의 백업은 다른 버전이 바꾼 DB일 수 있음)" >&2
        exit 1
    fi
    sleep 2
    waited=$((waited + 2))
done
note_run "$home/javaboard.jar"
maintenance off
say "끝났습니다. 새 버전이 켜졌습니다."
for page in "$site"/deploy/nginx/*.html "$core"/deploy/nginx/*.html; do
    name=$(basename "$page")
    [ -f "$page" ] && [ -f "$pages/$name" ] || continue
    # The site's own page comes before the core's of the same name.
    [ "$page" = "$site/deploy/nginx/$name" ] || [ ! -f "$site/deploy/nginx/$name" ] || continue
    cmp -s "$page" "$pages/$name" || say "장애·정비 화면이 바뀌었습니다. 관리자 계정에서: sudo cp $page $pages/"
done
