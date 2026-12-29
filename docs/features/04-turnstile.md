# Cloudflare Turnstile (사람 확인)

- 테이블 없음, `security/turnstile`, 설정 `turnstile.*`(그룹 봇 차단), 봇 차단 화면의 Turnstile 폼(`TurnstileAdminService`, `GET/PUT /api/admin/bot-block/turnstile`, `bot-block-ui/turnstile.js`; 요청의 `failOpenPlaces`·`failOpenMinutes`는 보내지 않으면 저장된 값 유지).
- 사용이 켜져 있고 사이트 키·비밀 키가 둘 다 있으며 서버에 `JAVABOARD_TURNSTILE_DISABLED=true`(비상 끄기 — 잘못된 키로 관리자도 못 들어갈 때)가 없을 때만 동작합니다.
- 확인할 곳(`TurnstilePlace`): SITE(모든 `@SitePage` 화면의 GET; 예외 User-Agent 목록 — 기본 Googlebot·bingbot·Yeti·Daumoa·DuckDuckBot — 은 통과), REGISTER(`/register`, `/register/social`), LOGIN(`/login`), FIND_ACCOUNT(`/find-id`, `/find-password`), ADMIN_LOGIN(`/admin/login`), WRITE(글쓰기·답글 화면과 저장, 새 댓글, `/messages/write`, 출석 덕담).
- 바쁠 때만 첫 방문 확인(`turnstile.site_when_busy`, 기본 켬, 사용자 결정 2026-12-29): SITE를 고르지 않아도 사이트가 [바쁨](01-busy-times.md)이면 비회원의 첫 방문을 확인합니다(`TurnstileGate.checksFirstVisit`). 마지막으로 바빴던 때부터 10분 동안 켜 둡니다(`AFTER_BUSY`, 막힌 봇이 바로 다시 몰려 켜졌다 꺼졌다 하지 않게). 로그인한 회원은 묻지 않고, 예외 User-Agent와 장애 때 규칙은 SITE와 같습니다. SITE도 고르면 늘 확인합니다(회원도).
- 통과 기록이 없는 IP+브라우저는 `GET /challenge?next=<경로>`로 갑니다(화면과 폼 POST는 `TurnstileInterceptor` — POST는 Referer 화면으로 돌아감, 로그인 POST는 폼 로그인 필터 앞의 `TurnstileGate.loginFilter`). WRITE가 켜져 있으면 글 보기의 댓글 폼 대신 "댓글 쓰기"(확인 화면) 링크가 보입니다. `next`는 이 사이트의 경로여야 합니다.
- `/challenge`(`ChallengeController`, 독립 템플릿 `challenge.html`, `site-ui/challenge.js`가 위젯이 통과하면 제출)는 CSP가 `https://challenges.cloudflare.com`(script·frame)을 허용하는 유일한 화면입니다. `POST /challenge`가 Cloudflare `siteverify`에 묻습니다(`TurnstileVerifier`, `javaboard.turnstile.verify-url`, 연결 3초·응답 5초).
- 통과 → 쿠키 `JB_HUMAN`(`TurnstilePass`: 만료 + 비밀 키로 만든 HMAC-SHA256(만료, IP+User-Agent의 SHA-256); HttpOnly, SameSite=Lax, HTTPS면 Secure; 서버에 저장하지 않고 IP 원문도 쿠키에 없음; `turnstile.pass_hours` 1~720, 기본 24). IP·브라우저가 바뀌거나 비밀 키를 바꾸면 다시 확인. 실패 → 다시 묻고 `TURNSTILE_FAILURE`. Cloudflare가 응답하지 않거나 비밀 키를 거부 → 아래 장애 규칙, `TURNSTILE_UNAVAILABLE`(둘 다 보안 로그).
- Cloudflare 장애 때(`TurnstileGate.pass`): 장애 때 통과시킬 곳(`turnstile.fail_open_places`, 기본 SITE·LOGIN·FIND_ACCOUNT·WRITE)은 짧은 통과 쿠키(`TurnstilePass.issueLimited`, 값 `만료.L.서명` — 표시도 서명에 들어감, `turnstile.fail_open_minutes` 1~180분, 기본 10)를 주고 감사 내용 `turnstile=unavailable,limited`.
  - 나머지 곳(기본 REGISTER·ADMIN_LOGIN)은 엄격(strict): 진짜 통과(`Level.FULL`)만 받고, 확인 화면 주소에 `strict=1`(폼의 숨은 `strict`)이 붙어 장애 때 쿠키 없이 "잠시 후 다시 시도"(`challenge-unavailable`)를 보이며 `turnstile=unavailable,blocked`.
  - 짧은 통과로는 엄격한 곳에 들어갈 수 없어(`TurnstileGate.passed(request, strict)`, 요청이 속한 곳 중 하나라도 엄격하면 엄격) 같은 쿠키를 다른 곳에 돌려쓰지 못합니다.
- 앱 가입(`AppHumanCheck`, 사용자 결정 2026-12-27): REGISTER가 켜져 있으면 `POST /api/v1/auth/register`와 `/api/v1/auth/social/register`도 확인을 거칩니다. 헤더 `X-Human-Ticket`이 없거나 틀리면 403 `HUMAN_CHECK_REQUIRED`(가입 횟수에는 세지 않음).
  - 앱은 웹뷰로 `/challenge/app`(`AppChallengeController`, `templates/app/challenge.html`, 위젯만 있는 화면)을 열고, 통과하면 화면이 `JavaboardApp` 통로로 티켓(`{type: "human", ticket}`)을 건넵니다. 티켓은 10분, 같은 IP에서만 쓰고 서버에 저장하지 않습니다(만료 + 비밀 키로 만든 HMAC, `TurnstileSignature`). 장애 때 규칙은 웹 가입과 같습니다.
  - 로그인과 이미 로그인한 앱은 묻지 않습니다. 이 코드를 모르는 옛 앱에서는 가입할 수 없고 업데이트하거나 웹에서 가입하라는 글이 보입니다.
- 비밀 키는 `SECRET` 설정이라 응답·설정 화면에 `********`로 보이고, 가림 값이나 빈 값을 저장하면 그대로 유지되며, 감사에는 키 이름만 남습니다.
