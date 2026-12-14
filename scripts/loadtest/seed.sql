-- 부하 테스트용 예시 데이터. 테스트 전용 DB에만 넣습니다(운영 DB에 넣지 마세요).
-- setup.sh가 게시판을 만든 뒤 부릅니다. psql 변수:
--   members             만들 회원 수(아이디 lt_user_1 … lt_user_N)
--   articles_per_board  게시판마다 만들 글 수
--   comments_max        글마다 댓글 0~comments_max개(평균 절반)
--   member_hash         모든 테스트 회원의 비밀번호 BCrypt 해시
--   boards              글을 넣을 게시판 코드, 쉼표로 구분(예: 'free,qna,tips')
\set ON_ERROR_STOP on
BEGIN;

-- 이미 넣었으면(다시 실행) 회원은 건너뜁니다.
INSERT INTO users (username, password_hash, member_level, status, public_id, terms_agreed_at, privacy_agreed_at,
                   created_at, updated_at)
SELECT 'lt_user_' || g, :'member_hash', 2, 'ACTIVE', substr(md5('lt' || g || random()), 1, 22),
       now() AT TIME ZONE 'Asia/Seoul', now() AT TIME ZONE 'Asia/Seoul',
       -- 가입 직후 글쓰기 제한(새 회원)에 걸리지 않게 한 달 전에 가입한 것으로 둡니다.
       (now() AT TIME ZONE 'Asia/Seoul') - interval '30 days', now() AT TIME ZONE 'Asia/Seoul'
FROM generate_series(1, :members) g
ON CONFLICT (username) DO NOTHING;

INSERT INTO user_profiles (user_id, nickname, email, email_verified, created_at, updated_at)
SELECT u.id, '테스트회원' || substr(u.username, 9), u.username || '@loadtest.invalid', true,
       now() AT TIME ZONE 'Asia/Seoul', now() AT TIME ZONE 'Asia/Seoul'
FROM users u
WHERE u.username LIKE 'lt\_user\_%' AND NOT EXISTS (SELECT 1 FROM user_profiles p WHERE p.user_id = u.id);

-- 낱말을 섞어 제목·본문을 만듭니다. 흔한 낱말 45개와 만든 낱말 3,000개를 고르게 섞어, 흔한 낱말 하나는
-- 글의 몇 % 에만 나오게 합니다(실제 게시판처럼 검색 결과가 일부만 걸리게).
CREATE TEMP TABLE lt_words(w) ON COMMIT DROP AS
SELECT unnest(string_to_array('자바 스프링 서버 게시판 질문 답변 설정 오류 해결 방법 데이터베이스 성능 캐시 '
    || '리눅스 우분투 도커 네트워크 보안 로그인 업데이트 후기 추천 사진 여행 맛집 커피 노트북 키보드 모니터 '
    || '그래픽카드 메모리 디스크 백업 클라우드 요금 할인 이벤트 공지 테스트 개발 배포 코드 리뷰', ' '));
INSERT INTO lt_words
SELECT x || y || z FROM unnest(string_to_array('가 나 다 라 마 바 사 아 자 차 카 타 파 하 고 노 도 로 모', ' ')) x,
       unnest(string_to_array('강 남 동 련 몽 빛 산 온 정 춘 한 결 곤 별', ' ')) y,
       unnest(string_to_array(' 기 루 미 소 진 터 하 현 리 우 연 빈', ' ')) z
ORDER BY md5(x || y || z) LIMIT 3000;
-- 미리 만든 문장(낱말 20개) 5,000개를 이어 붙여 본문·댓글을 만듭니다(낱말마다 고르면 너무 느림).
CREATE TEMP TABLE lt_word_list ON COMMIT DROP AS SELECT row_number() OVER () AS i, w FROM lt_words;
CREATE TEMP TABLE lt_sentences ON COMMIT DROP AS
SELECT s.i, string_agg(l.w, ' ') AS text
FROM generate_series(1, 5000) s(i)
CROSS JOIN LATERAL (SELECT 1 + floor(random() * (SELECT count(*) FROM lt_word_list))::int + s.i * 0 AS k
                    FROM generate_series(1, 20)) pick
JOIN lt_word_list l ON l.i = pick.k
GROUP BY s.i;
CREATE UNIQUE INDEX ON lt_sentences (i);
CREATE TEMP TABLE lt_members ON COMMIT DROP AS
SELECT row_number() OVER (ORDER BY id) AS rn, id FROM users WHERE username LIKE 'lt\_user\_%';
CREATE TEMP TABLE lt_member_count ON COMMIT DROP AS SELECT count(*)::int AS n FROM lt_members;

CREATE TEMP TABLE lt_new_articles (id bigint, board_id bigint) ON COMMIT DROP;

WITH b AS (
    SELECT id FROM boards WHERE code = ANY (string_to_array(:'boards', ','))
), rows AS (
    SELECT b.id AS board_id, g,
           nextval(pg_get_serial_sequence('articles', 'id')) AS id,
           1 + floor(random() * (SELECT n FROM lt_member_count))::int AS author_rn,
           (now() AT TIME ZONE 'Asia/Seoul') - (random() * interval '730 days') AS at
    FROM b, generate_series(1, :articles_per_board) g
), ins AS (
    INSERT INTO articles (id, board_id, author_id, thread_no, reply_path, title, content, view_count,
                          created_at, updated_at, content_format)
    SELECT r.id, r.board_id, m.id, -r.id, '',
           (SELECT array_to_string((string_to_array(text, ' '))[1:4 + (r.g % 4)], ' ')
            FROM lt_sentences WHERE i = 1 + (r.id * 31 % 5000)) || ' ' || r.g,
           (SELECT string_agg(text, ' ') FROM lt_sentences
            WHERE i IN (SELECT 1 + floor(random() * 5000)::int + r.g * 0 FROM generate_series(1, 2 + (r.g % 8)))),
           floor(random() * 500)::int, r.at, r.at, 'TEXT'
    FROM rows r JOIN lt_members m ON m.rn = r.author_rn
    RETURNING id, board_id
)
INSERT INTO lt_new_articles SELECT id, board_id FROM ins;

INSERT INTO article_comments (article_id, board_id, author_id, content, created_at, updated_at)
SELECT a.id, a.board_id, m.id,
       (SELECT array_to_string((string_to_array(text, ' '))[1:5 + (c % 15)], ' ')
        FROM lt_sentences WHERE i = 1 + ((a.id * 17 + c * 101) % 5000)),
       (now() AT TIME ZONE 'Asia/Seoul') - (random() * interval '700 days'),
       (now() AT TIME ZONE 'Asia/Seoul')
FROM lt_new_articles a
CROSS JOIN LATERAL generate_series(1, floor(random() * (:comments_max + 1))::int) c
JOIN lt_members m ON m.rn = 1 + (a.id * 7 + c * 13) % (SELECT n FROM lt_member_count);

COMMIT;
ANALYZE users; ANALYZE user_profiles; ANALYZE articles; ANALYZE article_comments;
