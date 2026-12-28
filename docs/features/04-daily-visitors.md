# 일별 방문자 (Daily visitors)

- 목적은 외부 분석 도구 없이 하루·한 달에 대략 몇 명이 오는지입니다. V1 `visit_logs`/`daily_visit_stats`, `service/analytics`, 관리자 `/admin/visit-stats`(메뉴 `visit-stats`).
- `@SitePage` 요청마다(`VisitStatsAdvice`) 하루(저장 시간대 날짜)에 한 사람을 한 번 셉니다(`DailyVisitors`, 현재 접속자와 같은 키 `service/visitor/VisitorIdentity`; 로봇·헤드리스 브라우저·관리자 화면 제외). 휴대폰 앱의 요청도 같은 곳에서 셉니다(`AppVisitorInterceptor` → `visitApp`, 사용자 요청 2026-12-27). 회원은 계정으로 세므로 같은 날 웹과 앱을 모두 써도 한 명이고, 비회원은 같은 사람인지 알 수 없어 웹과 앱에서 따로 셉니다. 로그인하지 않은 앱은 화면을 여는 요청(`AppScreens.opened`)만 셉니다. 회원의 앱도 토큰을 갱신할 때는 누구인지 말하지 않아, 모두 세면 비회원으로 한 번 더 세기 때문입니다. 같은 날 로그인 전후는 따로 셀 수 있는 대략적인 수이고, 월 방문자는 날마다의 수를 더한 값입니다.
- `visit_logs`에는 키와 회원 연결만(IP·주소·리퍼러·User-Agent 없음, 날짜·키마다 유일해 여러 서버도 한 번).
  - `visit_logs` 행은 바로 쓰고(`VisitRecorder`, 자기 트랜잭션, 이미 있으면 센 사람 — 저장소의 `saveAndFlush`로 써야 중복이 `DataIntegrityViolationException`으로 와서 다시 시도하지 않음), 그날 `daily_visit_stats` 행의 합계(회원은 `logged_in_visitors`)는 `DailyVisitors`가 메모리에 날짜별로 모았다가 `javaboard.visit.flush-interval`(10초)마다와 정상 종료 때 날짜마다 한 번 `UpdateOrInsert`로 더합니다(새 방문자가 몰려도 같은 행을 계속 고치지 않음; 실패하면 다음에 다시; 갑자기 멈추면 쓰기 전 수는 사라짐; 테스트는 `scheduled-flush`를 끄고 `flush()`).
  - 사이드바 오늘·이번 달 수에는 이 서버의 아직 쓰지 않은 수를 더합니다(관리자 통계 화면은 최대 10초 늦음).
  - 서버마다 오늘 센 키를 메모리에 두어(최대 20만) 다음 화면은 쓰지 않습니다. 앱은 켤 때 여러 요청을 한꺼번에 보내므로 쓰기 전에 키를 먼저 잡고(`SeenToday.take`), 실패하면 돌려놓습니다.
  - 실패해도 화면은 열립니다.
- 최대 동시접속(V103 `daily_visit_stats.peak_online`·`peak_online_at`, `service/analytics/DailyPeakOnline`, 사용자 결정 2026-12-20): `javaboard.presence.peak-interval`(1분)마다 이미 메모리에 둔 현재 접속자 수(`CurrentVisitors.current()`, 몇 초 캐시)를 보고, 이 서버가 아는 그날 최대보다 많을 때만 `raisePeak`(그날 행의 값보다 클 때만 고침, 행이 없으면 `UpdateOrInsert`로 만듦)로 수와 시각을 씀 — 하루에 쓰는 일이 몇 번뿐. 날짜는 저장 시간대, 시각은 서비스 시간대로 보임. 통계 화면: 일별 표 "최대 동시접속" 칸(수와 `HH:mm`), 월별은 그 달에서 가장 많았던 날(수와 `MM-dd`), 표 아래 합계 줄은 그 표에서 가장 많았던 때, "오늘"·"어제" 카드 아래 한 줄(`VisitStatsView.Peak`). 오늘·어제 방문자 수는 두 날의 행을 한 번에 읽음.
- `visit_logs`는 31일 지나면 `javaboard.visit.cleanup-interval`(6시간)마다 지우고, 날짜별 합계는 계속 둡니다.
- 화면: 오늘, 어제, 이번 달, 전체, 가장 많은 날, 한 달의 날짜별(`?month=yyyy-MM`), 한 해의 월별. 설정 `visit.show_in_sidebar`(기본 끔, 화면에서 `PUT /api/admin/visit-stats/sidebar`, `SITE_SETTING_UPDATE`)를 켜면 사이드바 현재 접속자 아래 "오늘 방문자 N명 · 이번 달 방문자 N명"(`siteVisits`, `javaboard.visit.count-cache` 10초).
- 구성: 일별 방문자(`domain/analytics`, `repository/analytics`, `service/analytics`, 관리자 `controller/admin/analytics`, 공개 `controller/site/VisitStatsAdvice`): 집계·사이드바 표시 설정 `DailyVisitors`(오늘 센 방문자 메모리 기억, 오래된 `visit_logs` 정리), 기록 `VisitRecorder`(별도 트랜잭션, `visit_logs`만), 관리자 화면 조회 `VisitStatsQueryService`
