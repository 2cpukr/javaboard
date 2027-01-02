# 공격 시도 (Attack logs)

- 주소나 User-Agent에 공격 흔적이 있는 요청을 세어 두는 기록입니다(사용자 결정 2027-01-01). 비싼 앞단 장비(웹방화벽, UTM)를 두기 어려운 사이트를 위한 것이라 설정 없이 처음부터 기록합니다. **막지 않고, 알리지 않습니다**: 관리자가 가끔 보고 차단할지 정합니다.
- V205 `attack_logs`(IP·날(저장 시간대)·종류마다 한 행: 횟수, 마지막 요청, User-Agent, 처음·마지막), PostgreSQL은 V206(`db/vendor/postgresql`)가 월별 파티션(`seen_on`). 보관은 오류 기록과 같은 설정 `log.error_retention_months`(기본 24, `ErrorLogRetention`), 매월 15일에 지난 달을 지움.
- 보는 곳: `security/AttackWatchFilter`(IP·User-Agent 차단 다음, Spring Security 앞)가 `service/attacklog/AttackCounter.look`을 부르고 요청은 그대로 보냅니다. 응답은 기록과 상관없고, 살피다 예외가 나도 요청은 계속됩니다. 관리자 영역(관리자가 기록에서 그런 글자를 찾음, 없는 주소는 "관리자 404")과 `/site-ui/`는 보지 않습니다.
- 글·댓글·쪽지와 요청 본문은 읽지 않습니다(사용자 결정: 광고는 AI가 찾음).
- 판단은 `AttackSigns`(순수 함수). 종류는 `AttackKind`이고 한 요청은 앞에서부터 맞는 하나: 명령 실행(`${jndi:`, PHP·셸 코드), SQL 끼워 넣기, 스크립트 심기, 서버 파일 엿보기(`../../`), 취약점 찾기(`/.env`, `wp-login.php`처럼 이 프로그램에 없는 주소, sqlmap 같은 도구 이름).
  - 서버 게시판 회원은 `select * from`, `/etc/passwd` 같은 말을 찾으므로 낱말이 아니라 공격 도구가 보내는 모양만 봅니다. 사람이 적는 검색 칸(`q`)에는 셸 명령과 파일 이름 규칙을 쓰지 않습니다. 규칙을 더하면 `AttackSignsTest`의 "찾는 말" 목록에 걸리지 않는지 봅니다.
  - 두 번 인코딩한 것과 SQL 주석(`/**/`)은 풀어서 봅니다. 주소·쿼리·헤더마다 앞 4,096자만 읽고 정규식의 되풀이는 모두 길이를 정해, 어떤 글자를 보내도 몇 ms를 넘지 않습니다(보통 요청은 약 0.02ms).
- 남기는 것은 경로와 공격이 든 매개변수 하나뿐입니다(다른 매개변수는 남기지 않음). 이름이 비밀번호·토큰·코드인 것은 값을 `***`로 바꿉니다. 화면은 `th:text`로만 보입니다.
- `AttackCounter`는 메모리에 모았다가 `javaboard.attack-log.flush-interval`(60초)마다와 정상 종료 때 더합니다. 두 번 쓰기 사이 10,000가지를 넘으면 새 것은 세지 않습니다. 모듈(쇼핑몰)의 주소로 온 것은 모듈에 넘깁니다(`ModuleLogRecord.Kind.ATTACK`, [모듈의 기록](01-module-logs.md)).
- 보이지 않는 것: nginx가 먼저 거절한 요청(뿌리보다 위로 가는 `/../`, `%00`)은 앱까지 오지 않고, 주소에 `<`, `{`, `|`를 인코딩하지 않고 보낸 요청은 Tomcat이 필터보다 먼저 400으로 거절합니다. nginx 접근 기록에는 남습니다.
- 관리자 "공격 시도"(`/admin/attack-logs`, 메뉴 `attack-logs`, 그룹 차단, 오류 기록 앞; 이미 쓰는 사이트는 신고 관리 다음): 기간(처음에는 최근 30일, 최대 366일)의 IP마다 한 줄, 최근 것부터. 종류마다 횟수와 마지막 주소.
  - IP는 가려 보내고 "개인정보 보기"(`POST /api/admin/attack-logs/{id}/personal`)와 IP 모아 보기(`AttackTrail`)는 다른 기록과 같습니다([감사 로그](01-audit-logging.md)). "차단"은 `AttackAddress`(사유 "공격 시도", [IP 차단](04-ip-blocks.md)).
- 구성: `domain|repository|dto/attacklog`, `service/attacklog`, `security/AttackWatchFilter`, `controller/admin/attacklog`, `admin/attack-logs.html`.
- 화면 오른쪽 위 "IP 차단"은 스로틀링 화면과 같이 새 탭으로 엽니다(사용자 요청 2027-01-02, IP 차단 메뉴를 볼 수 있을 때만 보임).
