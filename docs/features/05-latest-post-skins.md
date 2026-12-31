# 최신글 스킨 (Latest-post skins)

- V36 `boards.latest_skin`(기본 `basic`), `service/board/skin`. 홈 화면 게시판 위젯마다 목록 스킨과 따로 고릅니다(대화상자 "최신글 스킨"; 아닌 값은 400 "최신글 스킨을 다시 고르세요.", 없어진 값은 기본).
- `LatestSkins`가 `LatestSkin` 빈을 `@Order`로 모읍니다: 기본 `basic`(제목·날짜 줄, 5개), 갤러리 `gallery`(그림 카드 2칸, 첫 화면 긴 상자(`home.rows`)에서는 PC 4칸(조각에 `wide`=true), 제목·표시, 4개). `BoardHomeService`가 위젯마다 스킨 조각과 추가 값을 주고, `index.html`이 위젯 틀(게시판 이름, 더보기)과 `~{__${widget.fragment}__}`(코드에서만)를 둡니다. 갤러리 그림은 `ArticleThumbnails`, 갤러리 목록처럼 READ가 필요합니다.
- 맨 위 최근 글(과 인기글) 상자는 게시판 위젯과 같은 모양입니다: 제목 크기·색, 줄 높이, 상자 제목 아래에만 선. 하나를 바꾸면 다른 쪽(`index.html` `postList`, `board/latest/basic.html`)도 함께 바꿉니다(`HomeScreensBrowserTest`).
- 맨 위 최근 글은 게시판마다 최신 N개를 따로 읽어 합칩니다(`ArticleQueryService.recent`, `ArticleRepository.findRecent(게시판)`): 여러 게시판을 한 쿼리로 정렬하면 PostgreSQL이 그 게시판들의 글을 모두 읽어 정렬했습니다(부하 테스트: 글 30만에서 0.1~0.5초, 새 글로 캐시가 비워질 때마다).
  "더보기"의 `/recent`는 여러 쪽이라 한 쿼리로 읽습니다: 지금은 게시판(파티션)마다 최신순 인덱스 `idx_articles_created`(V74)가 있어 PostgreSQL이 합쳐서 그 쪽까지만 읽습니다([최근 게시글과 읽은 글](05-recent-and-read-posts.md)).
- 홈 캐시(`HomeCache`, 설계 검토 03): 게시판마다 최신 글(`max(10, 최신글 스킨 글 수)`개, 쓴 시각·번호와 함께 `RecentPost`)과 위젯 스킨이 더하는 값(게시판·READ 여부마다)을 서버 메모리에 사이트 설정 `home.cache_minutes`(기본 10분, 0이면 두지 않음, 0~1440)만큼 둡니다.
  - 행은 보는 사람 없이 만들어 모두에게 같고(비밀글 표시는 목록 규칙 그대로), 그 게시판의 글 쓰기·수정·삭제·복사·이동, 공지·비밀 전환(`ArticleFlagsChangedEvent`), 게시판 설정 저장·삭제가 커밋되면 그 게시판 것만 바로 버립니다(다음 요청은 그 게시판 하나만 다시 읽음).
  - 판매자 그룹이 있는 중고장터는 그 그룹의 글을 뺀 최신 글도 함께 둡니다(`BoardPosts.general`, 다시 읽을 때 쿼리 하나 더). "일반판매"를 켠 회원에게 그것을 보입니다([중고장터](05-market-boards.md)).
  - 댓글 쓰기·삭제로는 버리지 않아서 댓글 수는 최대 그 시간만큼 늦습니다.
  - 맨 위 최근 글은 보는 사람이 목록을 볼 수 있는(LIST) 게시판들의 최신 글을 메모리에서 쓴 시각·번호 순으로 합친 것이라 권한 묶음마다 따로 읽지 않습니다.
  - `BoardHomeService`는 보이는 것만 준비합니다: 배치가 있으면 적은 게시판의 위젯만, `recent`가 없으면 최근 글은 읽지 않음.
  - 캐시가 다 찬 홈은 글·게시판 쿼리가 없고(`HomeQueriesTest`), 게시판 엔티티는 무언가 캐시에 없을 때만 한 번에 읽습니다(`LatestSkin.widgetExtras(Board, …)`는 그대로).
  - 글을 읽기 전에 세대 번호(`HomeCache.generation`, 게시판을 버릴 때마다 +1)를 받아 두고, 읽는 사이 다른 변경이 게시판을 버렸으면 읽은 것은 이번 화면에만 쓰고 두지 않습니다(지운 글·비밀로 바꾼 글이 그 시간 내내 다시 보이지 않게, docs/review 02 R06).
  - 비어 있는 게시판들은 한 번에 다시 읽습니다(`ArticleQueryService.newestPerBoard`: 게시판마다 최신 N개 쿼리 하나, 작성자는 모두 합쳐 한 번, 댓글 수는 글에 저장된 값).
  - 캐시가 빈 순간 같은 게시판을 동시에 찾는 요청은 하나만 읽고 나머지는 그 결과를 기다립니다(`HomeCache.posts(ids, generation, read)`, 게시판마다, 최대 5초, 읽기가 실패하거나 늦으면 각자 읽음; 요청은 자기가 맡은 게시판을 먼저 읽고 기다리므로 서로 물고 기다리지 않음, 설계 검토 03 R03).
  - 서버가 여러 대면 다른 서버의 변경은 그 시간 안에 반영되고, DB를 직접 고치면 시간이 지나야 보입니다.
  - 조회수·새 글 표시는 최대 그 시간만큼 늦습니다.
- `BoardSkins`와 `LatestSkins`는 `SkinRegistry`(선택 순서, 기본값, 400 검사)를 공유하고, `BoardSkinChoices`가 저장 때 둘 다 확인합니다.
