# 사이트 요청 한도 (Web request limits)

- `security/WebRateLimit`(사용자 결정 2026-12-19: 기능별 한도가 아니라 사이트 공통 하나, 앱 한도와 같은 구조): 사이트 체인(`securityFilterChain`)과 `/api/**` 체인에서 세션 확인 뒤 `AuthorizationFilter` 앞. 설정 그룹 "요청 한도"의 `web.rate_limits`(모든 요청, 기본 `1분 120`·`1시간 3000`), `web.write_rate_limits`(POST·PUT·PATCH·DELETE, 기본 `1분 20`·`1시간 300`), `web.rate_block_minutes`(넘으면 막는 시간, 기본 5분, 0은 넘은 기간이 끝날 때까지). 비우면 제한 없음. 로그인한 계정은 계정마다, 아니면 IP마다 셉니다(서버 메모리, 서버마다 따로).
- 없는 주소(404) 한도(사용자 결정 2026-12-19: 404는 거의 봇·공격 도구, 횟수는 관리자 설정): `web.not_found_limits`(기본 `1분 20`). 세는 요청 가운데 404로 끝난 것만 세고(`RateLimiter.strike`), 넘으면 그 뒤 요청을 `web.rate_block_minutes` 동안(0이면 그 기간이 끝날 때까지) 429로 거절합니다(`struckOut`). 기록은 `RateLimitArea.WEB_NOT_FOUND`("없는 주소 요청") 한 번. 파일 주소(없는 사진 등)와 관리자 화면은 세지 않습니다.
- 세지 않는 것(`WebRateLimit.counts`): 파일(`/site-ui/**`, 배너·팝업·레벨·사이트 아이콘 이미지, 글 사진 `/boards/*/images/*`·`/boards/*/*/files/*/image`), 브라우저가 스스로 보내는 팝업·배너·미리 받은 글 보고(`/popups/*/seen|hidden`, `/go/seen`, `/boards/*/*/seen`), 관리자 영역(`/admin/**`, `/api/admin/**` — 한도로 관리자가 잠기지 않게). 앱(`/api/v1/**`)과 MCP는 자기 체인의 한도를 씁니다.
- 넘으면 429와 `Retry-After`: 화면 요청(`Accept: text/html`)은 짧은 화면, 그 밖은 문제 본문(`retryAfterSeconds`). 넘은 때 한 번 스로틀링 기록(`rate_limit_logs.area = 'WEB'`, V88)과 관리자 알림(`RateLimitRecorder`).
- 테스트는 한도 없이 시작합니다(`javaboard.web.default-rate-limits=false`, `javaboard.settings.cache-ttl=0s`). nginx 앞단 제한 예시는 `INSTALL.md` 8.4 "요청 제한".
