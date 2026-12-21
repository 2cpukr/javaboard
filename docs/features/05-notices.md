# 공지 (Notices)

- 첫 글만 공지가 됩니다(답글 불가). 게시판 MANAGE 회원은 글쓰기의 "공지" 체크나 글의 "공지로"/"공지 해제"(`POST /boards/{code}/{id}/notice`, `ARTICLE_NOTICE`). 공지 지정·해제는 수정으로 치지 않습니다(수정 시각 그대로, 일괄 갱신 `ArticleRepository.markNotice`; 관리자 화면도 같음). 글쓴이가 수정 화면에서 바꾸는 것은 수정입니다.
- 그룹·전체 공지(V68 `articles.notice_scope` GROUP·SITE·NULL, `notice_starts_at`, `notice_ends_at`, `notice_by_id`, `boards.show_global_notices`): 첫 글을 다른 게시판 목록 맨 위(그 게시판 공지 위)에 올립니다.
  - 그룹 공지(`NoticeScope.GROUP`)는 같은 게시판 그룹의 다른 게시판, 전체 공지(`SITE`)는 모든 게시판.
  - 글 화면 아래 "그룹·전체 공지로 올리기"(`details#wide-notice`) 폼에서 범위(없음·그룹·전체 라디오)와 시작·끝 일시(서비스 시간대, 시작을 비우면 바로·끝을 비우면 내릴 때까지; 시작을 나중으로 = 예약)를 정합니다(`POST /boards/{code}/{id}/global-notice`, `GlobalNoticeController`, `GlobalNoticeService`; 수정으로 치지 않음, 감사 `ARTICLE_GLOBAL_NOTICE` `board=<code>, scope=<GROUP|SITE|NONE>`).
  - 정할 수 있는 사람(`BoardAccess.noticeScopes`): 그룹 공지는 그 게시판 그룹의 MANAGE(`BOARD_GROUP` 회원 ACL, 게시판 그룹 관리자; 관리자 계정도 자기 회원 계정에 준 규칙으로, `MemberAclService.permissionsOfMember`)와 최고 관리자(`SUPER_ADMIN`), 전체 공지는 관리자 계정.
  - 전체 공지가 닿는 곳(`ManagedBoards`, 정한 사람 `notice_by_id` 기준): 최고 관리자는 모든 게시판, 다른 관리자는 그 계정이 회원 ACL로 MANAGE를 가진 게시판만(사용자 결정; `allowedKeysOfMember`, 목록 캐시를 만들 때 계산).
  - 따로 공지 게시판을 두지 않습니다(사용자 결정).
  - 관리자 화면 게시판 관리 → 공지(`admin/board-notices`)의 "전체 공지" 칸에서도 첫 글을 전체 공지로 정하거나 기간을 바꾸거나 내립니다: 버튼("전체 공지로"·"기간·해제")이 시작·끝 창(`#site-notice-dialog`, 글 화면과 같은 규칙 `InputPeriods.optional`)을 엽니다(`PUT /api/admin/boards/{id}/articles/{articleId}/siteNotice` `{"siteNotice":true|false,"startsAt","endsAt"}`, `ArticleNoticeAdminService.markSiteNotice`; `notice_by_id`는 그 관리자 계정, 감사 `BOARD_NOTICE_UPDATE` `board=<code>, scope=<SITE|NONE>`; 목록의 기간은 `ArticleRepository.wideNotices`).
  - 이 화면의 공지·전체 공지 표시는 같은 확성기 아이콘(공지는 번호 칸, 전체 공지는 제목 앞)입니다.
- 목록에는 지금 기간 안인 것만 최신순으로(`GlobalNotices.on`, `WideNotice.showsAt`·`reaches`, 모델 `globalNotices`, 조각 `fragments/board :: globalNotices`, 링크는 글이 있는 게시판). 검색 중, 그 게시판 자신의 글, 보는 사람이 목록을 볼 수 없는 게시판의 글은 빼고, 게시판 설정 "그룹·전체 공지"(라디오, 기본 허용)를 끈 게시판에는 보이지 않습니다. 목록은 서버 메모리에 10분 두고(기간은 요청마다 비교) 그 게시판의 글·댓글·설정이 바뀌거나 공지·비밀이 바뀌면 바로 다시 읽습니다(목록마다 쿼리가 늘지 않음). 앱 API 목록에는 아직 없습니다.
- 관리자는 사이트에서 같게 하거나, 게시판 관리 행의 "공지": `GET /admin/boards/{id}/notices`(`BoardNoticePageController`, `admin/board-notices.html`, `boards-ui/board-notices.js`; `ArticleQueryService.list`로 그 게시판 목록 — 공지 먼저, 같은 검색, 비활성 게시판도)와 `PUT /api/admin/boards/{id}/articles/{articleId}/notice` `{"notice":true|false}`(`BoardNoticeApiController`, `ArticleNoticeAdminService`; 메뉴 `boards`, 답글 409, 감사 `BOARD_NOTICE_UPDATE` `board=<code>, notice=<bool>`).
