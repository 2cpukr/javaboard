# shellcheck shell=sh disable=SC2154
# A site that runs in its own source folder, as the account that owns it: no root, no systemd, nothing outside the
# folder (INSTALL.md 8.0). Read by update-switch.sh, not run by itself.
# The site runs in the folder bootRun uses, with the same .env, uploaded files (data/) and ledger. What belongs to this
# way of running is in run/, open to this account only and unknown to git: the jar in use (a build never touches it),
# the one before (.prev), the logs, and the backups: the database before each new version, and with the uploaded files
# every day where cron runs --backup.

run=$site/run
env_file=$site/.env

# --- Checks ---

command -v curl > /dev/null || refuse "curl이 없습니다. 설치해야 켜졌는지 확인할 수 있습니다(Ubuntu: sudo apt install -y curl)."

running() {
    pid=$(cat "$run/site.pid" 2> /dev/null) && [ -n "$pid" ] \
        && ps -p "$pid" -o args= 2> /dev/null | grep -qF -- "-jar $run/javaboard.jar"
}

find_java() {
    for java in "$(command -v java || :)" "${JAVA_HOME:-/none}/bin/java" /usr/lib/jvm/*/bin/java; do
        [ -x "$java" ] || continue
        major=$("$java" -version 2>&1 | sed -n 's/.* version "\([0-9]*\).*/\1/p' | head -n 1)
        [ "${major:-0}" -lt 25 ] || return 0
    done
    refuse "Java 25가 없습니다(Ubuntu: sudo apt install -y openjdk-25-jdk-headless, INSTALL.md 1.3)."
}

# The file as bootRun reads it: names and values without the spaces around them (also a Windows line end).
clean_env() {
    tr -d '\r' < "$env_file" | sed 's/^[[:space:]]*//; s/[[:space:]]*$//; s/^\([A-Za-z_][A-Za-z0-9_]*\)[[:space:]]*=[[:space:]]*/\1=/'
}
# setting <name>: its value; never for printing.
setting() {
    clean_env | sed -n "s/^$1=//p" | tail -n 1
}
check_env() {
    [ -f "$env_file" ] || refuse "DB 접속 정보가 든 .env가 없습니다($env_file).
데이터베이스를 만든 뒤(INSTALL.md 3) 아래처럼 만들고 DB 세 줄을 실제 값으로 바꾸세요(INSTALL.md 4).
cp $core/.env.bak $env_file && chmod 600 $env_file"
    for name in SPRING_DATASOURCE_URL SPRING_DATASOURCE_USERNAME SPRING_DATASOURCE_PASSWORD; do
        [ -n "$(setting $name)" ] || refuse "$env_file 에 $name 값이 없습니다. DB 세 줄을 모두 넣으세요(INSTALL.md 4)."
    done
    case $(setting SPRING_DATASOURCE_PASSWORD) in
        change-me* | 여기에*) refuse "$env_file 의 DB 비밀번호가 샘플 값 그대로입니다. 실제 값으로 바꾸세요(INSTALL.md 4)." ;;
    esac
    # Others on the same server must not read the password.
    chmod go-rwx "$env_file"
    port=$(setting SERVER_PORT)
    port=${port:-8080}
}
check_port() {
    code=0
    curl -s -m 5 -o /dev/null "http://127.0.0.1:$port/" || code=$?
    # 7: nobody listens there.
    [ "$code" = 7 ] || refuse "$port 포트를 이미 다른 프로그램이 쓰고 있습니다. ./gradlew bootRun이나 java -jar로 켜 둔 사이트면 먼저 끄고, 다른 사람이 쓰는 포트면 .env에 SERVER_PORT=다른번호를 넣으세요."
}

# --- Steps ---

# The page that nginx shows during an update, where the server's administrator let this account switch it (INSTALL.md 8.4).
page() {
    [ -w "$pages" ] || return 0
    case $1 in
        on) : > "$pages/maintenance.on" ;;
        off) rm -f "$pages/maintenance.on" ;;
    esac || :
}

stop_site() {
    running || return 0
    kill "$pid"
    waited=0
    while running; do
        [ "$waited" -lt 120 ] || refuse "사이트가 2분 안에 꺼지지 않았습니다(프로세스 $pid). 바꾼 것은 없습니다."
        sleep 1
        waited=$((waited + 1))
    done
    rm -f "$run/site.pid"
}

start_site() {
    mkdir -p "$run/logs"
    started=$(date '+%Y-%m-%dT%H:%M')
    (
        while IFS= read -r line; do
            case $line in
                [A-Za-z_]*=*) ;;
                *) continue ;;
            esac
            name=${line%%=*}
            case $name in
                *[!A-Za-z0-9_]*) continue ;;
            esac
            export "$name=${line#*=}"
        done << END
$(clean_env)
END
        # The jar of a site repository has its screens; the folder's own may already be those of the next version.
        [ "$site" = "$core" ] || export JAVABOARD_CUSTOM_DIR="${JAVABOARD_CUSTOM_DIR:-$run/custom}"
        # The site keeps its log short by itself (10MB a file, 7 days); the screen output is only what comes before it.
        export LOGGING_FILE_NAME="${LOGGING_FILE_NAME:-$run/logs/site.log}" LOGGING_THRESHOLD_CONSOLE=off
        exec "$java" -jar "$run/javaboard.jar" < /dev/null > "$run/logs/start.log" 2>&1
    ) &
    pid=$!
    echo "$pid" > "$run/site.pid"
}

# Whether the process just started has not ended. Not running(): until it becomes java it is still this script's copy,
# reading the settings.
started_alive() {
    ps -p "$pid" -o stat= 2> /dev/null | grep -q '^ *[^ Z]'
}

wait_for_site() {
    waited=0
    until answers; do
        if ! started_alive; then
            say "사이트가 켜지지 않았습니다. 까닭:" >&2
            cat "$run/logs/start.log" "$run/logs/site.log" 2> /dev/null | awk -v from="$started" '
                /^[0-9-]+T[0-9:]+/ { now = substr($0, 1, 16) }
                now != "" && now < from { next }
                /^Description:/ { show = 1; next }
                /^Action:/ { show = 0 }
                (show && NF) || (/^Caused by: / && !/org\.springframework/) { if (!seen[$0]++) print }' | tail -n 6 >&2
            say "$env_file 의 DB 주소·계정·비밀번호가 맞는지, DB가 켜져 있는지 보고 고친 뒤 다시 실행하세요. 자세한 기록: $run/logs/" >&2
            return 1
        fi
        if [ "$waited" -ge "$wait_seconds" ]; then
            say "아직 응답하지 않습니다. 켜지는 중일 수 있으니 $run/logs/site.log를 보세요." >&2
            return 1
        fi
        sleep 1
        waited=$((waited + 1))
    done
    page off
    say "사이트가 켜졌습니다: http://localhost:$port (이 창을 닫아도 계속 켜져 있습니다)"
}

# Sets where: "host port database" of the site's database; empty when its address is of another form.
find_database() {
    where=$(setting SPRING_DATASOURCE_URL | sed -n 's|^jdbc:postgresql://\([A-Za-z0-9.-]*\):\{0,1\}\([0-9]*\)/\([A-Za-z0-9_][A-Za-z0-9_-]*\)\(?.*\)\{0,1\}$|\1 \2 \3|p')
    database=${where##* }
    db_port=$(echo "$where" | cut -d ' ' -f 2)
}

# Whether the database has tables already (yes or no); fails when that cannot be told.
has_tables() {
    find_database
    [ -n "$where" ] && command -v psql > /dev/null || return 1
    PGPASSWORD=$(setting SPRING_DATASOURCE_PASSWORD) PGCONNECT_TIMEOUT=10 psql -w -X -At -h "${where%% *}" -p "${db_port:-5432}" \
        -U "$(setting SPRING_DATASOURCE_USERNAME)" -d "$database" -c "select case when exists (select 1 from pg_tables
            where schemaname not in ('pg_catalog', 'information_schema')) then 'yes' else 'no' end"
}

# The database as the site's own account sees it; the uploaded files are not touched by an update.
backup() {
    find_database
    [ -n "$where" ] && command -v pg_dump > /dev/null || return 1
    (umask 077 && mkdir -p "$run/backup")
    dump=$run/backup/$database-$(date +%Y%m%d-%H%M%S).dump
    if PGPASSWORD=$(setting SPRING_DATASOURCE_PASSWORD) pg_dump -w -Fc -h "${where%% *}" -p "${db_port:-5432}" \
            -U "$(setting SPRING_DATASOURCE_USERNAME)" -d "$database" -f "$dump.new" && pg_restore --list "$dump.new" > /dev/null && mv "$dump.new" "$dump"; then
        # Backups hold members that have left since, so not longer than the privacy policy says.
        find "$run/backup" -type f -name '*.dump' -mtime +30 -exec rm -f {} +
        say "백업: $dump"
    else
        rm -f "$dump.new"
        return 1
    fi
}

# The uploaded files, where .env says they are (data/ by default), and the screens of a site made in the core's folder,
# which git does not have. Kept for a week: a copy a day of all files takes much more room than the database.
backup_files() {
    set --
    [ ! -d data ] || set -- data
    if [ "$site" = "$core" ] && [ -d custom ]; then set -- "$@" custom; fi
    for name in JAVABOARD_ATTACHMENT_UPLOAD_DIR JAVABOARD_BANNER_UPLOAD_DIR JAVABOARD_LEVEL_ICON_DIR; do
        folder=$(setting $name)
        case $folder in
            '' | data | data/* | ./data | ./data/* | "$site"/data | "$site"/data/*) ;;
            *) [ ! -d "$folder" ] || set -- "$@" "$folder" ;;
        esac
    done
    [ $# -gt 0 ] || return 0
    files=$run/backup/files-$(date +%Y%m%d-%H%M%S).tar.gz
    code=0
    (umask 077 && tar -czf "$files.new" --exclude='upload-*.part' "$@") || code=$?
    # 1: a file was deleted on the site meanwhile; the rest is there.
    if [ "$code" -le 1 ] && tar -tzf "$files.new" > /dev/null && mv "$files.new" "$files"; then
        find "$run/backup" -type f -name 'files-*.tar.gz' -mtime +7 -exec rm -f {} +
        say "백업: $files"
    else
        rm -f "$files.new"
        return 1
    fi
}

make_run() {
    (umask 077 && mkdir -p "$run") && chmod 700 "$run" && echo '*' > "$run/.gitignore" || refuse "$run 폴더를 만들지 못했습니다."
}

case $mode in
    --backup)
        check_env
        make_run
        backup || refuse "DB를 백업하지 못했습니다. .env의 DB 정보가 맞는지, pg_dump가 있고 그 버전이 DB 서버보다 낮지 않은지 보세요."
        backup_files || refuse "올린 파일을 백업하지 못했습니다. 남은 디스크 공간을 보세요. DB 백업은 만들었습니다."
        exit 0 ;;
    --stop)
        running || refuse "이 폴더에서 켠 사이트가 없습니다."
        stop_site
        say "사이트를 껐습니다."
        exit 0 ;;
    --start)
        [ -f "$run/javaboard.jar" ] || refuse "아직 켠 적이 없습니다. ./update-build.sh, ./update-switch.sh를 차례로 실행하세요."
        ! running || refuse "이미 켜져 있습니다."
        check_env
        find_java
        check_port
        start_site
        wait_for_site
        exit ;;
esac

check_build
check_env
find_java
if running; then was_up=yes; else was_up=no; check_port; fi
# The first time here the database may hold a site already (used with bootRun until now, or restored): then it is backed
# up like any other before the new version changes it.
first=no
if [ ! -f "$run/javaboard.jar" ] && [ "$mode" != --no-backup ]; then
    first=$(has_tables) || refuse "DB에 이미 쓰던 내용이 있는지 확인하지 못해 켜지 않았습니다. 바꾼 것은 없습니다.
$env_file 의 DB 주소·계정·비밀번호가 맞는지, DB가 켜져 있는지, psql이 있는지 보세요(INSTALL.md 3, 4). 새로 만든 빈 DB라 백업할 것이 없으면: ./update-switch.sh --no-backup"
fi
make_run

new=no
if ! cmp -s "$jar" "$run/javaboard.jar"; then
    new=yes
    cp "$jar" "$run/javaboard.jar.new" || refuse "새 jar를 복사하지 못했습니다. 바꾼 것은 없습니다."
fi
# Not to be interrupted between stop and start. Never TERM here: the site would inherit that and could not be stopped.
trap '' INT
if [ "$was_up" = yes ]; then
    say "켜져 있는 사이트를 멈춥니다."
    page on
    stop_site
fi
if [ "$new" = yes ]; then
    if [ -f "$run/javaboard.jar" ] || [ "$first" = yes ]; then
        if [ "$mode" != --no-backup ]; then
            say "DB를 백업합니다."
            if ! backup; then
                rm -f "$run/javaboard.jar.new"
                if [ "$was_up" = yes ]; then
                    say "백업하지 못해 이전 버전을 다시 켭니다."
                    start_site
                    wait_for_site || :
                fi
                refuse "DB를 백업하지 못해 새 버전으로 바꾸지 않았습니다(쓰던 것은 그대로 둠). pg_dump가 있고 그 버전이 DB 서버보다 낮지 않은지 보세요. 백업을 따로 했으면: ./update-switch.sh --no-backup"
            fi
        fi
        if [ -f "$run/javaboard.jar" ] && { [ "$was_up" = yes ] || [ ! -f "$run/javaboard.jar.prev" ]; }; then
            mv "$run/javaboard.jar" "$run/javaboard.jar.prev"
        fi
    fi
    mv "$run/javaboard.jar.new" "$run/javaboard.jar"
fi
say "켭니다. 처음이거나 DB가 바뀌는 업데이트면 1~2분 걸릴 수 있습니다."
start_site
trap - INT
if ! wait_for_site; then
    [ ! -f "$run/javaboard.jar.prev" ] || say "이전 버전으로 되돌리는 방법은 INSTALL.md 8.0에 있습니다. DB가 이미 바뀌었을 수 있어 자동으로 되돌리지 않습니다." >&2
    exit 1
fi
say "- 끄기: ./update-switch.sh --stop, 다시 켜기: ./update-switch.sh --start"
[ -f "$run/javaboard.jar.prev" ] || say "- 관리자가 아직 없으면: ./gradlew bootRun --args=--create-admin (INSTALL.md 6)"
