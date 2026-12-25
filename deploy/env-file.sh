# shellcheck shell=sh disable=SC2154
# The site folder's .env for the scripts that start Java themselves (run-here.sh, create-admin.sh). Read by them, not run
# by itself: they set core and site and have refuse().

env_file=$site/.env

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
# The settings as environment variables of this shell, for the Java it starts.
export_env() {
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
}
