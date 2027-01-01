# 스로틀링 기록 (Rate limit logs)

- 스로틀링 기록(사용자 결정 2026-12-19, 보안 로그와 따로): V82 `rate_limit_logs`(area `RateLimitArea`, IP, 로그인했으면 `user_id`, 시각; V148에서 풀리는 시각 `blocked_until`, 거절한 요청 수 `refused_count`, 접속한 쪽 `agent_kind`·`agent_name`; PostgreSQL 월 파티션 vendor V83). 회원을 완전 삭제하면 `user_id`만 비웁니다(`RateLimitMemberCleaner`). area마다의 이름(`RateLimitArea.label`)을 기록 표와 조건 표가 함께 씁니다.
  - `service/ratelimit/RateLimitRecorder.wentOver`가 넘을 때 한 번만 씀(`RateLimiter.refusal`의 `started`: 막힘이 새로 시작되거나 그 기간에 처음 넘은 요청, 같은 순간의 요청 여럿 가운데 하나만), 자기 트랜잭션·예외 없음.
  - 막힌 동안 거절한 요청은 `refused`가 `RefusedRequests`(서버 메모리)에 세고, 30초마다(`javaboard.rate-limit.flush-interval`)·화면을 열 때·서버가 멈출 때 그 기록의 `refused_count`에 더합니다. 요청마다 DB에 쓰지 않습니다.
  - 접속한 쪽은 `RequestAgent`가 User-Agent로 정한 종류와 짧은 이름(프로그램, 검색 로봇, 브라우저, 한 IP에서 여러 브라우저)입니다. User-Agent는 꾸밀 수 있어 참고만 합니다.
  - V149: 막은 때와 막힌 동안의 User-Agent 원문(5가지, 300자까지)과 연 주소(10가지, 120자까지)를 횟수와 함께 `user_agents`·`paths`에 둡니다(`RequestSender`, `RequestSamples`, IP 모아 보기에 씀). 쿼리 문자열은 저장하지 않고, 주소의 긴 토큰 같은 조각은 `…`로 바꿉니다. 보관 기간은 스로틀링 기록과 같습니다.
  - 로그인 실패로 IP 전체의 로그인이 막힌 것도 남깁니다(`SIGN_IN`, `LoginAttemptLimiter`). 아이디 하나만 잠긴 것은 남기지 않습니다.
  - 넘으면 바로 관리자 알림(`AdminAlerts.raise`, kind `RATE_LIMIT`, key `area:<한도 종류>` — IP·회원 번호는 넣지 않음), 같은 종류는 `security.rate_limit_alert_minutes`(기본 10, 0~1440, 그룹 "스로틀링") 동안 다시 알리지 않고 IP 수만 모아 다음 알림 내용에 넣음(서버 메모리, 서버마다). 문구는 `RateLimitAlertText`: 이미 막았고 저절로 풀린다는 것과 할 일(24시간에 3번부터 "차단을 살펴보세요").
  - 알림은 조건(줄)마다 켜고 끕니다(사용자 결정 2026-12-28, `service/ratelimit/RequestRule`): 웹·앱·MCP·404 한도의 줄 끝에 "알림 없음"이 있으면(`1분 100 알림 없음`) 그 조건은 막고 기록만 남기고, 없으면 알립니다(처음 값). 넘은 조건 가운데 하나라도 알리는 것이면 알립니다. 로그인 실패와 보안 실패는 늘 알리고, 텔레그램 "스로틀링 급증"은 자기 조건(`alert.rate_limit_rules`)을 따릅니다.
  - 알림의 "스로틀링 보기"는 `?alert=<알림 번호>`로 열려 그 알림의 원인만 보입니다(사용자 요청 2026-12-26). 원인이 IP 하나면 그 IP의 기록 모두, 여럿이면 그 종류의 앞선 알림 뒤부터 이 알림까지의 기록(`AdminAlertSpans`). 지워진 알림이면 모든 기록입니다.
  - 보관 `log.rate_limit_retention_months`(기본 24, 12~120, `RetainedLogs`).
  - 관리자 "스로틀링"(`/admin/rate-limits`, 메뉴 `rate-limits`, 그룹 차단, `RateLimitLogQueryService`): 종류·기간·IP로 거름(`RateLimitLogFilter`, 화면에 보이는 가린 IP `203.0.113.*`로도 찾음).
