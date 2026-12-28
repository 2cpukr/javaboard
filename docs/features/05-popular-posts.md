# 인기글 (Popular posts)

- V43 `boards.popular_enabled`/`popular_min_recommends`/`popular_min_views`, `popular_articles`; `domain/popular`, `service/popular`, `controller/admin/popular`.
- 게시판 대화상자("인기글", `domain/board/BoardPopular`)에서 사용 여부와 추천 수·조회 수 기준(0 = 그 기준 안 씀, 켜면 하나 이상 필요 `BoardRequest.isPopularMinimums`, 400)을 정합니다.
- 어느 기준에든 닿는 순간 등록합니다(사유 RECOMMEND 먼저, 다음 VIEW). `ArticleViews`(조회수를 쓴 뒤)와 `ArticleVoteService`가 `ArticleCountedEvent`를, 게시판 저장이 `BoardUpdatedEvent`(이미 넘은 글도 등록)를 내고, `PopularArticleSelector`가 커밋 뒤 별도 트랜잭션(`REQUIRES_NEW`)에서 처리합니다(다른 요청이 동시에 등록한 글은 두므로 읽기·추천이 실패하지 않음).
- 등록하지 않음: 공지, 비밀글, 목록 범위 OWN(1:1 문의) 게시판, 참여하지 않는 게시판. 답글은 될 수 있습니다. 나중에 비밀·공지가 된 글은 행이 남습니다.
- 관리자 "인기글"(`/admin/popular-articles`, 메뉴 `popular-articles`, 그룹 게시판): 최신순, 게시판·상태(전체·인기글·차단) 필터(`admin/stats :: boardFilterKeeping`). "삭제"는 행을 막고(`PUT /api/admin/popular-articles/{id}/block`, `blocked_at`; 행이 남아 다시 등록되지 않음, 누가 막았는지는 감사 로그), "차단 해제"는 되돌립니다(`DELETE …/block`). 감사 `POPULAR_ARTICLE_BLOCK`/`UNBLOCK`(대상 글 id, `board=<게시판 id>`).
- 글이 지워지면 함께 지우고(`ArticleDeletingEvent`), 이동하면 선정 시각·차단과 함께 새 글로 옮깁니다(`ArticleCopiedEvent.move`). 복사본은 없이 시작합니다.
- 보이는 곳: 첫 화면의 인기글 상자([사이트 화면](02-site-pages.md)의 `popular`)와 인기글 화면(`/popular`, `PopularPostsController`, 누구나, 볼 수 있는 게시판의 글만 새것부터 50개, 휴대폰의 이름 줄 "인기"가 엶). 둘 다 메모리의 `HomePopularPosts`를 씀. 스킨은 없음.
