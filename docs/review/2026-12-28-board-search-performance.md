# 게시판·통합검색 성능 재검토

**구현 완료** · 2026-12-28 · [이전 홈페이지·게시판 성능 검토](2026-12-20-home-board-performance.md)

먼저 **한 게시판 조회 시 다른 파티션까지 접근하는 문제(R01)**, **방문자 캐시 적중 후에도 남는 스킨별 조회(R02)**, **통합검색의 편집기 원본 조회(R03)**를 검토한다. R08의 검사는 각 개선과 함께 추가하는 방향을 제안한다. 우선순위는 검토 의견이며 채택 여부는 메인테이너가 결정한다.

## 범위와 측정 기준

- 코어 [#782 · 0.6.39-beta](https://github.com/2cpukr/javaboard/commit/5f0a4e8847505ab191d572e5f9def982b8d3dd27)에서 측정했다. 문서 작성 기준인 [#787 · 0.6.44-beta](https://github.com/2cpukr/javaboard/commit/53b2c971e9a7a3c2cf690bfd301a4f7273d72146)까지 아래 주요 조회 코드에 변경이 없음을 확인했다.
- HTTP 재현은 로컬 H2와 임시 테스트에서 `SqlLog`로 수집한 **요청당 articles 조회 횟수**다. PostgreSQL 실험은 분리된 합성 데이터, 문자열 실험은 Java 25의 해당 메서드만 사용했다. 운영 사이트와 2cpu-custom의 실제 응답 시간·처리량은 측정하지 않았다.
- 캐시 만료와 변경 시 무효화, 동시 요청 병합, 조회 권한 재검사, 검색 집계 상한은 유지한다. 아래 제안은 기능 변경이나 스키마 변경을 전제하지 않는다.

## R01 · 높음 · 한 게시판의 깊은 페이지에서 파티션 키 누락

[BoardListPages](../../src/main/java/com/javaboard/service/board/BoardListPages.java#L87-L92)는 일반 목록에서 200행 이상을 건너뛰면 먼저 해당 게시판의 ID만 읽는다. 20행 기준 11페이지의 첫 요청에서 두 번째 SQL은 [findByIds](../../src/main/java/com/javaboard/repository/board/ArticleSummaryRepository.java#L63-L69)의 `id in (…)`만 사용했다. [V26](../../src/main/resources/db/vendor/postgresql/V26__Partition_tables.sql#L92)의 게시판별 파티션을 이 단계에서 좁힐 수 없다.

PostgreSQL 18에서 `LIST(board_id)`, 기본 키 `(id, board_id)`, 게시판 100개에 각각 2,000행을 넣고 통계를 갱신했다. 1번 게시판의 ID 1981~2000에 대해 `id, title`을 읽었다. `EXPLAIN (ANALYZE, BUFFERS, TIMING OFF)`로 조건별 16회 중 앞 4회를 제외한 중앙값을 비교했다.

| 조건 | 반환 행 | 접근 파티션 | 공유 버퍼 적중 블록 | 계획 시간 | 실행 시간 |
|---|---:|---:|---:|---:|---:|
| ID 20개 | 20 | 100 | 201 | 0.805 ms | 0.710 ms |
| 같은 ID와 board_id = 1 | 20 | 1 | 3 | 0.074 ms | 0.025 ms |

**검토 요청** — 첫 단계의 인덱스 조회는 유지하고 두 번째 조회에 게시판 조건을 전달할 수 있는가? [게시판 검색](../../src/main/java/com/javaboard/service/board/BoardSearchPages.java#L115)에서 쓰는 `findOnBoard`는 게시판도 함께 읽으므로 조인 비용까지 비교한다. 이동·삭제된 글 제외와 ID 순서를 검증한다. 여러 게시판을 합치는 경로는 따로 판단한다.

## R02 · 높음 · 캐시된 목록의 상태 표시가 게시글을 다시 읽음

[방문자 목록 캐시](../../src/main/java/com/javaboard/service/board/ArticleQueryService.java#L83-L92)에서 목록을 꺼낸 뒤 [PostLister](../../src/main/java/com/javaboard/service/post/PostLister.java#L70-L74)가 스킨의 상태 표시를 요청한다. [장터](../../src/main/java/com/javaboard/service/market/MarketBoardSkin.java#L107-L115)·[구인](../../src/main/java/com/javaboard/service/board/skin/JobBoardSkin.java#L99-L113)·[Q&A](../../src/main/java/com/javaboard/service/qna/QnaBoardSkin.java#L129-L137)는 모두 `summaries.findAllById(list.ids())`를 실행한다. 이 SQL에도 R01의 게시판 조건이 없다.

[혼잡 시간대 테스트](../../src/test/java/com/javaboard/controller/board/BusyVisitorQueriesTest.java#L32-L52)와 같이 방문자 캐시를 켜고 혼잡 상태를 설정했다. 각 스킨에 글 275개를 두고 비로그인 방문자로 첫 페이지를 두 번 열었다.

| 스킨 | 첫 요청 | 두 번째 요청 |
|---|---:|---:|
| 기본 | 4 | 0 |
| 장터 | 4 | 1 |
| 구인 | 4 | 1 |
| Q&A | 4 | 1 |

**검토 요청** — [목록을 만들 때](../../src/main/java/com/javaboard/service/board/ArticleQueryService.java#L149-L158) 이미 읽은 요약 정보로 상태 표시를 만들 수 있는가? 캐시 적중 시 추가 글 조회 0회를 목표로 한다. 공지, 구인 마감 시각 경과, 장터 상태 전환, 포인트 설정 변경, 앱과 사이트 스킨 호환성을 확인한다. 화면 표시용 캐시에 회원별 정보나 열람 제한 필드가 섞이지 않아야 한다.

## R03 · 높음 · 통합검색이 편집기 원본까지 읽음

[SiteSearchService](../../src/main/java/com/javaboard/service/search/SiteSearchService.java#L96-L135)는 캐시된 결과 ID도 다시 읽어 이동·삭제·비밀글 변경을 확인한다. 이때 [findAllInOrder](../../src/main/java/com/javaboard/repository/board/ArticleSearchRepository.java#L362-L371)가 글 엔티티 전체를 읽는다. R05의 두 번째 요청에 남은 한 번의 SQL에도 요약문에 쓰지 않는 `content_doc`이 포함됐다. [본문 길이 설정](../../src/main/java/com/javaboard/service/board/ArticleContentLimit.java#L23-L28)의 기본값에서는 편집기 문서가 최대 30만 자까지 허용된다. 실제 전송량은 글마다 다르다.

**검토 요청** — 검색 결과용 조회에서 일반 텍스트 본문과 제목, 작성자, 열람 판단 및 표시 필드만 선택할 수 있는가? [검색 캐시 테스트](../../src/test/java/com/javaboard/controller/search/SiteSearchCacheTest.java)에 있는 변경 후 재검사를 유지하고 차단, 마감, 1:1 문의, 검색 결과 순서도 확인한다. 첫 요청과 캐시 적중 양쪽에서 원본 JSON을 읽지 않는지 검사한다.

## R04 · 중간 · 검색 결과 20건의 본문 반복 탐색

[검색 결과 생성](../../src/main/java/com/javaboard/service/search/SiteSearchService.java#L102-L118)에서 제목에 검색어가 없으면 본문을 검사한다. [SearchHighlighter](../../src/main/java/com/javaboard/service/search/SearchHighlighter.java#L44-L76)는 160자 요약문을 만들 때 본문 전체의 공백을 정규식으로 정리하고 검색어 위치를 다시 찾는다.

댓글에만 검색어가 있는 경우를 가정했다. 공백과 줄바꿈이 있는 한글 본문 20건에 대해 `contains`와 `snippet`을 연속 호출했다. 12회 예열 후 21회 중앙값이며 할당량은 해당 스레드가 한 묶음 처리 중 할당한 바이트다. DB·HTTP·템플릿 비용은 제외했다.

| 글당 본문 | 검색어 1개 | 검색어 5개 | 20건당 할당량 |
|---|---:|---:|---:|
| 1,000자 | 1.3 ms | 4.4 ms | 0.27 MiB |
| 10,000자 | 8.7 ms | 39.1 ms | 2.45 MiB |
| 20,000자 | 17.0 ms | 77.0 ms | 4.81 MiB |

**검토 요청** — 검색어 정렬과 위치 탐색 결과를 재사용할 수 있는가? 공백 정리 전후의 위치 차이, 긴 검색어 우선 규칙, 대소문자, 댓글 일치 표시와 차단 처리까지 결과가 같아야 한다. 일반 길이의 글에서도 이득이 있는지 비교한다.

## R05 · 중간 · 흔한 검색어의 게시판별 집계 횟수

[SiteSearchMatches](../../src/main/java/com/javaboard/service/search/SiteSearchMatches.java#L156-L172)는 결과가 미리 좁혀지지 않고 개수 상한이 켜져 있으면 게시판별로 센다. [집계 경로](../../src/main/java/com/javaboard/repository/board/ArticleSearchRepository.java#L99-L116)는 제목·본문에서 상한을 넘지 않으면 댓글을 포함해 한 번 더 센다. [countUpTo](../../src/main/java/com/javaboard/repository/board/ArticleSearchRepository.java#L354-L360)는 상한보다 하나 더 읽은 ID 목록 크기를 쓴다.

- 공개 게시판 4개, 각 275건의 본문에 같은 단어를 넣고 `javaboard.search.count-cache=2m`으로 같은 방문자 검색을 두 번 요청했다.
- 첫 요청의 글 조회 13회 중 8회가 게시판별 집계였다. 재요청은 R03의 1회였다. 한 차례 집계에서 게시판 100개가 모두 두 번씩 조회되는 경우 200회라는 수치는 코드에서 산출한 예측이다.

**검토 요청** — 게시판 10·50·100개, 드문 단어와 흔한 단어, 첫 검색과 재검색을 나눠 PostgreSQL과 pg_bigm 환경에서 측정한다. 파티션별 조기 종료와 기본 500+ 표시를 유지하면서 묶음 조회나 DB 내부의 제한 집계가 유리한지 비교한다. 전체 일치 건수를 매번 세거나 권한이 다른 회원의 결과를 공유하지 않는다.

## R06 · 중간 · 최근 글 페이지 수를 위해 ID 최대 1,000개 전송

[RecentPosts](../../src/main/java/com/javaboard/service/board/RecentPosts.java#L57-L80)는 첫 페이지가 20행 미만일 때를 제외하면 [findSomeIds](../../src/main/java/com/javaboard/repository/board/ArticleSummaryRepository.java#L89-L91)의 크기로 페이지 수를 구한다. 50페이지 상한에 따라 최대 1,000개의 ID를 가져온다. 로그인 회원은 방문자 캐시를 거치지 않는다.

**검토 요청** — DB 안에서 같은 상한까지 센 뒤 숫자 하나만 돌려줄 때 전송량과 객체 할당이 얼마나 줄어드는가? 여러 DB에서의 호환 비용도 고려한다. 접근 가능한 게시판 범위와 0·19·20·999·1,000·1,001건의 마지막 페이지 동작을 유지한다.

## R07 · 낮음 · 큰 위젯 하나가 다른 게시판의 조회량도 늘림

[BoardHomeService](../../src/main/java/com/javaboard/service/board/home/BoardHomeService.java#L168-L195)는 웹과 앱이 캐시를 함께 쓰도록 전체 위젯 중 가장 큰 개수를 기준으로 삼는다. [최신 글 병합](../../src/main/java/com/javaboard/service/board/home/BoardHomeService.java#L122-L126)은 후보를 전부 정렬한 뒤 개수를 제한한다.

최근 글 10건, 공개 게시판 100개, 한 위젯만 30건, 다른 스킨은 10건 이하가 필요하다고 가정한다. 모든 게시판에 글이 충분하고 캐시가 비면 현재 최대 3,000건을 읽는다. 게시판별 필요량을 적용하면 30 + 99 × 10 = 1,020건이다. 설정에 따른 계산 예시다.

**검토 요청** — 캐시가 비었을 때 읽은 행 수와 적중 시 정렬 비용을 분리해 비교한다. 웹·앱이 번갈아 요청할 때 재조회가 늘지 않는지, 동시 요청 병합과 변경 시 무효화가 보존되는지 확인한다. 차이가 작으면 보류한다.

## R08 · 중간 · 성능 회귀 검사의 범위

기존 성능 그룹은 단일 테스트 프로세스에서 51개 클래스, **169건 통과, 생략 0건**이었다. 메모리 3.7 GiB 환경의 첫 병렬 실행은 프로세스 종료 코드 137과 메모리 부족 기록이 있었고, 단일 프로세스에서 통과했다. 이 결과만으로 CI 병렬 설정 변경을 제안하지 않는다.

```sh
./gradlew test -Pgroups=performance -PtestForks=1
```

이 명령은 기존 성능 그룹을 실행한다. 위의 추가 HTTP 재현, PostgreSQL 실험, Java 측정은 검토용 임시 환경에서 따로 진행했다.

| 관련 항목 | 추가를 제안하는 검사 |
|---|---|
| R01 | [깊은 페이지 검사](../../src/test/java/com/javaboard/service/board/BoardListPagesTest.java)에 게시판 조건과 순서를 추가하고 실제 PostgreSQL에서 접근 파티션 확인 |
| R02 | 혼잡 시간대 방문자 검사를 스킨별로 실행하고 회원의 최신 상태 조회도 유지 |
| R03 | 변경된 글의 권한을 재검사하면서 검색 SQL에서 편집기 원본 제외 |
| R04·R05 | 본문 길이와 게시판 수를 달리해 처리 시간·할당량·SQL 횟수를 별도 기록 |
| R06·R07 | 페이지 상한과 위젯 설정별 반환 행 수, 캐시 갱신 시 재조회 확인 |

[화면별 SQL 횟수 검사](../../src/testFixtures/java/com/javaboard/support/ScreenQueriesTestSupport.java#L55-L73)는 유지한다. 일반 CI에서는 조회 조건과 결과 같은 재현 가능한 속성을 우선 검사하고, 환경에 민감한 시간 수치는 같은 환경에서 전후를 비교한다.

## 교차 검토 결론

Claude Code가 0.6.44-beta를 게시판 100개, 글 138,500개, PostgreSQL 16에서 실제로 띄워 대조했다([요약과 측정 조건](https://github.com/2cpukr/javaboard/pull/788#issuecomment-8136999822)). 관찰은 모두 소스와 맞지만, R03·R05·R06은 느린 원인이 이 문서의 예상과 달라 고치는 방법을 바꾼다. 공통 원인은 게시판이 많을 때의 파티션 접근과 실행 계획 시간이다. `join fetch a.board`와 `a.board.id in (…)`을 함께 쓰면 조건이 조인한 게시판에 걸려 파티션이 좁혀지지 않는다(`=`이면 좁혀진다).

| 항목 | 확인한 것 | 결론 |
|---|---|---|
| [R01](https://github.com/2cpukr/javaboard/pull/788#issuecomment-8136997718) | 두 번째 조회가 4,020블록. 게시판 조건을 더하면 70블록 안팎 | 게시판 조건을 준다 |
| [R02](https://github.com/2cpukr/javaboard/pull/788#issuecomment-8136997959) | 회원은 첫 쪽부터 매번 생기고, 갤러리도 캐시된 목록에서 사진을 2회 조회 | 줄을 만들 때 표시도 만들어 목록과 함께 둔다. 갤러리 포함 |
| [R03](https://github.com/2cpukr/javaboard/pull/788#issuecomment-8136998183) | `content_doc`만 빼면 실행 시간은 그대로(1.28 → 1.29 ms), 게시판 조건을 주면 0.26 ms | 둘 다 고친다 |
| [R04](https://github.com/2cpukr/javaboard/pull/788#issuecomment-8136998461) | 보통 글은 한 쪽에 0.5 ms 미만 | 본문에 낱말이 없을 때 두 번째 탐색만 없앤다 |
| [R05](https://github.com/2cpukr/javaboard/pull/788#issuecomment-8136998666) | 게시판 100개에서 200회, 0.59~0.80초. 묶음 조회의 이득은 6~24% | 글이 상한 이하인 게시판의 첫 집계만 건너뛴다 |
| [R06](https://github.com/2cpukr/javaboard/pull/788#issuecomment-8136998912) | 번호 전송(0.2 ms)이 아니라 실행 계획(12.6 ms)이 비용 | DB에서 세지 않고 메모리의 게시판별 글 수로 |
| [R07](https://github.com/2cpukr/javaboard/pull/788#issuecomment-8136999136) | 줄어드는 정렬 시간이 0.2 ms | 하지 않는다 |
| [R08](https://github.com/2cpukr/javaboard/pull/788#issuecomment-8136999334) | 문제들은 게시판이 많아야 드러난다 | 고치는 PR마다 횟수·조건·파티션을 검사한다 |
| [N1](https://github.com/2cpukr/javaboard/pull/788#issuecomment-8136999574)(새로 찾음) | 회원이 "최근 게시글"을 열 때마다 실행 계획만 28 ms(응답 51 ms) | 읽을 수 있는 게시판이 같은 회원끼리 읽은 글을 몇 초 함께 쓴다 |

## 최종 결정

메인테이너 결정(2026-12-28): **R07을 빼고 위 결론대로 모두 고친다.** 리뷰 PR #788은 병합하지 않고 닫고, 이 문서는 첫 개선 PR로 옮긴다.

| 하지 않는 것 | 까닭 |
|---|---|
| R07 게시판별로 다른 위젯 수 | 줄어드는 시간이 거의 없고, 웹과 앱이 서로의 캐시를 모자란다고 보고 번갈아 다시 읽을 수 있음 |
| R04 위치 재사용, 본문에 낱말이 있을 때의 최적화 | 보통 글에서는 이득이 없고 코드만 복잡해짐 |
| R05 묶음 조회, DB 전용 집계 | 이득이 작고 상한에서 멈추는 장점을 잃음. 흔한 낱말을 끝까지 세면 몇 초가 걸림 |
| R08 처리 시간·할당량 검사 | CI 컴퓨터마다 달라 유지 비용이 더 큼 |

## 구현·검증 결과

| 항목 | PR | 결과 |
|---|---|---|
| R01·R02 | [#792](https://github.com/2cpukr/javaboard/pull/792) | 깊은 쪽의 두 번째 조회가 그 게시판의 파티션만 읽는다(게시판 100개에서 약 4,000블록 → 63블록). 장터·구인·Q&A의 표시는 `BoardSkin.badges`로 줄과 함께 만들어 회원도 글을 다시 읽지 않고, 갤러리 사진 주소는 비회원용 목록에 함께 담는다(`BoardSkin.forVisitors`). `BusyVisitorQueriesTest`가 네 스킨의 조회 0회를, `PostgresFeaturesTest`가 읽은 파티션을 본다 |
| N1·R06 | [#797](https://github.com/2cpukr/javaboard/pull/797) | 볼 수 있는 게시판이 같은 회원끼리 읽은 쪽을 몇 초 함께 쓴다(`RecentPages`). 글이 바뀌면 바로 새로 읽는다. 쪽 수는 메모리의 게시판별 글 수로 셈한다(`BoardPostCounts.together`). 게시판 100개에서 응답 52 ms → 16 ms, 기억한 것이 없을 때 45 ms 안팎. `RecentPagesQueriesTest`가 조회 0회와 권한이 다른 회원을, `RecentPostsLastPageTest`가 0·19·20·999·1,000·1,001건을 본다 |
| R03·R04·R05 | [#798](https://github.com/2cpukr/javaboard/pull/798) | 검색이 글 번호와 게시판을 함께 기억하고, 그 게시판들의 파티션에서 `content_doc` 없이 읽는다(`ArticleSearchRepository.read`). 실행 계획까지 새로 세울 때 15 ms → 1.3 ms이고, 같은 연결에서 되풀이해 계획을 다시 쓸 때는 차이가 없다(DB 3.7 ms와 4.9 ms, 응답 26 ms와 28 ms). 본문에 낱말이 없으면 앞부분만 잘라 정리한다. 글이 상한 이하인 게시판은 한 번에 세어 게시판 100개에서 흔한 낱말의 첫 검색이 쿼리 210회 → 113회, 636 ms → 466 ms. `ListColumnsTest`가 편집기 원본을 읽지 않는지를, `PostgresFeaturesTest`가 읽은 파티션을, `SiteSearchCacheTest`가 그사이 마감된 구인 글의 본문이 안 나오는지를 본다 |
