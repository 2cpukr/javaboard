# API 목록

서버가 여는 API 주소와 쓰는 곳입니다. 화면(HTML)을 여는 주소는 넣지 않습니다. 보내고 받는 값은 컨트롤러의 `@Operation` 설명과 [기능 문서](FEATURES.md)에 있습니다.

주소를 더하거나 지우거나 권한을 바꾸면 이 표도 같은 작업에서 고칩니다. 표와 실제 주소가 다르면 `ApiListTest`가 틀린 줄을 알려 줍니다.

## 회원 앱

쓰는 곳: 앱([javaboard-flutter](https://github.com/2cpukr/javaboard-flutter)). 컨트롤러는 `controller/app`의 기능 폴더에 있습니다. "로그인"은 앱 로그인 토큰이 필요한 주소이고, "누구나"인 주소도 게시판 권한 같은 규칙은 웹과 같이 지킵니다.

### 로그인과 회원

| 주소 | 하는 일 | 권한 |
|---|---|---|
| `GET /api/v1/app` | 앱 시작 정보 | 누구나 |
| `POST /api/v1/auth/find-password` | 비밀번호 찾기 | 누구나 |
| `POST /api/v1/auth/find-username` | 아이디 찾기 | 누구나 |
| `POST /api/v1/auth/login` | 로그인 | 누구나 |
| `POST /api/v1/auth/logout` | 로그아웃 | 로그인 |
| `POST /api/v1/auth/refresh` | 토큰 새로 받기 | 누구나 |
| `GET /api/v1/auth/register` | 가입 화면 | 누구나 |
| `POST /api/v1/auth/register` | 회원가입 | 누구나 |
| `POST /api/v1/auth/social/exchange` | SNS 로그인 코드 교환 | 누구나 |
| `POST /api/v1/auth/social/link` | 같은 이메일 계정에 SNS 연동 | 누구나 |
| `POST /api/v1/auth/social/register` | SNS 회원가입 | 누구나 |
| `POST /api/v1/auth/social/signup` | SNS 가입 화면 | 누구나 |
| `GET /api/v1/me` | 내 정보 | 로그인 |
| `DELETE /api/v1/me` | 탈퇴 | 로그인 |
| `GET /api/v1/me/ai` | AI 앱(MCP) 화면 정보 | 로그인 |
| `PUT /api/v1/me/ai` | 내 글·댓글을 AI 앱에 보이지 않기 | 로그인 |
| `DELETE /api/v1/me/ai/apps/{id}` | AI 앱 연결 끊기 | 로그인 |
| `GET /api/v1/me/articles` | 내 글 | 로그인 |
| `GET /api/v1/me/bio` | 내 프로필 글 | 로그인 |
| `PUT /api/v1/me/bio` | 내 프로필 글 저장 | 로그인 |
| `GET /api/v1/me/boards` | 내 게시판 | 로그인 |
| `PUT /api/v1/me/boards` | 내 게시판 순서 바꾸기 | 로그인 |
| `PUT /api/v1/me/boards/{code}` | 내 게시판에 넣기 | 로그인 |
| `DELETE /api/v1/me/boards/{code}` | 내 게시판에서 빼기 | 로그인 |
| `GET /api/v1/me/menu` | 내 게시판과 고를 수 있는 것 | 로그인 |
| `PUT /api/v1/me/menu` | 내 게시판 순서 바꾸기 | 로그인 |
| `PUT /api/v1/me/menu/{key}` | 내 게시판에 넣기 | 로그인 |
| `DELETE /api/v1/me/menu/{key}` | 내 게시판에서 빼기 | 로그인 |
| `GET /api/v1/me/comments` | 내 댓글 | 로그인 |
| `PUT /api/v1/me/consents` | 선택 동의 바꾸기 | 로그인 |
| `GET /api/v1/me/devices` | 로그인한 기기 | 로그인 |
| `DELETE /api/v1/me/devices/{key}` | 기기 하나 로그아웃 | 로그인 |
| `POST /api/v1/me/email-verification` | 인증 메일 다시 보내기 | 로그인 |
| `GET /api/v1/me/icon` | 내 닉네임 아이콘 | 로그인 |
| `POST /api/v1/me/icon` | 닉네임 아이콘 올리기 | 로그인 |
| `DELETE /api/v1/me/icon` | 닉네임 아이콘 지우기 | 로그인 |
| `GET /api/v1/me/profile` | 내 정보 화면 | 로그인 |
| `PUT /api/v1/me/profile` | 내 정보 수정 | 로그인 |
| `GET /api/v1/me/reauth` | 본인 재확인 방법 | 로그인 |
| `POST /api/v1/me/reauth/email` | 확인 코드 메일 받기 | 로그인 |
| `POST /api/v1/me/reauth/email/confirm` | 확인 코드로 본인 재확인 | 로그인 |
| `POST /api/v1/me/reauth/sns` | SNS로 본인 재확인 | 로그인 |
| `GET /api/v1/me/reports` | 내 신고 내역 | 로그인 |
| `GET /api/v1/me/scraps` | 스크랩 목록 | 로그인 |
| `DELETE /api/v1/me/scraps/{scrapId}` | 스크랩 지우기 | 로그인 |
| `GET /api/v1/me/sign-ins` | 내 로그인 기록 | 로그인 |
| `POST /api/v1/me/sign-ins/end-others` | 다른 기기 모두 로그아웃 | 로그인 |
| `GET /api/v1/me/signature` | 내 서명 | 로그인 |
| `PUT /api/v1/me/signature` | 내 서명 저장 | 로그인 |
| `GET /api/v1/me/social` | SNS 연동 상태 | 로그인 |
| `DELETE /api/v1/me/social/{provider}` | SNS 연동 해제 | 로그인 |
| `POST /api/v1/me/social/{provider}/link` | SNS 연동 시작 | 로그인 |
| `GET /api/v1/me/unread` | 안 읽은 알림·쪽지 수 | 로그인 |
| `PUT /api/v1/me/username` | 아이디 바꾸기 | 로그인 |
| `GET /api/v1/members/{publicId}/profile` | 회원 프로필 보기 | 누구나 |

### 게시판과 글

| 주소 | 하는 일 | 권한 |
|---|---|---|
| `GET /api/v1/boards` | 게시판 목록 | 누구나 |
| `GET /api/v1/boards/{code}` | 게시판 정보 | 누구나 |
| `GET /api/v1/boards/{code}/articles` | 글 목록 | 누구나 |
| `POST /api/v1/boards/{code}/articles` | 글쓰기 | 로그인 |
| `GET /api/v1/boards/{code}/articles/{id}` | 글 보기 | 누구나 |
| `PUT /api/v1/boards/{code}/articles/{id}` | 글 수정 | 로그인 |
| `DELETE /api/v1/boards/{code}/articles/{id}` | 글 삭제 | 로그인 |
| `POST /api/v1/boards/{code}/articles/{id}/answer` | 질문답변: 답변 채택 | 로그인 |
| `POST /api/v1/boards/{code}/articles/{id}/close` | 구인: 공고 마감 | 로그인 |
| `POST /api/v1/boards/{code}/articles/{id}/not-ad` | AI가 닫은 내 글: 광고가 아닙니다 | 로그인 |
| `GET /api/v1/boards/{code}/articles/{id}/comments` | 댓글 목록 | 누구나 |
| `POST /api/v1/boards/{code}/articles/{id}/comments` | 댓글 쓰기 | 로그인 |
| `PUT /api/v1/boards/{code}/articles/{id}/comments/{commentId}` | 댓글 수정 | 로그인 |
| `DELETE /api/v1/boards/{code}/articles/{id}/comments/{commentId}` | 댓글 삭제 | 로그인 |
| `GET /api/v1/boards/{code}/articles/{id}/comments/{commentId}/report` | 댓글 신고 화면 정보 | 로그인 |
| `POST /api/v1/boards/{code}/articles/{id}/comments/{commentId}/report` | 댓글 신고 | 로그인 |
| `POST /api/v1/boards/{code}/articles/{id}/comments/{commentId}/not-ad` | AI가 닫은 내 댓글: 광고가 아닙니다 | 로그인 |
| `PUT /api/v1/boards/{code}/articles/{id}/giveaway` | 추첨 수정 | 로그인 |
| `POST /api/v1/boards/{code}/articles/{id}/giveaway/apply` | 추첨 신청 | 로그인 |
| `POST /api/v1/boards/{code}/articles/{id}/giveaway/cancel` | 추첨 취소 | 로그인 |
| `GET /api/v1/boards/{code}/articles/{id}/giveaway/form` | 추첨 수정 값 | 로그인 |
| `POST /api/v1/boards/{code}/articles/{id}/giveaway/withdraw` | 추첨 신청 취소 | 로그인 |
| `PUT /api/v1/boards/{code}/articles/{id}/market-status` | 중고장터: 거래 상태 바꾸기 | 로그인 |
| `GET /api/v1/boards/{code}/articles/{id}/seller-counts` | 중고장터: 판매자의 판매 기록 | 누구나 |
| `PUT /api/v1/boards/{code}/articles/{id}/poll` | 투표 수정 | 로그인 |
| `DELETE /api/v1/boards/{code}/articles/{id}/poll` | 투표 삭제 | 로그인 |
| `POST /api/v1/boards/{code}/articles/{id}/poll/close` | 투표 마감 | 로그인 |
| `GET /api/v1/boards/{code}/articles/{id}/poll/form` | 투표 수정 값 | 로그인 |
| `POST /api/v1/boards/{code}/articles/{id}/poll/vote` | 투표하기 | 로그인 |
| `GET /api/v1/boards/{code}/articles/{id}/relist` | 중고장터: 끌어 올리기 안내 | 로그인 |
| `POST /api/v1/boards/{code}/articles/{id}/relist` | 중고장터: 끌어 올리기 | 로그인 |
| `POST /api/v1/boards/{code}/articles/{id}/replies` | 답글 쓰기 | 로그인 |
| `GET /api/v1/boards/{code}/articles/{id}/report` | 글 신고 화면 정보 | 로그인 |
| `POST /api/v1/boards/{code}/articles/{id}/report` | 글 신고 | 로그인 |
| `PUT /api/v1/boards/{code}/articles/{id}/scrap` | 스크랩 | 로그인 |
| `DELETE /api/v1/boards/{code}/articles/{id}/scrap` | 스크랩 취소 | 로그인 |
| `PUT /api/v1/boards/{code}/articles/{id}/secret` | 내 글 비밀글로 바꾸기·해제 | 로그인 |
| `PUT /api/v1/boards/{code}/articles/{id}/comments-closed` | 댓글 닫기 | 로그인 |
| `DELETE /api/v1/boards/{code}/articles/{id}/comments-closed` | 댓글 열기 | 로그인 |
| `GET /api/v1/boards/{code}/articles/{id}/link-detail` | 해외 링크의 요약을 펼칠 때 이어지는 자세한 줄 | 누구나 |
| `DELETE /api/v1/boards/{code}/articles/{id}/link-summary` | 내 글의 링크 AI 요약 지우기 | 로그인 |
| `PUT /api/v1/boards/{code}/articles/{id}/vote` | 추천·비추천 정하기 | 로그인 |
| `DELETE /api/v1/boards/{code}/articles/{id}/vote` | 추천·비추천 취소 | 로그인 |
| `PUT /api/v1/boards/{code}/list-choice` | 중고장터: 목록의 체크 버튼 기억 | 로그인 |
| `GET /api/v1/boards/{code}/contact` | 상담 문의 폼 정보 | 로그인 |
| `POST /api/v1/boards/{code}/contact` | 상담 문의 보내기 | 로그인 |
| `GET /api/v1/boards/{code}/editor` | 편집기 값 | 로그인 |
| `GET /api/v1/boards/{code}/giveaway/limits` | 추첨 넣기의 한도 | 로그인 |
| `POST /api/v1/boards/{code}/images` | 편집기 본문 이미지 올리기 | 로그인 |
| `GET /api/v1/boards/{code}/images/{imageId}` | 본문 이미지 받기 | 누구나 |
| `POST /api/v1/boards/{code}/lines` | 한줄 게시판: 한 줄 쓰기 | 로그인 |
| `PUT /api/v1/boards/{code}/lines/{id}` | 한줄 게시판: 내 줄 고치기 | 로그인 |
| `GET /api/v1/boards/{code}/post-cost` | 글을 쓰면 무엇이 나가는지(포인트 말고 다른 것으로도 낼 수 있을 때) | 로그인 |
| `GET /api/v1/boards/{code}/post-wait` | 아직 글을 쓸 수 없는지(작성 제한, 모자란 포인트) | 로그인 |
| `GET /api/v1/boards/{code}/{id}/comment-images/{imageId}` | 댓글 사진 받기 | 누구나 |
| `GET /api/v1/boards/{code}/{id}/files/{fileId}` | 첨부 파일 받기 | 누구나 |
| `GET /api/v1/boards/{code}/{id}/files/{fileId}/image` | 첨부 사진 보기 | 누구나 |
| `GET /api/v1/boards/{code}/{id}/files/{fileId}/original` | 첨부 사진 원본 | 누구나 |
| `GET /api/v1/editor/video` | 틱톡 주소의 영상 번호 | 로그인 |

### 쪽지

| 주소 | 하는 일 | 권한 |
|---|---|---|
| `GET /api/v1/messages` | 쪽지함 | 로그인 |
| `POST /api/v1/messages` | 쪽지 보내기 | 로그인 |
| `GET /api/v1/messages/blocks` | 쪽지 차단 목록 | 로그인 |
| `POST /api/v1/messages/blocks` | 쪽지 차단 | 로그인 |
| `GET /api/v1/messages/blocks/allowed` | 지금 차단할 수 있는지 | 로그인 |
| `DELETE /api/v1/messages/blocks/{member}` | 쪽지 차단 풀기 | 로그인 |
| `GET /api/v1/messages/compose` | 쪽지 쓰기 화면 값 | 로그인 |
| `POST /api/v1/messages/delete` | 쪽지 여러 개 지우기 | 로그인 |
| `POST /api/v1/messages/keep` | 쪽지 보관·보관 해제 | 로그인 |
| `GET /api/v1/messages/recipients/check` | 받는 사람 확인 | 로그인 |
| `GET /api/v1/messages/unread-count` | 안 읽은 쪽지 수 | 로그인 |
| `GET /api/v1/messages/{id}` | 쪽지 읽기 | 로그인 |
| `DELETE /api/v1/messages/{id}` | 쪽지 지우기 | 로그인 |
| `GET /api/v1/messages/{id}/photos/{photoId}` | 쪽지 사진 받기 | 로그인 |
| `GET /api/v1/messages/{id}/report` | 쪽지 신고 화면 정보 | 로그인 |
| `POST /api/v1/messages/{id}/report` | 쪽지 신고 | 로그인 |

### 알림

| 주소 | 하는 일 | 권한 |
|---|---|---|
| `GET /api/v1/me/push` | 푸시 상태 | 로그인 |
| `PUT /api/v1/me/push` | 푸시 켜기·끄기 | 로그인 |
| `GET /api/v1/me/push/groups` | 알려 줄 알림 종류 | 로그인 |
| `PUT /api/v1/me/push/groups/{id}` | 알림 종류 하나 켜기·끄기 | 로그인 |
| `PUT /api/v1/me/push/token` | 이 기기의 푸시 토큰 등록 | 로그인 |
| `GET /api/v1/notifications` | 알림 목록 | 로그인 |
| `DELETE /api/v1/notifications` | 알림 모두 지우기 | 로그인 |
| `POST /api/v1/notifications/read-all` | 모두 읽음 | 로그인 |
| `GET /api/v1/notifications/unread-count` | 안 읽은 알림 수 | 로그인 |
| `DELETE /api/v1/notifications/{id}` | 알림 지우기 | 로그인 |
| `POST /api/v1/notifications/{id}/open` | 알림 열기 | 로그인 |

### 포인트

| 주소 | 하는 일 | 권한 |
|---|---|---|
| `GET /api/v1/me/points` | 내 포인트 | 로그인 |
| `GET /api/v1/me/points/gift` | 포인트 선물 규칙 | 로그인 |
| `POST /api/v1/me/points/gift` | 포인트 선물하기 | 로그인 |
| `GET /api/v1/points/policy` | 포인트 정책 | 누구나 |

### 첫 화면과 그 밖

| 주소 | 하는 일 | 권한 |
|---|---|---|
| `GET /api/v1/attendance` | 출석체크 화면 | 누구나 |
| `POST /api/v1/attendance` | 출석하기 | 로그인 |
| `DELETE /api/v1/attendance/{id}` | 내 덕담 지우기 | 로그인 |
| `GET /api/v1/banners` | 배너 | 누구나 |
| `GET /api/v1/games` | 미니 게임 목록 | 누구나 |
| `GET /api/v1/games/snail` | 달팽이 경주 규칙 | 누구나 |
| `GET /api/v1/games/vote` | A vs B | 누구나 |
| `POST /api/v1/games/vote` | A vs B 고르기 | 로그인 |
| `POST /api/v1/games/vote/candidates` | A vs B 올리기 | 로그인 |
| `PUT /api/v1/games/vote/candidates/{id}` | 내 vs 고치기 | 로그인 |
| `DELETE /api/v1/games/vote/candidates/{id}` | 내 vs 지우기 | 로그인 |
| `POST /api/v1/games/vote/candidates/{id}/recommend` | vs 추천 | 로그인 |
| `POST /api/v1/games/vote/candidates/{id}/report` | vs 신고 | 로그인 |
| `GET /api/v1/games/vote/photos/{id}` | vs의 사진 | 누구나 |
| `GET /api/v1/games/{game}/ranking` | 게임 순위 | 로그인 |
| `POST /api/v1/games/snail` | 달팽이 경주 하기 | 로그인 |
| `GET /api/v1/home` | 첫 화면 | 누구나 |
| `GET /api/v1/popups` | 팝업 | 누구나 |
| `GET /api/v1/rankings` | 회원순위 | 로그인 |
| `GET /api/v1/recent` | 최근 게시글 | 누구나 |
| `GET /api/v1/search` | 통합 검색 | 누구나 |
| `GET /api/v1/search/popular` | 인기 검색어 | 누구나 |

## 관리자 화면

쓰는 곳: 웹의 관리자 화면. 관리자로 로그인하고 제목에 적은 메뉴의 권한이 있어야 합니다. `GET`은 보기 권한, 나머지는 관리 권한입니다. 최고 관리자는 모든 메뉴를 씁니다.

### AI 연결 (MCP) (`mcp`)

| 주소 | 하는 일 |
|---|---|
| `PUT /api/admin/mcp/boards` | AI 앱에 열 게시판 저장 |
| `PUT /api/admin/mcp/settings` | 켜고 끄기, 한 번에 주는 양, AI 앱 저장(최고 관리자만, 한도를 뺀 `mcp.*`, `{"키":"값"}`) |
| `POST /api/admin/mcp/calls/{id}/personal` | 가린 개인정보 보기 |
| `DELETE /api/admin/mcp/connections/{id}` | AI 앱 연결 끊기 |
| `POST /api/admin/mcp/connections/{id}/personal` | 가린 개인정보 보기 |
| `POST /api/admin/mcp/written/delete` | 고른 AI 글·댓글 지우기 |
| `POST /api/admin/mcp/written/delete-found` | 찾은 AI 글·댓글 모두 지우기 |
| `POST /api/admin/mcp/written/{type}/{id}/personal` | 가린 개인정보 보기 |

### DB 파티션 (`partitions`, 최고 관리자만)

| 주소 | 하는 일 |
|---|---|
| `DELETE /api/admin/partitions/{table}/{month}` | 월별 파티션 삭제 |

### IP 차단 (`ip-blocks`)

| 주소 | 하는 일 |
|---|---|
| `POST /api/admin/ip-blocks` | IP 차단 등록 |
| `PUT /api/admin/ip-blocks/protected` | 차단하면 안 되는 IP 저장 |
| `PUT /api/admin/ip-blocks/reasons` | 고를 차단 사유 저장 |
| `POST /api/admin/ip-blocks/recorded` | 기록의 IP 차단 |
| `PUT /api/admin/ip-blocks/{id}` | IP 차단 수정 |
| `DELETE /api/admin/ip-blocks/{id}` | IP 차단 삭제 |

### 게시판 감사 로그 (`board-audit-logs`)

| 주소 | 하는 일 |
|---|---|
| `GET /api/admin/board-audit-logs/{id}/details` | 바뀐 내용 자세히 |
| `POST /api/admin/board-audit-logs/{id}/personal` | 가린 개인정보 보기 |

### 게시판 관리 (`boards`)

| 주소 | 하는 일 |
|---|---|
| `POST /api/admin/boards` | 게시판 등록 |
| `PUT /api/admin/boards/{id}` | 게시판 수정 |
| `DELETE /api/admin/boards/{id}` | 게시판 삭제 |
| `PUT /api/admin/boards/{id}/articles/{articleId}/notice` | 게시글 공지 지정·해제 |
| `PUT /api/admin/boards/{id}/articles/{articleId}/secret` | 게시글 비밀글 지정·해제 |
| `PUT /api/admin/boards/{id}/articles/{articleId}/siteNotice` | 게시글 전체 공지 지정·해제 |
| `GET /api/admin/boards/{id}/points` | 게시판 포인트 조회 |
| `PUT /api/admin/boards/{id}/points` | 게시판 포인트 저장 |
| `GET /api/admin/boards/{id}/skin-options` | 게시판 스킨 설정 조회 |
| `PUT /api/admin/boards/{id}/skin-options` | 게시판 스킨 설정 저장 |
| `GET /api/admin/boards/{id}/write-texts` | 게시판 글쓰기 양식·안내문 조회 |
| `PUT /api/admin/boards/{id}/write-texts` | 게시판 글쓰기 양식·안내문 저장 |

### 게시판 그룹 (`board-groups`)

| 주소 | 하는 일 |
|---|---|
| `POST /api/admin/board-groups` | 게시판 그룹 등록 |
| `PATCH /api/admin/board-groups/boards/{id}/place` | 그룹 안 게시판 순서 바꾸기 |
| `PUT /api/admin/board-groups/{id}` | 게시판 그룹 수정 |
| `DELETE /api/admin/board-groups/{id}` | 게시판 그룹 삭제 |
| `PATCH /api/admin/board-groups/{id}/place` | 게시판 그룹 순서 바꾸기 |

### 관리자 감사 로그 (`audit-logs`)

| 주소 | 하는 일 |
|---|---|
| `GET /api/admin/audit-logs/{id}/details` | 바뀐 내용 자세히 |

### 관리자 관리 (`users`)

| 주소 | 하는 일 |
|---|---|
| `POST /api/admin/users` | 신규 관리자 등록 |
| `POST /api/admin/users/appoint` | 회원을 관리자로 지정 |
| `GET /api/admin/users/appoint/check` | 지정할 회원 확인 |
| `PUT /api/admin/users/{id}` | 관리자 정보 수정 |
| `DELETE /api/admin/users/{id}` | 관리자 삭제 |
| `DELETE /api/admin/users/{id}/otp` | 관리자 OTP 초기화 |
| `PUT /api/admin/users/{id}/standing` | 관리자 역할·활성 바꾸기 |

### 금지어 (`word-filter`)

| 주소 | 하는 일 |
|---|---|
| `PUT /api/admin/word-filter` | 금지어 목록 수정 |
| `GET /api/admin/word-filter/scan` | 금지어 찾기 진행·결과 |
| `POST /api/admin/word-filter/scan` | 저장된 글·댓글·닉네임에서 입력한 단어 찾기 시작 |

### 긴급 알림 (`emergency-alerts`, 최고 관리자만)

| 주소 | 하는 일 |
|---|---|
| `POST /api/admin/emergency-alerts/recipients` | 받는 사람 등록 |
| `PUT /api/admin/emergency-alerts/recipients/{id}` | 받는 사람 수정 |
| `DELETE /api/admin/emergency-alerts/recipients/{id}` | 받는 사람 삭제 |
| `POST /api/admin/emergency-alerts/recipients/{id}/test` | 시험 발송 |
| `PUT /api/admin/emergency-alerts/settings` | 알리는 기준 저장(그 화면의 설정 `alert.*`, `{"키":"값"}`) |

### 다운로드 기록 (`attachment-downloads`)

| 주소 | 하는 일 |
|---|---|
| `POST /api/admin/attachment-downloads/{id}/personal` | 가린 개인정보 보기 |

### 마케팅·공지 발송 (`marketing`)

| 주소 | 하는 일 |
|---|---|
| `POST /api/admin/marketing` | 발송 예약 |
| `POST /api/admin/marketing/consent-notice/preview` | 마케팅 동의 2년 안내 미리보기 |
| `GET /api/admin/marketing/recipients` | 받을 회원 수 |
| `GET /api/admin/marketing/settings` | 발송 설정 |
| `PUT /api/admin/marketing/settings` | 발송 설정 저장 |
| `DELETE /api/admin/marketing/{id}` | 발송 삭제 |
| `POST /api/admin/marketing/{id}/cancel` | 발송 취소 |
| `POST /api/admin/marketing/{id}/recall` | 발송 회수 |
| `POST /api/admin/marketing/{id}/stop` | 발송 중지 |

### 메뉴 관리 (`menus`, 최고 관리자만)

| 주소 | 하는 일 |
|---|---|
| `POST /api/admin/menus/groups` | 그룹 만들기 |
| `PATCH /api/admin/menus/groups/{id}` | 그룹 이름 변경 또는 이동 |
| `DELETE /api/admin/menus/groups/{id}` | 그룹 삭제 |
| `POST /api/admin/menus/reset` | 처음 배치로 |
| `PUT /api/admin/menus/{key}/hidden` | 메뉴 숨기기·다시 보이기 |
| `PATCH /api/admin/menus/{key}/place` | 위치 변경 |

### 대시보드 (`dashboard`)

| 주소 | 하는 일 |
|---|---|
| `PUT /api/admin/menu-pins/{groupId}` | 왼쪽 메뉴 그룹 늘 펼치기·그만두기 |

### AI 설정 (`ai`, 최고 관리자만)

| 주소 | 하는 일 |
|---|---|
| `PUT /api/admin/ai/choice` | 먼저 쓸 모델과 대신 쓸 모델 저장 |
| `PUT /api/admin/ai/prices` | 모델별 단가 저장 |
| `POST /api/admin/ai/models` | 모델 더하기(한 번 불러 답하는 것만) |
| `DELETE /api/admin/ai/models` | 쓰지 않는 모델(`?id=`)을 목록에서 빼기 |

### AI 링크 요약 (`link-summary`, 최고 관리자만)

| 주소 | 하는 일 |
|---|---|
| `PUT /api/admin/link-summary/settings` | 켜기, 해외 링크의 자세히 보기, 하루 한도, 요약하지 않을 사이트, 다시 읽는 때, 오늘의 링크를 보일 자리 저장 |
| `PUT /api/admin/link-summary/prompts/{ai}` | 그 AI의 프롬프트(요약, 자세히 보기) 저장 |
| `POST /api/admin/link-summary/try` | 링크 하나를 키가 있는 AI마다 요약해 보기(해외 링크면 자세히 보기도) |

### AI 광고 글 찾기 (`ad-check`, 최고 관리자만)

| 주소 | 하는 일 |
|---|---|
| `PUT /api/admin/ad-check/settings` | 댓글도 보기, 사진도 보기, 하루 한도, 신고 관리에 올릴 점수, 비밀글로 바꿀 점수, 글쓰기 정지 저장 |
| `PUT /api/admin/ad-check/prompts/{ai}` | 그 AI의 광고로 보는 기준 저장 |
| `POST /api/admin/ad-check/try` | 붙여 넣은 글을 키가 있는 AI마다 물어보기 |

### AI 답 보기 (`ai-answers`, 최고 관리자만)

| 주소 | 하는 일 |
|---|---|
| `PUT /api/admin/ai-answers/boards` | 게시판마다 볼 사람(`OFF`, `ADMINS`, `MEMBERS`) 저장 |
| `PUT /api/admin/ai-answers/settings` | 하루 한도와 AI마다의 프롬프트 저장(그 화면의 설정 `ai_answer.*`, `{"키":"값"}`) |
| `POST /api/admin/ai-answers/rebuild` | 글의 벡터를 지우고 처음부터 다시 만들기 |
| `POST /api/admin/ai-answers/try` | 고른 게시판에서 찾아 답해 보기 |

### 메일 설정 (`mail`, 최고 관리자만)

| 주소 | 하는 일 |
|---|---|
| `PUT /api/admin/mail/server` | 쓸 메일 서비스와 하루 한도, 다른 메일 서버, 보내는 주소 저장 |
| `PUT /api/admin/mail/templates/{id}` | 회원 안내 메일 저장 |
| `POST /api/admin/mail/templates/{id}/preview` | 메일 미리보기 |
| `POST /api/admin/mail/templates/{id}/test` | 미리보기 메일 보내기 |
| `POST /api/admin/mail/test` | 테스트 메일 보내기 |
| `PUT /api/admin/mail/verification` | 가입 이메일 인증·양식 저장 |

### 이용 제한 (`restrictions`, 최고 관리자만)

| 주소 | 하는 일 |
|---|---|
| `PUT /api/admin/restrictions` | 이용 제한 저장 |

### 메일 요청 기록 (`mail-requests`)

| 주소 | 하는 일 |
|---|---|
| `POST /api/admin/mail-requests/{id}/personal` | 가린 개인정보 보기 |

### 미니 게임 (`minigames`)

| 주소 | 하는 일 |
|---|---|
| `PUT /api/admin/minigames/{game}` | 미니 게임 설정 저장 |
| `GET /api/admin/minigames/{game}/nickname` | 닉네임 확인 |
| `POST /api/admin/minigames/vote/questions` | 질문 추가(사진 포함, multipart) |
| `POST /api/admin/minigames/vote/questions/{id}` | 질문의 글자와 사진 고치기(multipart) |
| `GET /api/admin/minigames/vote/questions/photos/{photoId}` | 질문의 사진 |
| `DELETE /api/admin/minigames/vote/questions/{id}` | 질문 삭제 |
| `POST /api/admin/minigames/vote/questions/{id}/again` | 이미 쓴 질문 다시 넣기 |
| `POST /api/admin/minigames/vote/questions/{id}/move` | 질문 순서 바꾸기 |

### 방문자 통계 (`visit-stats`)

| 주소 | 하는 일 |
|---|---|
| `PUT /api/admin/visit-stats/sidebar` | 사이드바 방문자 수 표시 저장 |

### 구글 애널리틱스 (`google-analytics`)

| 주소 | 하는 일 |
|---|---|
| `DELETE /api/admin/google-analytics/connection` | 구글 계정 연결 끊기(구글에도 알림) |
| `POST /api/admin/google-analytics/connection` | 구글 계정 연결 시작, 답은 갈 구글 주소 |
| `PUT /api/admin/google-analytics/property` | 볼 속성을 구글에 확인하고 저장 |

### 배너 관리 (`banners`)

| 주소 | 하는 일 |
|---|---|
| `POST /api/admin/banners` | 배너 등록 |
| `POST /api/admin/banners/images` | 배너 이미지 올리기 |
| `PUT /api/admin/banners/settings` | 배너 통계 반영 주기 저장 |
| `PUT /api/admin/banners/{id}` | 배너 수정 |
| `DELETE /api/admin/banners/{id}` | 배너 삭제 |
| `PUT /api/admin/banners/{id}/on` | 배너 켜고 끄기 |

### 배너 그룹 (`banner-groups`)

| 주소 | 하는 일 |
|---|---|
| `GET /api/admin/banner-groups/{id}/banners` | 배너 그룹 미리보기 |
| `POST /api/admin/banner-groups` | 배너 그룹 등록 |
| `PUT /api/admin/banner-groups/{id}` | 배너 그룹 수정 |
| `DELETE /api/admin/banner-groups/{id}` | 배너 그룹 삭제 |
| `PUT /api/admin/banner-groups/{id}/on` | 배너 그룹 켜고 끄기 |
| `PUT /api/admin/banner-groups/{id}/slots/{place}` | 배너 그룹에 위치 더하기 |

### 배너 위치 관리 (`banner-slots`)

| 주소 | 하는 일 |
|---|---|
| `PUT /api/admin/banner-slots/blocked-notice` | 애드센스가 막힌 자리의 부탁 문구 저장 |
| `PUT /api/admin/banner-slots/{slot}/hover` | 배너 위치의 마우스 효과 고르기 |
| `PUT /api/admin/banner-slots/{slot}/on` | 배너 위치 켜고 끄기 |
| `PUT /api/admin/banner-slots/{slot}/turns` | 배너 위치에 배너가 여러 개일 때 보이는 방법 고르기 |

### 보안 로그 (`security-logs`)

| 주소 | 하는 일 |
|---|---|
| `GET /api/admin/security-logs/{id}/details` | 바뀐 내용 자세히 |
| `POST /api/admin/security-logs/{id}/personal` | 가린 개인정보 보기 |

### 봇 차단 (`bot-block`)

| 주소 | 하는 일 |
|---|---|
| `PUT /api/admin/bot-block` | 봇 차단 설정 저장 |
| `PUT /api/admin/bot-block/turnstile` | Cloudflare Turnstile 설정 저장 |

### 모음 (`site-collections`)

| 주소 | 하는 일 |
|---|---|
| `POST /admin/site-collections/desk/footer/images` | 모음 아래쪽 이미지 올리기 |
| `POST /api/admin/site-collections/managers` | 모음 관리자 넣기 |
| `DELETE /api/admin/site-collections/managers/{userId}` | 모음 관리자 빼기 |

### 설정 파일 (`settings-file`, 최고 관리자만)

| 주소 | 하는 일 |
|---|---|
| `GET /api/admin/settings-file` | 고른 것을 설정 파일로 내려받기 |
| `PUT /api/admin/settings-file` | 설정 파일 적용 |
| `POST /api/admin/settings-file/compare` | 설정 파일을 지금 사이트와 비교 |

### 사이트 설정 (`settings`)

| 주소 | 하는 일 |
|---|---|
| `GET /api/admin/settings` | 사이트 설정 전체 조회 |
| `PUT /api/admin/settings` | 사이트 설정 수정 또는 등록 |
| `POST /api/admin/settings/groups` | 그룹 만들기 |
| `PATCH /api/admin/settings/groups/{id}` | 그룹 이름 변경 또는 이동 |
| `DELETE /api/admin/settings/groups/{id}` | 그룹 삭제 |
| `POST /api/admin/settings/share-picture` | 공유 그림 올리기 |
| `POST /api/admin/settings/site-icon` | 사이트 아이콘 올리기 |
| `PUT /api/admin/settings/values` | 여러 설정 한 번에 저장 |
| `GET /api/admin/settings/warnings` | 설정 값 경고 조회 |
| `PATCH /api/admin/settings/{key}/place` | 위치 변경 |

### 차단 알림 (`block-alerts`)

| 주소 | 하는 일 |
|---|---|
| `POST /api/admin/block-alerts/{id}/confirm` | 차단 알림 확인 |

### 스로틀링 (`rate-limits`)

| 주소 | 하는 일 |
|---|---|
| `POST /api/admin/rate-limits/{id}/personal` | 가린 개인정보 보기 |

### 시스템 알림 (`system-alerts`)

| 주소 | 하는 일 |
|---|---|
| `POST /api/admin/system-alerts/{id}/confirm` | 시스템 알림 확인 |

### 신고 관리 (`reports`)

| 주소 | 하는 일 |
|---|---|
| `PUT /api/admin/reports/reasons` | 신고 항목 수정 |
| `PUT /api/admin/reports/{id}/closed` | 신고된 것을 비밀로 닫기, 다시 열기 |
| `PUT /api/admin/reports/{id}/false` | 허위신고 표시 |
| `POST /api/admin/reports/{id}/personal` | 신고된 글을 쓴 IP 보기(감사 로그) |
| `PUT /api/admin/reports/{id}/status` | 신고 처리 상태 변경 |

### 약관·방침 (`policies`)

| 주소 | 하는 일 |
|---|---|
| `PUT /api/admin/policies/marketing/channels` | 마케팅 정보를 받을 방법 고르기 |
| `PUT /api/admin/policies/{id}` | 약관·방침 초안 저장 |
| `PUT /api/admin/policies/{id}/enabled` | 선택 동의 사용 여부 변경 |
| `GET /api/admin/policies/{id}/official` | 약관·방침 지금 공식본 조회 |
| `POST /api/admin/policies/{id}/publish` | 약관·방침 게시 |
| `DELETE /api/admin/policies/{id}/scheduled` | 약관·방침 예약 게시 취소 |
| `POST /api/admin/policies/{id}/typo` | 약관·방침 오타 수정 |
| `GET /api/admin/policies/{id}/versions/{versionId}` | 약관·방침 버전 본문 조회 |
| `DELETE /api/admin/policies/{id}/versions/{versionId}` | 약관·방침 이전 버전 삭제 |

### 공격 시도 (`attack-logs`)

| 주소 | 하는 일 |
|---|---|
| `POST /api/admin/attack-logs/{id}/personal` | 공격 시도의 개인정보 보기 |

### 오류 기록 (`error-logs`)

| 주소 | 하는 일 |
|---|---|
| `POST /api/admin/error-logs/not-found/{id}/personal` | 없는 주소·권한 없음 기록의 개인정보 보기 |
| `POST /api/admin/error-logs/{id}/personal` | 서버 오류의 개인정보 보기 |
| `GET /api/admin/error-logs/{id}/stack-trace` | 스택 트레이스 |

### 웹편집기 (`editor`)

| 주소 | 하는 일 |
|---|---|
| `PUT /api/admin/editor` | 웹편집기 허용 기능 저장 |
| `PUT /api/admin/editor/phone-tools` | 휴대폰에 먼저 보일 편집기 단추 저장 |

### 이메일 도메인 차단 (`email-domain-blocks`)

| 주소 | 하는 일 |
|---|---|
| `GET /api/admin/email-domain-blocks/members` | 도메인을 쓰는 회원 수 |
| `POST /api/admin/email-domain-blocks` | 이메일 도메인 차단 등록 |
| `PUT /api/admin/email-domain-blocks/{id}` | 이메일 도메인 차단 수정 |
| `DELETE /api/admin/email-domain-blocks/{id}` | 이메일 도메인 차단 삭제 |

### 인기글 (`popular-articles`)

| 주소 | 하는 일 |
|---|---|
| `PUT /api/admin/popular-articles/{id}/block` | 인기글 삭제(차단) |
| `DELETE /api/admin/popular-articles/{id}/block` | 인기글 차단 해제 |

### 출석체크 (`attendance`)

| 주소 | 하는 일 |
|---|---|
| `PUT /api/admin/attendance/settings` | 출석체크 설정 저장(`attendance.*`, `{"키":"값"}`) |

### 탈퇴 회원 (`withdrawn-members`)

| 주소 | 하는 일 |
|---|---|
| `POST /api/admin/withdrawn-members/{id}/info` | 탈퇴 회원 정보 조회 |
| `POST /api/admin/withdrawn-members/{id}/purge` | 탈퇴 회원 완전 삭제 |
| `POST /api/admin/withdrawn-members/{id}/restore` | 탈퇴 회원 복구 |

### 로고 관리 (`site-logos`)

| 주소 | 하는 일 |
|---|---|
| `POST /api/admin/site-logos` | 로고 등록 |
| `POST /api/admin/site-logos/images` | 로고 그림 올리기 |
| `PUT /api/admin/site-logos/{id}` | 로고 수정 |
| `DELETE /api/admin/site-logos/{id}` | 로고 삭제 |
| `PUT /api/admin/site-logos/{id}/on` | 로고 켜고 끄기 |
| `PUT /api/admin/site-logos/own` | 기본 로고 수정 |

### 명절 장식 (`site-decorations`)

| 주소 | 하는 일 |
|---|---|
| `POST /api/admin/site-decorations` | 장식 등록 |
| `POST /api/admin/site-decorations/images/{place}` | 장식 그림 올리기 |
| `PUT /api/admin/site-decorations/{id}` | 장식 수정 |
| `DELETE /api/admin/site-decorations/{id}` | 장식 삭제 |
| `PUT /api/admin/site-decorations/{id}/on` | 장식 켜고 끄기 |

### 팝업 관리 (`popups`)

| 주소 | 하는 일 |
|---|---|
| `POST /admin/popup-images` | 팝업 본문 이미지 올리기 |
| `GET /admin/popup-images/{id}` | 팝업 본문 이미지 보기 |
| `POST /api/admin/popups` | 팝업 등록 |
| `POST /api/admin/popups/backgrounds` | 팝업 배경 이미지 올리기 |
| `POST /api/admin/popups/draft` | 저장하기 전 팝업 그리기 |
| `PUT /api/admin/popups/{id}` | 팝업 수정 |
| `DELETE /api/admin/popups/{id}` | 팝업 삭제 |
| `PUT /api/admin/popups/{id}/on` | 팝업 켜고 끄기 |
| `PATCH /api/admin/popups/{id}/place` | 팝업 순서 바꾸기 |

### 포인트 (`points`)

| 주소 | 하는 일 |
|---|---|
| `POST /api/admin/points/grants` | 포인트 지급 |
| `GET /api/admin/points/grants/balance` | 회원이 지금 가진 포인트 |
| `GET /api/admin/points/grants/check` | 받을 회원 확인 |
| `POST /api/admin/points/{id}/personal` | 가린 개인정보 보기 |

### 현재 접속자 (`current-visitors`)

| 주소 | 하는 일 |
|---|---|
| `POST /api/admin/current-visitors/{id}/personal` | 현재 접속자의 개인정보 보기 |

### 회원 감사 로그 (`member-audit-logs`)

| 주소 | 하는 일 |
|---|---|
| `GET /api/admin/member-audit-logs/{id}/details` | 바뀐 내용 자세히 |
| `POST /api/admin/member-audit-logs/{id}/personal` | 가린 개인정보 보기 |

### 회원 관리 (`members`)

| 주소 | 하는 일 |
|---|---|
| `POST /api/admin/members` | 회원 수동 등록 |
| `GET /api/admin/members/levels` | 레벨 일괄 변경으로 바뀔 회원 수 |
| `POST /api/admin/members/levels` | 회원 레벨 일괄 변경 |
| `GET /api/admin/members/levels/undo/{id}` | 레벨 일괄 변경을 되돌리면 바뀌는 것 |
| `POST /api/admin/members/levels/undo/{id}` | 레벨 일괄 변경 되돌리기 |
| `PUT /api/admin/members/{id}` | 회원 정보 수정 |
| `DELETE /api/admin/members/{id}` | 회원 삭제(탈퇴 처리) |
| `GET /api/admin/members/{id}/account` | 회원 계정 보기 |
| `PUT /api/admin/members/{id}/email-verified` | 이메일 인증 상태 변경 |
| `PATCH /api/admin/members/{id}/groups` | 회원그룹 변경 |
| `POST /api/admin/members/{id}/info` | 회원 정보 조회 |
| `POST /api/admin/members/{id}/info/edit` | 정보 수정 창에 보일 회원 정보 조회 |
| `PATCH /api/admin/members/{id}/level` | 회원 레벨 변경 |
| `GET /api/admin/members/{id}/profile` | 회원 프로필 보기 |
| `PUT /api/admin/members/{id}/profile` | 회원 프로필 수정 |
| `DELETE /api/admin/members/{id}/sign-in-lock` | 로그인 막힘 풀기 |
| `DELETE /api/admin/members/{id}/social-mail` | 새 SNS 연결 메일 취소 |
| `DELETE /api/admin/members/{id}/social/{provider}` | SNS 연동 해제 |
| `POST /api/admin/members/{id}/social/{provider}/mail` | 새 SNS 연결 메일 보내기 |
| `PATCH /api/admin/members/{id}/status` | 회원 상태 변경 |

### 회원 레벨 (`member-levels`)

| 주소 | 하는 일 |
|---|---|
| `PUT /api/admin/member-levels/highest` | 최고 레벨 변경 |
| `GET /api/admin/member-levels/highest/undo/{id}` | 최고 레벨 낮추기를 되돌리면 바뀌는 것 |
| `POST /api/admin/member-levels/highest/undo/{id}` | 최고 레벨 낮추기 되돌리기 |
| `GET /api/admin/member-levels/highest/{highest}/uses` | 없어지는 레벨을 쓰는 곳 |
| `POST /api/admin/member-levels/icons` | 레벨 아이콘 올리기 |
| `PUT /api/admin/member-levels/{level}` | 레벨 이름·아이콘 변경 |

### 회원그룹 관리 (`member-groups`)

| 주소 | 하는 일 |
|---|---|
| `POST /api/admin/member-groups` | 회원그룹 등록 |
| `PUT /api/admin/member-groups/{id}` | 회원그룹 수정 |
| `DELETE /api/admin/member-groups/{id}` | 회원그룹 삭제 |
| `PATCH /api/admin/member-groups/{id}/place` | 회원그룹 순서 바꾸기 |

### 여러 메뉴에서 함께 씀

다루는 대상의 메뉴 권한을 서비스가 확인합니다.

| 주소 | 하는 일 |
|---|---|
| `GET /api/admin/acl/{resourceType}/{resourceKey}` | 권한 표 조회 |
| `PUT /api/admin/acl/{resourceType}/{resourceKey}` | 권한 표 저장 |
| `GET /api/admin/acl/{resourceType}/{resourceKey}/member` | 맡길 회원 찾기 |
| `POST /api/admin/ip-activity/{log}/{id}/personal` | 가린 개인정보 보기 |
| `GET /api/admin/users/{id}/menu-permissions` | 관리자 메뉴 권한 조회 |
| `PUT /api/admin/users/{id}/menu-permissions` | 관리자 메뉴 권한 저장 |

## 메일 서비스

쓰는 곳: Resend와 Brevo가 되돌아온 메일을 알릴 때(웹훅). 로그인 대신 서비스의 서명(Resend)이나 토큰(Brevo)을 확인합니다.

| 주소 | 하는 일 | 권한 |
|---|---|---|
| `POST /webhooks/mail/{service}` | 되돌아온 메일 알림 받기 | 누구나 |

## SNS의 연결 끊기 알림

쓰는 곳: 네이버·카카오·애플이 회원이 연결을 끊은 것을 알릴 때(웹훅). 로그인 대신 네이버와 애플의 서명이나 카카오 어드민 키를 확인합니다.

| 주소 | 하는 일 | 권한 |
|---|---|---|
| `POST /webhooks/social/{provider}` | 네이버·카카오·애플에서 연결을 끊은 회원 알림 받기 | 누구나 |

## 웹 화면

쓰는 곳: 게시판·회원 화면의 스크립트와 이미지. "로그인"은 웹 로그인이 필요한 주소입니다.

| 주소 | 하는 일 | 권한 |
|---|---|---|
| `POST /boards/{code}/answer` | 검색 결과의 글을 AI가 읽고 답하기(AI 답 보기) | 로그인 |
| `POST /boards/{code}/images` | 본문 이미지 올리기 | 로그인 |
| `GET /boards/{code}/images/{imageId}` | 본문 이미지 보기 | 누구나 |
| `GET /boards/{code}/images/{imageId}/original` | 본문 이미지 원본 | 누구나 |
| `POST /boards/{code}/reports/{id}/delete` | 신고된 글·댓글 지우기 | 로그인 |
| `POST /boards/{code}/reports/{id}/status` | 신고 처리 상태 바꾸기 | 로그인 |
| `GET /boards/{code}/write` | 글쓰기를 열 수 없는 까닭 | 로그인 |
| `POST /boards/{code}/write/giveaway` | 새 글과 함께 넣을 추첨 확인(저장 안 함) | 로그인 |
| `POST /boards/{code}/write/poll` | 새 글과 함께 넣을 투표 확인(저장 안 함) | 로그인 |
| `GET /boards/{code}/{id}` | 글을 열 수 없는 까닭 | 누구나 |
| `GET /boards/{code}/{id}/comment-images/{imageId}` | 댓글 사진 보기 | 누구나 |
| `GET /boards/{code}/{id}/comment-images/{imageId}/original` | 댓글 사진 원본 | 누구나 |
| `POST /boards/{code}/{id}/comments-closed` | 댓글 닫기·열기 | 로그인 |
| `POST /boards/{code}/{id}/comments` | 댓글 쓰기 | 로그인 |
| `POST /boards/{code}/{id}/comments/{commentId}/delete` | 댓글 삭제 | 로그인 |
| `POST /boards/{code}/{id}/comments/{commentId}/edit` | 댓글 수정 | 로그인 |
| `POST /boards/{code}/{id}/comments/{commentId}/secret` | 댓글 비밀 지정·해제 | 로그인 |
| `POST /boards/{code}/{id}/copy` | 글 이동·복사 | 로그인 |
| `POST /boards/{code}/{id}/delete` | 글 삭제 | 로그인 |
| `GET /boards/{code}/{id}/files/{fileId}` | 첨부 파일 받기 | 누구나 |
| `GET /boards/{code}/{id}/files/{fileId}/image` | 첨부 사진 보기 | 누구나 |
| `GET /boards/{code}/{id}/files/{fileId}/original` | 첨부 사진 원본 | 누구나 |
| `GET /boards/{code}/{id}/link-detail` | 해외 링크의 요약을 펼칠 때 이어지는 자세한 줄 | 누구나 |
| `POST /boards/{code}/{id}/personal` | 문의한 사람의 연락처 보기 | 로그인 |
| `POST /boards/{code}/{id}/giveaway/edit` | 추첨 수정 | 로그인 |
| `POST /boards/{code}/{id}/poll/edit` | 투표 수정 | 로그인 |
| `GET /boards/{code}/{id}/relist` | 끌어 올릴 수 없는 까닭 | 로그인 |
| `GET /boards/{code}/{id}/reply` | 답글을 쓸 수 없는 까닭 | 로그인 |
| `POST /boards/{code}/{id}/scrap` | 스크랩 | 로그인 |
| `POST /boards/{code}/{id}/scrap/delete` | 스크랩 취소 | 로그인 |
| `POST /boards/{code}/{id}/settled` | 문의 처리 완료 표시 | 로그인 |
| `POST /boards/{code}/{id}/vote` | 추천·비추천 | 로그인 |
| `GET /editor/video` | 틱톡 주소의 영상 번호 | 로그인 |
| `POST /go/seen` | 보인 배너 세기 | 누구나 |
| `GET /go/{id}` | 배너 링크로 보내기 | 누구나 |
| `GET /level-icons/{name}` | 레벨 아이콘 | 누구나 |
| `GET /members/{publicId}/profile` | 회원 프로필 보기 | 로그인 |
| `GET /messages/recipients/check` | 쪽지 받는 사람 확인 | 로그인 |
| `GET /messages/{id}/photos/{photoId}` | 쪽지 사진 보기 | 로그인 |
| `GET /moum/images/{imageId}` | 모음 이미지 | 누구나 |
| `POST /my/collection/footer/images` | 내 글 모음 아래쪽 이미지 올리기 | 로그인 |
| `POST /my/moum/footer/images` | 사이트 모음 아래쪽 이미지 올리기(모음 관리자) | 로그인 |
| `GET /my/points/gift/check` | 선물 받을 회원 확인 | 로그인 |
| `GET /popup-images/{name}` | 팝업 이미지 | 누구나 |
| `GET /prefetch-rules/pointer.json` | 글 미리 받기 규칙(PC) | 누구나 |
| `GET /prefetch-rules/touch.json` | 글 미리 받기 규칙(휴대폰) | 누구나 |
| `GET /signed-in` | 지금 로그인되어 있는지 | 로그인 |
| `GET /site-icons/{name}` | 사이트 아이콘 | 누구나 |
| `GET /site-images/{name}` | 배너 이미지 | 누구나 |

## 밖에서 쓰는 주소

쓰는 곳: AI 앱(MCP), 서버 감시, 검색 로봇.

| 주소 | 하는 일 | 권한 |
|---|---|---|
| `GET /.well-known/oauth-authorization-server` | AI 앱 로그인 서버 정보 | 누구나 |
| `GET /.well-known/oauth-authorization-server/mcp/member` | AI 앱 로그인 서버 정보 | 누구나 |
| `GET /.well-known/oauth-protected-resource` | AI 앱이 읽는 주소 정보 | 누구나 |
| `GET /.well-known/oauth-protected-resource/mcp/member` | AI 앱이 읽는 주소 정보 | 누구나 |
| `GET /healthz` | 서버가 살아 있는지 확인(서버 감시) | 누구나 |
| `GET /mcp/guest` | 쓰지 않음(405) | 누구나 |
| `POST /mcp/guest` | 비회원으로 읽는 MCP | 누구나 |
| `DELETE /mcp/guest` | 쓰지 않음(405) | 누구나 |
| `GET /mcp/member` | 쓰지 않음(405) | 회원이 연결을 허용한 AI 앱 |
| `POST /mcp/member` | 회원으로 연결한 MCP | 회원이 연결을 허용한 AI 앱 |
| `DELETE /mcp/member` | 쓰지 않음(405) | 회원이 연결을 허용한 AI 앱 |
| `POST /oauth/register` | AI 앱 등록 | 누구나 |
| `POST /oauth/token` | AI 앱 토큰 받기 | 누구나 |
| `GET /ads.txt` | 광고 판매자 안내(비어 있으면 404) | 누구나 |
| `GET /app-ads.txt` | 앱 광고 판매자 안내(비어 있으면 404) | 누구나 |
| `GET /llms.txt` | AI에게 하는 사이트 소개(비어 있으면 404) | 누구나 |
| `GET /robots.txt` | 검색 로봇 안내 | 누구나 |
| `GET /sitemap.xml` | 사이트맵 목록(검색엔진) | 누구나 |
| `GET /sitemap-boards.xml` | 사이트맵: 첫 화면과 게시판 | 누구나 |
| `GET /sitemap-posts-{file:\d{1,9}}.xml` | 사이트맵: 비회원이 볼 수 있는 글 1만 번호씩 | 누구나 |
