#!/bin/sh
# Daily backup of the database and the uploaded files (INSTALL.md 8.7), also taken before every update (10.1).
# Installed as /usr/local/bin/javaboard-backup.sh, owned by root with mode 700; backups go to /var/backups/javaboard.
# The database of the site's .env is read as the postgres account of this server, so no password is needed; a database
# on another server needs its own backup there, and this script changed to match.
set -eu
APP=/opt/javaboard
DIR=/var/backups/javaboard
DAY=$(date +%Y%m%d-%H%M%S)
# 실패하면 텔레그램으로 알림(선택): /etc/javaboard-backup.conf(root, chmod 600)에
# TELEGRAM_BOT_TOKEN=...  TELEGRAM_CHAT_ID=...  두 줄. 없으면 알리지 않음
[ -r /etc/javaboard-backup.conf ] && . /etc/javaboard-backup.conf
trap 'code=$?; rm -f "$DIR"/*-"$DAY".*.new; if [ $code -ne 0 ] && [ -n "${TELEGRAM_CHAT_ID:-}" ]; then
  curl -fsS -m 10 "https://api.telegram.org/bot${TELEGRAM_BOT_TOKEN}/sendMessage" -d chat_id="$TELEGRAM_CHAT_ID" \
    --data-urlencode text="[javaboard] 백업 실패($(hostname), $DAY, 종료 코드 $code)" > /dev/null || true; fi' EXIT

# Only the address line is read, never the password.
url=$(sed -n 's/^SPRING_DATASOURCE_URL="\{0,1\}\([^"]*\).*/\1/p' "$APP/.env" | tail -n 1)
where=$(echo "$url" | sed -n 's|^jdbc:postgresql://\([A-Za-z0-9.-]*\):\{0,1\}\([0-9]*\)/\([A-Za-z0-9_][A-Za-z0-9_-]*\)\(?.*\)\{0,1\}$|\1 \2 \3|p')
host=${where%% *}
DB=${where##* }
port=$(echo "$where" | cut -d ' ' -f 2)
case $host in
    127.0.0.1|localhost) ;;
    *) echo "이 서버의 PostgreSQL 주소가 아니라 백업할 수 없습니다. INSTALL.md 8.7을 보고 이 스크립트를 고치세요." >&2; exit 1 ;;
esac

mkdir -p "$DIR" && chmod 700 "$DIR"
# A folder that the postgres account can enter too.
cd /
dump=$DIR/$DB-$DAY.dump
sudo -u postgres pg_dump -Fc -p "${port:-5432}" -d "$DB" > "$dump.new"
pg_restore --list "$dump.new" > /dev/null
mv "$dump.new" "$dump"

# data: 올린 파일, custom: 내 사이트 화면 폴더(없으면 건너뜀)
set --
for folder in data custom; do
    [ ! -d "$APP/$folder" ] || set -- "$@" -C "$APP" "$folder"
done
# .env에서 다른 곳으로 정한 폴더(/로 시작하면 묶음 안에는 맨 앞 / 없이 들어감)
for name in JAVABOARD_ATTACHMENT_UPLOAD_DIR JAVABOARD_BANNER_UPLOAD_DIR JAVABOARD_LEVEL_ICON_DIR JAVABOARD_CUSTOM_DIR; do
    folder=$(sed -n "s/^$name=[\"']\{0,1\}\([^\"']*\).*/\1/p" "$APP/.env" | tail -n 1)
    folder=${folder#"$APP"/}
    folder=${folder#./}
    case $folder in
        '' | data | data/* | custom | custom/*) continue ;;
        /*) from=/ folder=${folder#/} ;;
        *) from=$APP ;;
    esac
    if [ -d "$from/$folder" ]; then
        set -- "$@" -C "$from" "$folder"
    else
        echo "$name 폴더가 없어 백업에 넣지 못했습니다: $folder" >&2
    fi
done
if [ $# -gt 0 ]; then
    files=$DIR/files-$DAY.tar.gz
    # 1: a file came or went on the site meanwhile; the rest is there. Uploads still arriving (.part) are left out.
    code=0
    tar -czf "$files.new" --exclude='upload-*.part' "$@" || code=$?
    [ "$code" -le 1 ] || exit "$code"
    tar -tzf "$files.new" > /dev/null
    mv "$files.new" "$files"
fi
# On the 30th day (43200 minutes, less a few hours as a backup takes longer or shorter): not later than the site's
# record of withdrawn members (30 days), which a restored backup needs.
find "$DIR" -maxdepth 1 -type f -mmin +43000 -delete
