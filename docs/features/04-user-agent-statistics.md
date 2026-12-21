# User-Agent 통계 (User-Agent statistics)

- V21 `user_agent_daily_stats`, `service/analytics`, 관리자 `/admin/agent-stats`(메뉴 `agent-stats`). IP는 남기지 않습니다.
- `UserAgentFilter`가 정적 파일(`/site-ui/`, `/site-images/`·`/banner-images/`, `/level-icons/`, `/site-icons/`, favicon, `/error`)을 뺀 사이트 요청을 막힌 것까지 `UserAgentCounter`에 셉니다(메모리, 저장 시간대 날짜와 300자로 자른 User-Agent — 제어 문자는 `?`, `agent_hash` = `domain/common/Sha256`; 두 번 쓰기 사이 서로 다른 User-Agent가 10,000개를 넘으면 나머지는 "(그 밖의 User-Agent)").
- `javaboard.agent-stats.flush-interval`(60초)마다와 정상 종료 때 `javaboard.agent-stats.batch-size`(200)개씩 묶어 한 묶음을 한 트랜잭션으로 씁니다(`UpdateOrInsert.applyAll`: 행마다 수정, 없으면 추가). 실패한 묶음(예: 다른 서버가 같은 행을 먼저 추가)만 메모리에 되돌려 다음 번에 다시 쓰고, 나머지 묶음은 그대로 씁니다(테스트는 `scheduled-flush`를 끄고 `flush()`를 부르며 묶음 크기 2). 갑자기 멈추면 쓰기 전 수는 사라집니다. 설정 `agent_stats.retention_days`(기본 400, 31~3650)보다 오래된 날은 `javaboard.agent-stats.cleanup-interval`(6시간)마다 지웁니다.
- 화면(`UserAgentStatsQueryService`): 한 달의 날짜별(`?month=yyyy-MM`, `dto/common/StatsMonth`, 방문자 통계와 공유)·한 해의 월별 요청·차단·서로 다른 User-Agent 수, 한 달 또는 하루(`&day=yyyy-MM-dd`)의 요청 많은 User-Agent 상위 100(로봇이면 "봇" 배지 `VisitorAgent.isRobot`, 지금 걸리는 규칙).
