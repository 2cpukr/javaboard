#!/usr/bin/env bash
# 부하 테스트용 게시판과 예시 데이터를 만듭니다. 테스트 전용 서버·DB에서만 쓰세요(README.md).
#
# 필요한 환경변수
#   BASE_URL           javaboard 주소(예: http://127.0.0.1:8080). 서버는 JAVABOARD_ADMIN_HTTP_BASIC=true 로 띄웁니다.
#   ADMIN_USERNAME     슈퍼 관리자 아이디(INSTALL.md 6장으로 만든 계정)
#   ADMIN_PASSWORD     그 비밀번호(셸 기록에 남지 않게 read -s 로 넣으세요)
#   MEMBER_HASH        테스트 회원 비밀번호의 BCrypt 해시(htpasswd -nBC 10 x | cut -d: -f2)
#   PGHOST PGPORT PGUSER PGDATABASE (PGPASSWORD)  psql 이 테스트 DB에 붙는 값
# 선택: MEMBERS(기본 10000), ARTICLES_PER_BOARD(기본 100000), COMMENTS_MAX(기본 6), BOARDS(기본 lt_free,lt_qna,lt_tips)
# 다시 실행하면 회원은 그대로 두고 글·댓글을 더 넣습니다.
set -euo pipefail
cd "$(dirname "$0")"

: "${BASE_URL:?}" "${ADMIN_USERNAME:?}" "${ADMIN_PASSWORD:?}" "${MEMBER_HASH:?}"
MEMBERS=${MEMBERS:-10000}
ARTICLES_PER_BOARD=${ARTICLES_PER_BOARD:-100000}
COMMENTS_MAX=${COMMENTS_MAX:-6}
BOARDS=${BOARDS:-lt_free,lt_qna,lt_tips}

jar=$(mktemp)
trap 'rm -f "$jar"' EXIT
admin() { # method path [json]
    curl -sf -c "$jar" -b "$jar" -u "$ADMIN_USERNAME:$ADMIN_PASSWORD" -X "$1" \
        -H "X-XSRF-TOKEN: $(awk '/XSRF-TOKEN/{print $7}' "$jar")" -H 'Content-Type: application/json' \
        ${3:+-d "$3"} "$BASE_URL$2"
}
curl -s -c "$jar" -b "$jar" -u "$ADMIN_USERNAME:$ADMIN_PASSWORD" -o /dev/null "$BASE_URL/api/admin/board-groups" # CSRF 쿠키 받기

group=$(psql -Atqc "SELECT id FROM board_groups WHERE code = 'loadtest'")
if [ -z "$group" ]; then
    group=$(admin POST /api/admin/board-groups '{"code":"loadtest","name":"부하 테스트","sortOrder":9999}' \
        | sed -E 's/.*"id":([0-9]+).*/\1/')
fi
for code in ${BOARDS//,/ }; do
    if [ -z "$(psql -Atqc "SELECT id FROM boards WHERE code = '$code'")" ]; then
        admin POST /api/admin/boards "{\"groupId\":$group,\"code\":\"$code\",\"name\":\"$code\",\"pageRows\":20,
            \"deletedCommentDisplay\":\"SHOW_TEXT\",\"sortOrder\":0,\"useRecommend\":true,\"useReport\":true,
            \"useScrap\":true}" > /dev/null
        echo "게시판 $code 만듦"
    fi
done

echo "회원 $MEMBERS, 게시판마다 글 $ARTICLES_PER_BOARD 개를 넣습니다(몇 분 걸립니다)…"
psql -q -v members="$MEMBERS" -v articles_per_board="$ARTICLES_PER_BOARD" -v comments_max="$COMMENTS_MAX" \
    -v member_hash="$MEMBER_HASH" -v boards="$BOARDS" -f seed.sql
psql -Atc "SELECT '회원 ' || (SELECT count(*) FROM users WHERE username LIKE 'lt\_user\_%')
           || ', 글 ' || (SELECT count(*) FROM articles) || ', 댓글 ' || (SELECT count(*) FROM article_comments)"
