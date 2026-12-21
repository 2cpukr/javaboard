# 게시판 권한 (Board permissions)

- ACL 대상 종류 `BOARD_GROUP`/`BOARD`(id 키, `BoardAcl`). 권한: 목록 LIST(글 목록, 게시판 메뉴, 홈 위젯; `BoardAccess.menu`), 읽기 READ(글, 댓글, 파일, 투표), 글쓰기 WRITE, 답글 REPLY, 댓글 COMMENT, 다운로드 DOWNLOAD, 관리 MANAGE(남의 글·댓글 삭제, 공지·비밀 전환, 복사·이동).
- LIST와 READ가 따로여서 비회원에게 목록만 보이고 글은 로그인해야 읽게 할 수 있습니다(403 화면이 로그인을 안내; 로그인하면 그 글로 돌아옴, 아래 "로그인 뒤 돌아오기").
- 게시판에 규칙이 없으면 그룹을 따릅니다. 새 그룹은 레벨 1 LIST/READ/DOWNLOAD, 레벨 2 WRITE/REPLY/COMMENT로 시작합니다(`BoardAcl.NEW_GROUP_GRANTS`, `AclRuleService.replace`라 `ACL_UPDATE`도 남음). 레벨은 관리자만 권한 표에서 권한마다 "레벨 n 이상"으로 고릅니다(`acl.js`; 게시판 관리자는 못 바꿈). V32가 EVERYONE을 LEVEL 1, MEMBERS를 LEVEL 2로 바꾸고 READ 규칙마다 LIST를 더했습니다.
- `BoardAccess`가 게시판을 엽니다(게시판과 그룹이 활성이 아니면 404). 보는 사람의 `BoardPermissions`(`MemberAclService.permissionsOn` 한 번)와 읽을 수 있는 게시판 메뉴(요청마다 기억, 홈 위젯은 `BoardHomeService`)를 줍니다.
- 관리자 계정의 게시판 이용: `/admin/login`으로 로그인한 관리자는 열린 모든 게시판에서 규칙과 관계없이 모든 권한을 가집니다(`BoardAccess.permissions`/`menu`). 쓰고, 답하고, 댓글을 달고, 편집기 이미지를 올리고, 자기 글을 고치고, 관리합니다(`BoardPages.userId`). 게시판 쓰기는 로그인한 계정이면 되고(`SecurityConfig`), 쪽지는 회원처럼 쓰고(최고 관리자 빼고), 마이페이지·알림·스크랩·신고는 회원만입니다. 이름은 프로필 닉네임(관리자 계정으로 만든 계정은 아이디), 프로필이 없으면 "관리자"(`MemberDisplayNames.ADMINISTRATOR`), 레벨은 최고.
