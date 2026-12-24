# 스크랩 (Scraps)

- V38 `article_scraps`, `boards.use_scrap`(게시판 대화상자 "스크랩 가능", 기본 끔). 켜진 게시판의 글에 "스크랩"/"스크랩 취소"(`#scrap`, `aria-pressed`)가 비회원(먼저 로그인)과 회원에게 보이고 관리자 계정에는 보이지 않습니다.
- `POST /boards/{code}/{id}/scrap`(READ 필요, 회원·글마다 한 번, 두 번 눌러도 무시), `POST /boards/{code}/{id}/scrap/delete`(`ArticleScrapController`, `ArticleScrapService`).
- `/my/scraps`(마이페이지 "스크랩", 첫 화면 상자에는 최근 5개): 내 글과 같은 목록(`MyBoardActivityService.list`, 최근 스크랩 순, 게시판 탭, 읽을 수 있는 열린 게시판만)과 삭제(`POST /my/scraps/{id}/delete`, 본인 것만, 같은 탭·검색·쪽으로 돌아감). 제목 검색 `?q=`(띄어 쓴 낱말이 모두 든 제목, 대소문자 무시, `%`·`_`는 글자, 50자까지; `MyBoardActivity.Filter`가 쪽 링크·삭제 뒤에도 검색어 유지): 쪽지함처럼 돋보기로 접어 두고(`fragments/search-fold`), 스크랩이 없으면 돋보기도 없습니다. 어느 탭에서 찾든 모든 게시판의 스크랩에서 찾고, 게시판 탭 자리에 "검색 결과 N건 · 전체 목록"이 나옵니다. 조회는 `repository/board/ArticleScrapSearch`: 그 회원의 스크랩 행만(`idx_article_scraps_user`) 글과 id·게시판(파티션 키)으로 이어 제목을 비교하고, 검색어가 없으면 탭 수는 스크랩 행만 셉니다. 앱 `GET /api/v1/me/scraps?q=`(응답 `q`).
- 게시판에서 끄면 새 스크랩만 막고 있던 것은 남아 지울 수 있습니다. 글을 이동하면 스크랩이 새 글을 가리키고(`ArticleCopiedEvent.move`, `ArticleScrapRepository.moveToPost`), 글이 지워지면 스크랩도 지우고(`ArticleDeletingEvent`), 완전 삭제된 회원의 것도 지웁니다(`ArticleScrapMemberCleaner`). 감사 없음.
