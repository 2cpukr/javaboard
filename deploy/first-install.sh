# shellcheck shell=sh disable=SC2154
# The first update-switch.sh on a computer where the site is not installed (INSTALL.md 8): read by update-switch.sh,
# not run by itself. It takes over what INSTALL.md 8.2, 8.3 and 8.7 do by hand: the site's folder with its .env (a copy
# of the one bootRun uses), the systemd service that runs as this account, and the backup script; then starts the site.
# The database (INSTALL.md 3) and .env (4) must be there. Nothing that exists is overwritten, everything is checked and
# asked before the first change, and a site that does not start is taken out again, so the same command can be repeated.

account=$(id -un)
# Another root folder only in the tests.
unit=${JAVABOARD_SYSTEM_ROOT:-}/etc/systemd/system/javaboard.service
backup=${JAVABOARD_SYSTEM_ROOT:-}/usr/local/bin/javaboard-backup.sh

# --- Checks, without changing anything ---

case $home in
    *[!A-Za-z0-9/._-]*) refuse "폴더 이름($home)에는 영문·숫자와 / . _ - 만 쓸 수 있습니다." ;;
esac
[ ! -e "$home" ] || [ -w "$home" ] || refuse "$home 폴더가 이미 있는데 이 계정($account)이 쓸 수 없습니다. 그 폴더의 주인 계정으로 실행하거나, 이 계정으로 쓰려면: sudo chown -R $account $home"
command -v curl > /dev/null || refuse "curl이 없습니다: sudo apt install -y curl"
case $(systemctl is-system-running 2> /dev/null || :) in
    running | degraded | starting | initializing | maintenance) ;;
    *) refuse "이 컴퓨터는 systemd가 꺼져 있어 사이트를 서비스로 켤 수 없습니다.
WSL이면 /etc/wsl.conf 파일에 아래 두 줄을 넣고(sudo nano /etc/wsl.conf), Windows PowerShell에서 wsl --shutdown 한 뒤 다시 열어 실행하세요.
[boot]
systemd=true" ;;
esac

# The service has no shell settings (sdkman, JAVA_HOME), so it gets the full path of a Java that can run the jar.
java=
for found in "$(command -v java || :)" "${JAVA_HOME:-/none}/bin/java" /usr/lib/jvm/*/bin/java; do
    [ -x "$found" ] || continue
    major=$("$found" -version 2>&1 | sed -n 's/.* version "\([0-9]*\).*/\1/p' | head -n 1)
    if [ "${major:-0}" -ge 25 ]; then
        java=$found
        break
    fi
done
[ -n "$java" ] || refuse "Java 25가 없습니다: sudo apt install -y openjdk-25-jdk-headless (INSTALL.md 1.3)"

env_file=$home/.env
if [ ! -f "$env_file" ]; then
    env_file=$site/.env
    [ -f "$env_file" ] || refuse "DB 접속 정보가 든 .env가 없습니다($env_file).
데이터베이스를 만든 뒤(INSTALL.md 3) 아래처럼 만들고 DB 세 줄을 실제 값으로 바꾸세요(INSTALL.md 4).
cp $core/.env.bak $env_file && chmod 600 $env_file"
fi
# What bootRun reads from the file: names and values without the spaces around them (also a Windows line end).
clean_env() {
    tr -d '\r' < "$env_file" | sed 's/^[[:space:]]*//; s/[[:space:]]*$//; s/^\([A-Za-z_][A-Za-z0-9_]*\)[[:space:]]*=[[:space:]]*/\1=/'
}
for name in SPRING_DATASOURCE_URL SPRING_DATASOURCE_USERNAME SPRING_DATASOURCE_PASSWORD; do
    clean_env | grep -q "^$name=." || refuse "$env_file 에 $name 값이 없습니다. DB 세 줄을 모두 넣으세요(INSTALL.md 4)."
done
! clean_env | grep -qE '^SPRING_DATASOURCE_PASSWORD=(change-me|여기에)' || refuse "$env_file 의 DB 비밀번호가 샘플 값 그대로입니다. 실제 값으로 바꾸세요(INSTALL.md 4)."
if [ "$env_file" != "$home/.env" ]; then
    # Only the names: systemd reads these characters differently from bootRun.
    odd=$(clean_env | grep -E "^[A-Za-z_][A-Za-z0-9_]*=.*[\\\\\"']" | cut -d = -f 1 | tr '\n' ' ')
    [ -z "$odd" ] || refuse "$env_file 에서 따옴표나 역슬래시(\\)가 든 값은 서비스로 켜면 다르게 읽힙니다: $odd
따옴표를 빼거나 값을 바꾸세요(INSTALL.md 4.1)."
fi
port=$(clean_env | sed -n 's/^SERVER_PORT=\([0-9]*\).*/\1/p' | tail -n 1)
port=${port:-8080}
code=0
curl -s -m 5 -o /dev/null "http://127.0.0.1:$port/" || code=$?
# 7: nobody listens there.
[ "$code" = 7 ] || refuse "$port 포트를 이미 다른 프로그램이 쓰고 있습니다. ./gradlew bootRun이나 java -jar로 켜 둔 사이트가 있으면 먼저 끄세요."
if [ -f "$unit" ] && ! { grep -qx "User=$account" "$unit" && grep -q "^ExecStart=$home/javaboard-start.sh $home/javaboard.jar" "$unit"; }; then
    refuse "$unit 파일이 이미 있는데 이 계정($account)과 $home 폴더를 쓰지 않습니다. 그 파일을 고치거나 지운 뒤 다시 실행하세요(INSTALL.md 8.3)."
fi

# --- Asking once ---

# A quarter of the memory, as in INSTALL.md 3.2: the database and the rest use the same computer.
heap=$(awk '/^MemTotal:/ { print int($2 / 1024 / 4 / 256) * 256 }' /proc/meminfo 2> /dev/null || :)
heap=${heap:-1024}
[ "$heap" -ge 512 ] || heap=512
[ "$heap" -le 6144 ] || heap=6144

say "$home 에 설치된 사이트가 없어 처음 설치합니다."
say "- 사이트 폴더: $home (이 계정 $account 소유)"
if [ "$env_file" = "$home/.env" ]; then
    say "- 설정: $home/.env (이미 있는 파일을 그대로 씀)"
else
    say "- 설정: $env_file 을 $home/.env로 복사 (이 계정만 읽게)"
fi
[ -f "$unit" ] || say "- 서비스: $unit (컴퓨터를 켜면 자동으로 켜짐, 메모리 ${heap}MB, 계정 $account)"
[ -f "$backup" ] || say "- 백업 스크립트: $backup (다음 업데이트부터 교체 전에 백업)"
say "인터넷에 공개할 서버라면 sudo를 쓸 수 있는 이 계정 대신 전용 계정(INSTALL.md 1.1)을 권합니다."
printf '설치할까요? [y/N] '
read -r answer || answer=
case $answer in
    y | Y | yes | ㅛ) ;;
    *) refuse "설치하지 않았습니다. 바뀐 것은 없습니다." ;;
esac
sudo -l /usr/bin/systemctl daemon-reload > /dev/null || refuse "이 계정($account)은 sudo를 쓸 수 없습니다. 관리자 계정에서 INSTALL.md 8.2, 8.3대로 설치하세요. 바뀐 것은 없습니다."

# --- Installing ---

work=$(mktemp -d)
trap 'rm -rf "$work"' EXIT
# Without the jar the site counts as not installed, so the next update-switch.sh starts here again.
undo() {
    trap '' INT TERM
    sudo /usr/bin/systemctl disable --now javaboard > /dev/null 2>&1 || :
    rm -f "$home/javaboard.jar"
    say "$1" >&2
    exit 1
}
trap 'undo "중단했습니다. 다시 하려면 ./update-switch.sh를 실행하세요."' INT TERM

say "1/3 폴더와 설정을 만듭니다."
[ -d "$home" ] || sudo /usr/bin/install -d -o "$account" -g "$(id -gn)" -m 755 "$home" || undo "$home 폴더를 만들지 못했습니다."
if [ "$env_file" != "$home/.env" ]; then
    (umask 077 && clean_env > "$home/.env.new" && mv "$home/.env.new" "$home/.env") || undo "설정 파일을 복사하지 못했습니다."
    # The same database, so the files uploaded while trying it with bootRun belong to it. A site repository has its
    # screens (custom) in the jar.
    for item in data member-ledger.tsv $([ "$site" != "$core" ] || echo custom); do
        [ -e "$site/$item" ] && [ ! -e "$home/$item" ] || continue
        cp -Rp "$site/$item" "$home/$item" || undo "$item 을 복사하지 못했습니다."
        say "$site/$item 도 $home 으로 복사했습니다."
    done
fi
chmod 600 "$home/.env" || undo "설정 파일의 권한을 바꾸지 못했습니다."
cp "$core/deploy/javaboard-start.sh" "$home/javaboard-start.sh" && chmod 755 "$home/javaboard-start.sh" || undo "시작 스크립트를 복사하지 못했습니다."

say "2/3 서비스와 백업 스크립트를 만듭니다."
if [ ! -f "$unit" ]; then
    sed -e "s|/opt/javaboard|$home|g" -e "s|^User=.*|User=$account|" -e "s|-Xms2g -Xmx2g|-Xms${heap}m -Xmx${heap}m|" \
        -e "s|^EnvironmentFile=|Environment=JAVA=$java\n&|" "$core/deploy/javaboard.service" > "$work/service"
    sudo /usr/bin/install -m 644 "$work/service" "$unit" || undo "서비스 파일을 만들지 못했습니다."
fi
if [ ! -f "$backup" ]; then
    sed "s|^APP=.*|APP=$home|" "$core/deploy/javaboard-backup.sh" > "$work/backup"
    sudo /usr/bin/install -m 700 "$work/backup" "$backup" || undo "백업 스크립트를 만들지 못했습니다."
fi
cp "$jar" "$home/javaboard.jar" || undo "jar를 복사하지 못했습니다."

say "3/3 켜고 기다립니다(처음에는 DB에 표를 만드느라 1~2분 걸릴 수 있음)."
sudo /usr/bin/systemctl daemon-reload || undo "서비스를 읽지 못했습니다."
sudo /usr/bin/systemctl enable javaboard > /dev/null 2>&1 || undo "서비스를 등록하지 못했습니다."
sudo /usr/bin/systemctl reset-failed javaboard > /dev/null 2>&1 || :
since=$(date '+%Y-%m-%d %H:%M:%S')
sudo /usr/bin/systemctl start javaboard || undo "서비스를 켜지 못했습니다."
waited=0
until answers; do
    # systemd starts it again after an exit, so one restart already means that it does not start.
    if [ "$(systemctl show -p NRestarts --value javaboard)" != 0 ] || [ "$waited" -ge "$wait_seconds" ]; then
        say "사이트가 켜지지 않았습니다. 기록에 남은 까닭:" >&2
        sudo /usr/bin/journalctl -u javaboard --since "$since" -o cat --no-pager > "$work/log" || :
        { sed -n '/^Description:/,/^Action:/p' "$work/log" | grep -v -e '^Description:' -e '^Action:' -e '^$' || :
            grep '^Caused by: ' "$work/log" | grep -v 'org\.springframework' || :; } | awk '!seen[$0]++' | tail -n 5 >&2
        undo "DB가 켜져 있는지, $home/.env의 DB 주소·계정·비밀번호가 맞는지 보고 고친 뒤 다시 ./update-switch.sh를 실행하세요. 자세한 기록: sudo journalctl -u javaboard -n 100"
    fi
    sleep 2
    waited=$((waited + 2))
done
trap - INT TERM
say "끝났습니다. 사이트가 켜졌습니다: http://localhost:$port"
say "- 관리자가 아직 없으면: ./gradlew bootRun --args=--create-admin (INSTALL.md 6), 그다음 http://localhost:$port/admin/login"
say "- 앞으로 설정은 $home/.env를 고치고 sudo systemctl restart javaboard. 다음 업데이트도 ./update-build.sh, ./update-switch.sh 두 개입니다."
if grep -q '^SPRING_PROFILES_ACTIVE=.*prod' "$home/.env"; then
    say "- prod 프로필이라 HTTPS 주소로 열어야 로그인이 유지됩니다: nginx 설정은 INSTALL.md 8.4."
else
    say "- 지금은 http로 쓰는 시험 설정입니다. 인터넷에 공개하기 전에 INSTALL.md 8.2의 운영 값과 8.4의 HTTPS를 넣으세요."
fi
