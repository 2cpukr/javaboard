# 이용 제한 (Site restrictions)

관리자가 사이트를 옮기거나 민감한 일이 있을 때 잠시 막는 것 셋을 하나씩 따로 켭니다(사용자 결정 2026-12-29). 관리자 메뉴 "이용 제한"(`/admin/restrictions`, 메뉴 키 `restrictions`, 최고 관리자만, 바꾸면 나오는 아래 막대에서 저장 `PUT /api/admin/restrictions`).

| 스위치 | 설정 | 하는 일 |
|---|---|---|
| 회원가입 중단 | `restriction.signup_closed` | 아이디, SNS, 앱 가입을 모두 막음. 있는 회원은 그대로 로그인 |
| 읽기 전용 | `restriction.read_only` | 회원과 방문자는 읽기만. 조회수·포인트도 그대로 |
| 회원 로그인 막기 | `restriction.member_sign_in_closed` | 관리자 로그인(`/admin/login`)만 됨. 새 회원도 로그인할 수 없으므로 가입도 함께 막힘 |

- 안내 글 `restriction.notice`(300자)와 끝나는 때 `restriction.ends_at`은 셋이 함께 씁니다. 끝나는 때는 알리기만 하고, `restriction.opens_itself`를 켜면 그때부터 모두 풀린 것으로 봅니다(저장된 값은 그대로, 예약 작업 없음). 지난 때는 안내하지 않습니다.
- 값은 `service/restriction/SiteRestrictions`(템플릿에서는 `@siteRestrictions`)가 답합니다. 바뀐 설정마다 `SITE_SETTING_UPDATE`로 감사 기록하고(값은 남기지 않음), 설정 파일에는 넣지 않습니다(파일을 올리다 사이트가 닫히거나 열리지 않게).
- 관리자로 로그인한 관리자(`AccountKind.ADMINISTRATOR`)는 막히지 않고, 관리자 주소는 아예 보지 않습니다. 관리자가 회원 화면(`/login`)으로 들어오면 회원입니다.

## 막는 곳
- 쓰기와 로그인은 `security/restriction/SiteRestrictionFilter` 한 곳이 웹과 앱에서 막습니다. 읽기 전용이면 GET이 아닌 요청을 모두 거부하므로 새 기능도 저절로 막힙니다. 글·댓글을 쓰는 폼(GET)도 열지 않습니다(길게 쓴 글을 잃지 않게).
- 읽기 전용에도 열어 두는 주소는 `OpenWhileReadOnly` 빈이 답합니다. 코어는 로그인·로그아웃, 가입(스위치가 따로), 아이디·비밀번호 찾기, 비밀번호 바꾸기, 다른 기기 로그아웃, AI 앱 끊기, 동의 바꾸기, 탈퇴, 읽는 동안 저절로 보내는 것(배너 노출, 알림 읽음)입니다(`AccountOpenWhileReadOnly`).
- 화면을 달라는 요청은 안내 화면(403)이나 로그인 화면으로, 나머지는 안내 글과 함께 403 JSON으로 답합니다. 코드는 `READ_ONLY`, `SIGNUP_CLOSED`, `SIGN_IN_CLOSED`.
- 가입은 계정을 만드는 서비스(`MemberSelfService`, `MemberSocialService`)가 `requireSignupOpen()`으로 막고, 화면은 이유만 보입니다. 이미 연동한 SNS는 로그인됩니다.
- 회원 로그인을 막으면 이미 로그인한 회원의 요청은 비회원의 것으로 처리합니다(`SessionAccountGuard`, `AppTokenAuthentication`). 세션과 앱 토큰은 지우지 않아 풀면 로그인된 채로 돌아옵니다. 앱에는 401 대신 403을 주어 토큰을 버리지 않게 합니다.
- 앱: `GET /api/v1/app`의 `readOnly`와 `readOnlyReason`(적어 둔 까닭)으로 앱 첫 화면 위에 안내를 보입니다.
- AI 앱(MCP): 읽기 전용이면 쓰는 도구가 없어지고, 회원 로그인을 막으면 회원 주소(`/mcp/member`)가 403입니다.

## 읽기 전용 동안 저절로 하는 일
- 조회수, 로그인·읽기·내려받기 포인트는 그대로이고, 포인트가 드는 글과 파일은 그동안 포인트 없이 봅니다.
- 포인트 소멸, 추첨, 마케팅 예약 발송은 기다렸다가 풀린 뒤에 합니다. 오늘의 투표는 회원 후보 대신 준비된 질문을 겁니다.

## 화면
- `fragments/restriction`: 읽기 전용이면 모든 사이트 화면의 머리글 아래 줄(`bar`, 틀 `layouts/default`·`narrow`), 닫힌 가입·로그인 폼 자리의 상자(`box`).
