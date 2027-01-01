# 조회수, 글 읽기 쿼리, 목록 글 수와 캐시 (Post views and speed)

- 조회수는 읽는 사람마다 하루 한 번(회원은 계정, 비회원은 IP+브라우저 `VisitorIdentity`, 앱은 로그인 또는 IP), 검색 로봇과 글쓴이 본인(로그인한 계정이 작성자)은 세지 않습니다(이미 읽은 글의 작성자로 판단해 쿼리를 더하지 않음, `ArticleViews.count`).
  - 서버 메모리에 모았다가 10초마다(`javaboard.board.view-flush-seconds`) 글마다 한 번의 UPDATE로, 그사이 읽힌 글을 모두 한 트랜잭션에 묶어 쓰고(커밋 한 번, `DailyCounter.Together`; 실패하면 그 묶음 전체를 되돌리고 다음에 다시 씀), 서버가 멈출 때도 씁니다(`service/board/ArticleViews`, `DailyCounter`; 비정상 종료 때 아직 안 쓴 수는 사라짐).
  - UPDATE에는 게시판 번호를 함께 줘 그 게시판 파티션만 찾고(`ArticleRepository.addViewsOnBoard`, 그사이 옮긴 글은 글 번호로), 인기글 검사는 묶음마다 쿼리 한 번입니다(`ArticleCountedEvent`가 글 번호 여러 개, `PopularArticleRepository.candidatesAmong`; 예전에는 읽힌 글마다 트랜잭션 2개).
  - 글 화면은 아직 안 쓴 수를 더해 보여 줍니다.
  - 글 보기에 세션을 만들지 않습니다(부하 테스트: 비회원·로봇의 글 보기마다 DB 세션 행을 만들고 고쳐 썼음).
  - 누르기 전에 미리 받은 글(`Sec-Purpose: prefetch`)은 화면이 실제로 보였을 때 셉니다([빠른 첫 반응](01-first-response.md)).
  - 글 화면 데이터는 `ArticleViewQuery.view`.
  - 글 화면(웹·앱)은 글을 한 번만 읽습니다: `ArticleReading.openPage`(권한·비밀글 확인)가 연 글을 화면 데이터와 스킨 값(`postExtras`)에 그대로 넘기고(예전에는 세 번), 조회수는 그때 읽은 수에 아직 안 쓴 수를 더합니다(`ArticleViews.shown`).
  - 본문을 쓰지 않는 곳은 본문을 읽지 않습니다(사용자 요청 2026-12-20, 설계 검토 03 R05): 비로그인 방문자의 글 화면은 요약(`ArticleSummary`)으로만 권한을 확인하고, 캐시(`VisitorCache`)에 있으면 본문을 읽지 않으며, 없을 때만 본문까지 한 번 읽습니다.
  - 스킨 값은 그 스킨이 `postExtras`를 구현할 때만(`BoardSkin.hasPostExtras`) 읽습니다.
  - 회원·관리자는 화면에 늘 본문이 있으므로 글을 한 번 읽습니다.
  - 추천 칸, 투표·추첨의 글쓴이 확인, 댓글 수정·삭제의 글 확인, 공지·비밀글 지정, 답글 화면 제목, 글 복사 화면도 요약만 읽습니다(`ArticleQueryService.head`; `PostTextQueriesTest`).
  - 글 하나는 게시판과 함께 찾습니다(`ArticleRepository.findOnBoard`, 파티션 하나만).
  - 글을 고치거나 스레드를 찾는 쿼리도 게시판 번호를 함께 줍니다(추천 수 `addVotes`, 비밀글·공지·그룹·전체 공지 지정 `markSecret`·`markNotice`·`markWideNotice`, 답글 자리 `lockThread`·`findReplyPaths`, 답글 있는지 확인; 스레드는 한 게시판 안에만 있음; `PageQueriesTest`).
  - 글 번호만 주면 PostgreSQL이 게시판 수만큼 파티션을 모두 찾습니다.
- 검색 없는 목록의 글 수(쪽 번호·글 번호용, 공지 포함)는 서버 메모리에 두고(`service/board/BoardPostCounts`) 사이트 설정 `board.count_cache_minutes`(기본 60, 0이면 매번)마다 다시 셉니다. 그사이 새 글은 +1, 지운 글은 -1, 복사·이동·게시판 삭제·설정 변경은 다시 셈. 정확하지 않아도 되는 수라 DB에서 직접 바꾼 것 등은 다음 셀 때 맞춰집니다. 쪽 끝을 넘은 요청은 다시 셉니다. 검색·본인 글만 목록은 늘 셉니다(부하 테스트: 글 10만 개 게시판에서 목록마다 61ms, DB 시간의 85%). 서버 여러 대면 서버마다 따로 둡니다.
- 깊은 쪽(검색 없는 목록, 200번째 글 뒤부터)은 그 쪽 글 번호만 먼저 읽고(`ArticleSummaryRepository.findPlainListIds`, V155 인덱스 `idx_articles_order`만 읽음) 그 글들을 게시판 조건과 함께 번호로 가져옵니다(`service/board/BoardListPages`, 그 게시판의 파티션만 읽음). OFFSET이 건너뛰는 행을 표에서 읽지 않아, 글 많은 게시판의 뒤쪽 쪽에서 DB 읽기가 크게 줄어듭니다(PostgreSQL 16, 글 20만 개, 15만 번째: 약 40,000 블록 142ms → 약 1,100 블록 28ms; 캐시에 다 올라온 뒤에는 둘 다 약 12ms). 앞쪽 쪽은 예전처럼 한 번에 읽습니다.
- 비로그인 화면 짧은 캐시(`service/board/VisitorCache`): 로그인하지 않은 사람의 검색 없는 글 목록, 글 화면 데이터, 댓글 목록은 사이트 설정 `traffic.visitor_cache_seconds`(기본 5초, 0이면 끔) 동안 서버 메모리에 두고 같이 씁니다(최대 2,000개). 트래픽이 몰려 바쁠 때는 더 오래(기본 60초) 씁니다([트래픽이 몰릴 때](01-busy-times.md)). 그래서 비회원에게는 새 글·수정·삭제·조회수가 최대 그 시간만큼 늦게 보입니다. 로그인한 회원, 검색, 게시판 관리자는 늘 새로 읽습니다. 캐시가 빈 때 같은 화면 요청이 겹치면 하나만 읽고 나머지는 그 결과를 기다립니다(최대 5초, 읽기가 실패하거나 늦으면 각자 읽음; 다른 화면은 기다리지 않음, 설계 검토 03 R03). 사람에 관한 값은 두지 않습니다(누구에게나 같은 화면 데이터만). 조회수 세기는 캐시와 상관없이 그대로 됩니다. 서버 여러 대면 서버마다 따로 둡니다.
