# 회원 차단 (Member blocks)

- 관리자 "회원끼리 차단"(관리자가 차단한 회원과 헷갈리지 않게 붙인 이름, 위에 "차단된 회원 보기" → `/admin/members?status=BLOCKED`, 사용자 결정 2026-12-26; 메뉴 `member-blocks`, 그룹 회원, `MemberBlockAdminPageController`, `MemberBlockAdminService`, `admin/member-blocks.html`·`admin/member-block.html`): 많이 차단당한 회원부터(차단한 회원 수, 마지막 차단 시각; `MessageBlockRepository.mostBlocked`), 이름을 누르면 그 회원이 차단당한 때와 사유. 누가 차단했는지는 보이지 않습니다(최소 정보). 보기 전용.
- 차단(회원 차단, `MessageBlockService`, 마이페이지 "차단" `/my/blocks`(차단 사유 선택 입력 200자, V75 `message_blocks.reason`, 관리자만 봄)(글·댓글도 가리므로 쪽지 창이 아니라 마이페이지에, 사용자 결정), 받은 쪽지의 "차단", 이름 메뉴의 "차단하기"): 닉네임으로, 상대에게 알리지 않고 양쪽 모두 쪽지를 보낼 수 없습니다.
  - 차단한 사람에게는 그 회원이 "차단한 회원"으로 보이고(게시판 목록·홈 최신글·검색·글·댓글, 아이콘·프로필·쪽지 쓰기 없음) 글 내용(본문·첨부·투표·스킨 값·프로필 소개·공유 설명)은 "차단한 회원의 글입니다.", 댓글은 "차단한 회원의 댓글입니다."로 가려집니다(제목은 그대로, 한 줄 게시판은 줄 내용도 가림). 이미 받은 것도 포함해 알림(웹·앱·푸시·MCP, `NotificationQueryService`)도 이름과 댓글 내용을, 사이트 전체 검색(웹·앱·MCP, `SiteSearchService`)과 AI 앱의 글 목록·읽기(MCP)도 이름과 본문 조각을 같은 말로 가립니다. 알림 자체는 그대로 옵니다.
  - 앱 API(글 목록·글 보기·댓글)도 같은 규칙으로 값만 바꿔 답합니다(`service/app/AppBoardViews`, 응답 모양은 그대로).
  - 차단 목록(공개 ID)은 `BlockedMembers`가 회원마다 메모리에 10분 두고 바뀌면 바로 버려(`MemberBlocksChangedEvent`) 화면마다 쿼리가 늘지 않습니다.
  - 모두가 같이 쓰는 캐시(홈 최신글)는 그대로 두고 그릴 때 바꿉니다(`BlockedMembersAdvice`의 `blockedKeys`, `fragments/member :: name`·`plain`).
  - 사용자 결정 2026-12-19(애플 심사 지침 1.2 대비, 예전 "차단 기능 없음" 결정을 바꿈).
  - 차단 목록과 풀기(`POST /messages/blocks/{공개ID}/delete`, 앱 `DELETE /api/v1/messages/blocks/{공개ID}`, 목록의 `key`)는 회원 공개 ID로만 가리킵니다.
  - 풀면 다시 주고받고, 이미 받은 쪽지는 그대로.
  - 차단 사용과 규칙(사이트 설정 그룹 "신고·차단", 가입 일수만 "새 회원", `BlockRules`, 검사 `BlockLimits`): `block.enabled`(기본 끔, 분쟁이 커질 때만 잠깐 켜는 용도). 끄면 새 차단만 막히고 이미 건 차단은 그대로 적용되며 풀 수 있습니다(차단 화면 탭은 차단한 회원이 있을 때만). 켜져 있으면 차단하는 사람이 가입 일수(`block.member_days`, 기본 90일), 레벨(`block.min_level`, 기본 2, 레벨 1은 늘 안 됨), 보유 포인트(`block.min_points`, 기본 0), n일에 n번(`block.period_days`·`block.period_limit`, 기본 1일 1번, 감사 로그 `MESSAGE_BLOCK`으로 셈), 최대 인원(`block.max_blocks`, 기본 10명)을 채워야 하고, 포인트 시스템이 켜져 있으면 한 명 차단에 `block.points`(기본 1,000점, 포인트 내역 "회원 차단")를 냅니다. 0이면 그 규칙을 쓰지 않습니다. 관리자(`AdministratorKeys`)와 자기 자신은 차단할 수 없습니다.
  - 규칙을 채우지 못하면 이름 메뉴의 "차단하기"와 받은 쪽지의 "차단"이 보이지 않고(`blockAllowed`, 회원마다 1분 기억, `javaboard.block.cache-ttl`), 서버도 같은 규칙으로 거부합니다(웹·앱). 차단 화면 화면은 켜진 규칙을 모두 문장으로 보여 줍니다. 풀기는 언제든 바로·무료이고, 낸 포인트와 차단 횟수는 돌려주지 않습니다. 받은 쪽지라도 예외는 없습니다(일부러 욕·쪽지를 유도할 수 있어서, 사용자 결정 2026-12-21).
  - 앱: `GET /api/v1/messages/blocks/allowed?member={공개ID}` → `{"enabled", "allowed", "cost", "rules"}`(차단 기능이 켜졌는지, 지금 차단할 수 있는지(member를 주면 관리자인지도 따짐), 한 명 차단에 빠지는 포인트, 규칙 문장), `GET /api/v1/app`의 `memberBlocks`(꺼지면 앱이 묻지 않고 차단하기를 숨김), 쪽지 보기 JSON의 `blockable`. 차단할 수 없으면 `POST /api/v1/messages/blocks`는 403, 관리자는 400.
