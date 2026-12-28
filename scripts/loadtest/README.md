# 부하 테스트 (k6)

많은 사람이 함께 쓸 때 javaboard가 얼마나 버티는지, 어디가 먼저 느려지는지 재는 도구입니다.
**테스트 전용 서버와 DB에서만** 돌리세요. 회원·글을 대량으로 넣고 글·댓글을 실제로 씁니다.

| 파일 | 하는 일 |
|------|---------|
| `setup.sh` | 관리자 로그인 뒤 관리자 화면과 같은 요청으로 테스트 게시판(`lt_free`, `lt_qna`, `lt_tips`, 그룹 `loadtest`)을 만들고 `seed.sql`을 부름 |
| `seed.sql` | 테스트 회원(`lt_user_1`…), 게시판마다 글, 글마다 댓글을 넣고 `ANALYZE` |
| `javaboard.js` | k6 시나리오: 비회원 읽기, 검색, 회원 쓰기를 단계적으로 늘림 |

## 1. 준비

1. 테스트용 PostgreSQL과 javaboard를 INSTALL.md대로 띄웁니다. 운영 DB를 쓰지 마세요.
2. 쿼리별 시간을 보려면 PostgreSQL에 `pg_stat_statements`를 켭니다(선택):
   `postgresql.conf`에 `shared_preload_libraries = 'pg_stat_statements'`, 다시 시작 뒤 `CREATE EXTENSION pg_stat_statements;`.
   `pg_stat_statements.track_planning = on`도 켭니다. 기본값에서는 실행 계획을 세우는 시간이 보이지 않는데, 게시판(파티션)이 많으면 실행보다 오래 걸릴 수 있습니다.
   느린 쿼리 로그는 `ALTER SYSTEM SET log_min_duration_statement = 300; SELECT pg_reload_conf();`.
3. k6를 설치합니다: https://grafana.com/docs/k6/latest/set-up/install-k6/ (또는 Go가 있으면 `go install go.k6.io/k6@latest`).
   사용 통계 전송을 끄려면 `K6_NO_USAGE_REPORT=true`.

## 2. 데이터 넣기

`setup.sh`는 관리자 로그인 화면으로 로그인한 뒤 관리자 화면과 같은 방법(세션과 CSRF 토큰)으로 게시판을 만듭니다. 그래서 OTP를 쓰지 않는 슈퍼 관리자 계정이 필요합니다. 비밀 경로(`JAVABOARD_ADMIN_PATH`)를 넣었다면 `ADMIN_PATH`에 같은 값을 줍니다.
테스트 회원 비밀번호는 아무 값이나 정하고 그 BCrypt 해시를 넘깁니다. 비밀번호는 기록에 남지 않게 `read -s`로 넣으세요.

```bash
read -s ADMIN_PASSWORD; export ADMIN_PASSWORD
read -s MEMBER_PASSWORD; export MEMBER_PASSWORD
export MEMBER_HASH=$(htpasswd -nbBC 10 x "$MEMBER_PASSWORD" | cut -d: -f2)
export BASE_URL=http://127.0.0.1:8080 ADMIN_USERNAME=<슈퍼 관리자 아이디>
export PGHOST=127.0.0.1 PGPORT=5432 PGUSER=<DB 사용자> PGDATABASE=<테스트 DB>   # 필요하면 PGPASSWORD
scripts/loadtest/setup.sh
```

기본은 회원 1만 명, 게시판마다 글 10만 개(합 30만), 글마다 댓글 0~6개(약 180만)이며, 4코어에서 10분쯤 걸립니다.
`MEMBERS`, `ARTICLES_PER_BOARD`, `COMMENTS_MAX`, `BOARDS`로 바꿉니다. 다시 실행하면 회원은 두고 글·댓글을 더 넣습니다.
회원은 30일 전에 가입한 것으로 넣어 새 회원 작성 제한에 걸리지 않습니다.

## 3. 돌리기

k6가 한 컴퓨터(한 IP)에서 요청을 보내므로 웹 스로틀링에 곧 걸립니다(모든 요청이 429). 재기 전에 테스트 DB에서 한도를 비우고 앱을 다시 켭니다(또는 30초 기다림):

```sql
UPDATE site_settings SET setting_value = '' WHERE setting_key IN ('web.rate_limits', 'web.write_rate_limits', 'web.not_found_limits');
```

```bash
k6 run -e BASE_URL=http://127.0.0.1:8080 -e MEMBER_PASSWORD="$MEMBER_PASSWORD" \
       -e PEAK=200 -e RAMP=1m --summary-export result.json scripts/loadtest/javaboard.js
```

동시 사용자를 PEAK의 1/4 → 1/2 → 전부로 RAMP마다 늘린 뒤 줄입니다(약 RAMP×4).

| 옵션 | 기본 | 뜻 |
|------|------|----|
| `PEAK` | 200 | 최대 동시 사용자 |
| `RAMP` | 1m | 단계 길이 |
| `READ_SHARE` / `SEARCH_SHARE` / `MEMBER_SHARE` | 0.7 / 0.1 / 0.2 | 비회원 읽기·검색·회원 비율. 0이면 그 무리는 돌지 않음(예: 검색 없이 `-e SEARCH_SHARE=0 -e READ_SHARE=0.8`) |
| `WRITE_RATIO` / `COMMENT_RATIO` | 0.05 / 0.2 | 회원이 한 번 돌 때 글·댓글을 쓸 확률 |
| `THINK` | 1 | 요청 사이 쉬는 초 |
| `BOARDS`, `MEMBERS` | lt_free,lt_qna,lt_tips / 10000 | 테스트 게시판과 회원 수(`setup.sh`와 같게) |
| `DEBUG` | | 1이면 실패한 요청의 주소·상태를 출력 |

k6, 앱, DB가 한 컴퓨터에 있으면 서로 CPU를 나눠 쓰므로, 가능하면 k6는 다른 컴퓨터에서 돌리세요.

## 4. 결과 읽기

- 테스트 게시판은 3개라 게시판 수에 따라 느려지는 것은 보이지 않습니다. 목록·검색·최근 게시글을 고쳤으면 게시판을 40개 이상 두고도 재 봅니다.
- k6 요약의 `http_reqs`(초당 요청), `http_req_failed`(실패율), `http_req_duration{name:list|view|search|comment|write}`의 p95(95%가 이 안에 끝남)를 봅니다.
- 느려지는 곳은 DB 쿼리부터 봅니다:
  ```sql
  SELECT calls, round(mean_exec_time::numeric, 2) AS avg_ms,
         round((100 * total_exec_time / sum(total_exec_time) OVER ())::numeric, 1) AS pct,
         left(query, 150) FROM pg_stat_statements ORDER BY total_exec_time DESC LIMIT 10;
  ```
  측정 전에 `SELECT pg_stat_statements_reset();`.
- 앱 로그의 `Connection is not available`은 DB 연결이 모자란 것입니다(INSTALL.md `JAVABOARD_DB_POOL_SIZE`). 느린 쿼리가 연결을 잡고 있는지 먼저 봅니다.
- 앱 CPU가 높으면 JFR로 어디서 쓰는지 봅니다: `jcmd <pid> JFR.start duration=60s filename=lt.jfr settings=profile`, 그 뒤 `jfr print --events jdk.ExecutionSample lt.jfr`.

## 5. 2026-12-14 결과 (참고)

클라우드 4코어 한 대에 k6·앱·PostgreSQL 16을 함께, 위 기본 데이터, `PEAK=200 RAMP=1m`. p95는 초.

| 측정 | 초당 요청 | 실패 | 목록 | 글 보기 | 검색 | 글 쓰기 |
|------|----------|------|------|---------|------|---------|
| 처음 | 4.4 | 23% | 60 | 60 | 60 | 39 |
| 검색·조회수 고침 뒤(PR #34, #35) | 10.5 | 0% | 34 | 21 | 35 | 2.1 |
| 검색 제외, 이전·다음 글·연결 고침 뒤(#36~#39) | 46 | 0% | 5.4 | 2.7 | – | 0.3 |
| 검색 제외, 정적 파일 주소 고침 뒤(#40) | 81 | 0% | 0.98 | 0.97 | – | 0.97 |
| 검색 제외, 게시판 글 수 고침 뒤(#41, #42) | 103 | 0% | 0.28 | 0.29 | – | 0.26 |
| 검색 포함(같은 코드) | 12 | 0.5% | 32 | 40 | 48 | 21 |
| 검색 포함, pg_bigm 뒤(#45) | 86 | 0% | 0.71 | 0.71 | 1.6 | 0.65 |

고친 것(각 PR):
- #34 검색 쿼리를 읽을 수 있는 게시판으로 줄이고 글·댓글을 UNION으로(사이트 검색 18.8초 → 1.7초)
- #35 조회수를 메모리에 모아 10초마다 쓰고, 글 보기에 세션을 만들지 않음
- #36 이전·다음 글 쿼리에 범위 조건(141ms → 0.05ms)
- #37 현재 접속자 쓰기 경합 고침, DB 연결 수 설정 `JAVABOARD_DB_POOL_SIZE`
- #38 사이트 검색 쪽 결과 캐시
- #39 홈 최근 글을 게시판마다 읽어 합침
- #40 정적 파일 해시 주소 변환을 파일 링크에만(앱 CPU 64%를 쓰던 것)
- #41, #42 게시판 목록 글 수를 메모리에 두고 새 글·삭제만 반영, 다시 세는 간격 설정 `board.count_cache_minutes`
- #43 서버 재시작 뒤 이미 센 방문자를 페이지마다 다시 쓰던 것
- #45 두 글자 검색어용 `pg_bigm` 색인(INSTALL.md 부록 C, 두 글자 검색 1.3초 → 0.02초)

남은 병목: 흔한 낱말(글의 3%에 나옴)로 사이트 검색을 하면 게시판별 건수와 첫 쪽을 읽는 데 각각 0.5초쯤 걸립니다(다음 쪽·탭은 캐시). pg_bigm 없이 두 글자 검색이 섞이면 위 "검색 포함" 줄처럼 전체가 느려졌습니다. 지금은 pg_bigm과 사이트 설정 `search.bigram_enabled`가 없으면 두 글자 검색어를 받지 않으므로(3글자 이상 안내), 스크립트의 두 글자 낱말 검색은 바로 거절됩니다.

## 6. 2026-12-20 결과: Thymeleaf 식 컴파일, 가상 스레드 (둘 다 넣지 않음)

`spring.thymeleaf.enable-spring-el-compiler=true`(화면의 `${...}` 식을 컴파일)와 `spring.threads.virtual.enabled=true`(요청마다 가상 스레드)를 켜면 빨라지는지 쟀습니다. 클라우드 4코어 한 대에 k6·앱(Java 25, `-Xmx2g`, DB 연결 10)·PostgreSQL 16을 함께, 회원 5천·글 15만·댓글 30만, 검색 없이 읽기 75%·회원 25%, 측정마다 앱을 다시 켜고 예열한 뒤 쟀습니다. p95는 밀리초, CPU는 요청 하나에 앱이 쓴 밀리초.

| 부하 | 설정 | 초당 요청 | p95 | CPU/요청 |
|------|------|----------|-----|---------|
| 보통(동시 300명, 1초 쉼) | 지금 | 162 | 24 | 5.0 |
| | 식 컴파일 | 162 | 24 | 5.0 |
| | 가상 스레드 | 161 | 29 | 5.6 |
| | 둘 다 | 163 | 34 | 5.9 |
| 한계(동시 120명, 0.02초 쉼), 2회 | 지금 | 504, 483 | 199, 219 | 4.1, 4.2 |
| | 식 컴파일 | 479, 481 | 220, 221 | 4.4, 4.3 |
| | 가상 스레드 | 480, 455 | 327, 338 | 4.4, 4.6 |
| | 둘 다 | 451, 426 | 362, 382 | 4.8, 5.0 |
| 동시 1000명(2초 쉼) | 지금 | 249 | 339 | 5.2 |
| | 가상 스레드 | 238 | 829 | 6.1 |

- 식 컴파일: 차이가 없습니다(측정 오차 안). 화면을 그리는 시간에서 식 해석이 차지하는 몫이 작다는 뜻입니다.
- 가상 스레드: 조금 느려졌습니다(특히 p95). 원인은 재지 않았고 추정입니다: 요청은 DB 연결 10개에서 줄을 서는데, 가상 스레드는 동시에 들어오는 요청 수에 한계가 없어 더 많은 요청이 한꺼번에 줄을 서고 CPU를 나눠 씁니다. 지금의 Tomcat 스레드 한계가 오히려 그 줄을 다듬어 줍니다.
- 그래서 둘 다 넣지 않았습니다. 외부 호출을 요청 안에서 오래 기다리는 기능이 생기거나, k6와 DB를 다른 컴퓨터에 둔 운영 사양 서버에서 다른 결과가 나오면 다시 봅니다.

## 7. 2026-12-27 결과: DB 연결이 모자랄 때 (트래픽 대응)

접속이 몰려 DB 연결이 모자랄 때 비회원에게 조금 전 화면을 보이고 검색을 줄이면(FAQ "접속이 갑자기 몰리면") 얼마나 나아지는지 쟀습니다. 클라우드 4코어 한 대에 PostgreSQL 16을 코어 1개, 앱(Java 25, `-Xmx2g`)을 2개, k6를 1개에 묶고, DB에서 큰 쿼리를 계속 돌려 DB를 일부러 느리게 했습니다. 회원 5천·글 15만·댓글 30만. 동시 요청은 비회원(인기 글) 100, 비회원(흩어진 글) 15, 검색 40, 회원 40이고, 측정마다 앱을 다시 켜고 예열했습니다. 칸은 초당 완료한 요청 / 중앙값이고, 여러 번 잰 것은 모두 적었습니다.

| DB 연결 | 코드 | 비회원(인기 글) | 회원 |
|------|------|------|------|
| 10 | 전 | 34 / 1.2초, 34 / 1.3초 | 10 / 1.8초, 10 / 1.7초 |
| 10 | 뒤(바쁠 때 검색 1개) | 79 / 0.08초, 72 / 0.15초 | 23 / 0.3초, 19 / 0.6초 |
| 10 | 뒤(바쁠 때 검색 2개) | 76 / 0.15초 | 20 / 0.5초 |
| 20 | 전 | 35 / 1.0초, 42 / 0.7초 | 12 / 1.3초, 14 / 0.9초 |
| 20 | 뒤(바쁠 때 검색 1개) | 78 / 0.13초, 51 / 0.5초 | 24 / 0.3초, 12 / 1.3초 |

- 바쁠 때 검색은 1개로 정했습니다. 2개로 늘려도 끝난 검색 수는 같고(초당 0.6개) 회원 화면만 느려졌습니다.
- 대신 바쁜 동안 검색은 더 많이 거절됩니다(끝난 검색은 초당 1.0~1.5개에서 0.3~0.6개로).
- 연결 20개에서는 결과가 잴 때마다 크게 달랐습니다. 예열을 짧게 한 첫 측정에서는 차이가 없었습니다(42 → 40). 3초 넘게 기다린 비회원 요청은 표의 두 번 모두 0건이 되었습니다(전에는 131건, 53건).
- DB가 느린 것이 원인일 때 연결을 10개에서 20개로 늘린 것만으로는 비회원 화면이 초당 34개에서 35~42개가 되었을 뿐입니다. DB를 느리게 하지 않고 CPU가 먼저 다 찬 때에는 10개와 20개의 처리량이 거의 같았습니다(초당 115~120).
- 어느 측정에서도 연결을 못 받아 실패한 요청은 없었습니다.
