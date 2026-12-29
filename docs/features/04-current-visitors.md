# 현재 접속자 (Current visitors)

- V14 `current_visitors`, `service/presence`, 사이드바 "현재 접속자 N명"(합계만, 누가·회원 수는 보이지 않음). 관리자 대시보드의 "지금 접속" 상자에 회원·비회원·봇·MCP를 더한 수와 종류마다 수("목록 →"은 목록 메뉴 권한이 있을 때), 그 아래 "AI 연결 (MCP)" 두 줄(`McpStatus`: 회원·비회원 주소마다 열림/닫힘과 열린 쪽만 `McpActiveCallers` 수, MCP 메뉴 권한이 있을 때).
- `@SitePage` 요청마다(`CurrentVisitorsAdvice`, 모델 `currentVisitors`) 회원(id)이나 비회원(IP+User-Agent)마다 한 번, SHA-256 키와 마지막 시각만 저장합니다(IP·회원 id 없음). 휴대폰 앱의 요청(`X-App-Platform`이 있는 `/api/v1/**`, `AppVisitorInterceptor`)도 셉니다(비회원은 IP와 플랫폼마다, 최대 동시접속에도 들어감, 일별 방문자에는 안 들어감). 로봇(`service/visitor/VisitorAgent`, 배너와 공유)·User-Agent 없는 요청과 관리자 화면·API는 세지 않습니다.
- 설정 `presence.window_minutes`(기본 5, 1~60, 일반 설정 화면) 안에 본 방문자 수입니다. `CurrentVisitors`는 같은 방문자를 그 시간의 1/3(최대 1분)마다 한 번만 쓰고, 수는 `javaboard.presence.count-cache`(5초)마다 읽고, 지난 방문자는 `cleanup-interval`마다 지우며, 저장소가 실패해도 화면은 열립니다.
- 저장소 `PresenceStore`(`javaboard.presence.store` = `JAVABOARD_PRESENCE_STORE`): `db`(`DatabasePresenceStore`, 갱신 후 삽입, 자기 트랜잭션) 또는 `redis`(`RedisPresenceStore`, sorted set 하나, `SPRING_DATA_REDIS_*`; 그 밖에는 Redis에 붙지 않음).
- 구성: 현재 접속자(`domain/presence`, `repository/presence`, `service/presence`, 공개 `controller/site/CurrentVisitorsAdvice`): 집계 `CurrentVisitors`(허용시간 설정·쓰기 간격·수 캐시·만료 정리), 저장소 교체 지점 `PresenceStore` — `DatabasePresenceStore`(기본, `current_visitors`)·`RedisPresenceStore`(`javaboard.presence.store=redis`). 로봇 판단 `service/visitor/VisitorAgent`(배너와 공용), 방문자 키 `service/visitor/VisitorIdentity`(일별 방문자와 공용)
- 관리자 "현재 접속자" 목록(`/admin/current-visitors?kind=member|guest|robot|mcp`, 메뉴 `current-visitors`, 회원 그룹, 사용자 결정 2026-12-22): 방금 본 순서로 한 줄씩, 탭마다 수. 칸은 구분, 접속자(가린 닉네임 또는 가린 IP), 위치, 브라우저·기기·AI 앱뿐이고 마지막 시각과 "정보 조회"는 없음.
  - `LiveVisitors`: 웹 화면(`CurrentVisitorsAdvice`)과 앱 요청을 이 서버 메모리에만 기억(쿼리·저장 없음, 최대 10만 명, `presence.window_minutes`가 지나면 지움, 재시작하면 비고 서버마다 따로). 열쇠는 회원 id나 `VisitorIdentity.guestKey` 해시, 값은 화면 종류·짧은 브라우저 이름·가린 IP뿐. 서버가 스스로 여는 요청(켜진 뒤 `WarmUp`, 켜기 스크립트의 확인: 이 컴퓨터에서 온 로봇)은 넣지 않음.
  - 위치는 주소가 아니라 화면 종류(`SiteScreens`, 앱은 `AppScreens`; 목록에 없으면 "그 밖의 화면"). 앱에서 화면을 여는 것이 아닌 요청은 전 위치를 유지. 회원이 여는 새 화면을 만들면 여기에 더함.
  - 앱은 "안드로이드 앱"·"아이폰 앱"(`AppPlatform`), 봇은 이름(`VisitorAgent.robotName`), MCP는 AI 앱 이름(회원은 연결한 앱, 비회원은 `McpAgents`).
  - 합치기·쪽 나누기 `service/online/CurrentVisitorList`(그 쪽 회원의 닉네임만 한 쿼리로 읽음). 사이드바 수(`PresenceStore`)는 봇·MCP를 뺀 사람 수이고 재시작 뒤에도 남아 카드와 다를 수 있음.
