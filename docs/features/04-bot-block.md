# 봇 차단 (Bot block)

- 규칙 테이블 없음, `service/block`, 관리자 `/admin/bot-block`(메뉴 `bot-block`, `GET/PUT /api/admin/bot-block`). 설정 `bot_block.user_agents`(한 줄 하나, 3~100자, 최대 200개, 대소문자만 다른 줄은 합침; `UserAgentRules`), `bot_block.block_empty`(User-Agent 없는 요청도 차단, 기본 끔), `seo.robots_txt`(`RobotsTxt`, 10,000자 이하, `GET /robots.txt`를 누구나 — `controller/site/RobotsTxtController`; 기본은 모든 로봇에 `/admin/`·`/api/`·`/my/`·`/messages/`·`/notifications/`와 검색 결과 `/search`·`/boards/*q=` 금지, 맨 아래에 `Sitemap:` 줄이 저절로 붙음: [사이트맵](04-sitemap.md)). 검색 결과 화면(`/search`)과 검색한 목록(`?q=`)에는 `<meta name="robots" content="noindex">`도 붙습니다. 목록 2쪽부터 `<title>`에 "- n쪽"을 붙여 쪽마다 제목이 다릅니다(설계 검토 21 R01).
- `security/UserAgentFilter`(`IpBlockFilter` 바로 뒤)가 User-Agent에 규칙이 들어 있으면(대소문자 무시) 또는 없는데 `block_empty`가 켜져 있으면 403·빈 본문·`no-store`. 관리자 영역(`security/AdminArea`, `IpBlockFilter`와 공유)과 `/robots.txt`·`/ads.txt`·`/app-ads.txt`는 막지 않습니다.
- 기본 규칙은 비어 있습니다(검색 엔진을 막으면 검색 결과에서 빠질 수 있어 관리자가 고름; 브라우저 테스트는 HeadlessChrome을 씀).
- 추천 목록(`RecommendedBotRules`: GPTBot·CCBot·Bytespider 같은 AI 수집 봇과 AhrefsBot·SemrushBot 같은 SEO 분석 봇, 검색 엔진 제외)은 화면의 "추천 목록 넣기" 버튼이 입력 칸에 없는 줄만 더할 뿐이고, 저장해야 적용됩니다(기본 차단 아님).
- 규칙별 차단 수와 마지막 시각은 서버 메모리에만(`BlockedAgentCounts`, 서버마다, 재시작하면 0). 저장은 `BotBlockAdminService`가 `SiteSettingService`로 바뀐 값만(`SITE_SETTING_UPDATE`, 값은 기록하지 않음), 규칙 캐시 `javaboard.settings.cache-ttl`(60초, 저장하면 비움). 설정을 읽지 못하면 아무도 막지 않습니다.
- `/llms.txt`(사용자 요청 2026-12-28, [llmstxt.org](https://llmstxt.org) 형식: 마크다운, 첫 줄은 `# 사이트 이름`): AI에게 하는 사이트 소개. 설정 `seo.llms_txt`(`service/mcp/LlmsTxt`, 사이트 설정 화면에서 바꿈, 10,000자)의 글을 `LlmsTxtController`가 냄. 비우면 404.
  - `{사이트 이름}`, `{사이트 설명}`, `{게시판 목록}`은 볼 때마다 채움. 게시판은 누가 열든 비회원에게 목록이 보이고 AI 허용 게시판(`mcp_open`)인 것만(`McpBoards.listed`, 메모리에서 읽어 쿼리 없음).
  - 막은 User-Agent에는 다른 화면처럼 403(robots.txt·ads.txt와 다름). robots.txt와 llms.txt, ads.txt의 답은 `controller/site/PlainTextFile`.
- 구성: 봇 차단·User-Agent 통계(`service/block`, `service/analytics`, `domain/analytics/UserAgentDailyStat`, 관리자 `controller/admin/block`·`controller/admin/analytics`, 필터 `security/UserAgentFilter`, 공개 `controller/site/RobotsTxtController`): 차단 규칙(사이트 설정 목록) `UserAgentRules`, 규칙별 차단 횟수(메모리) `BlockedAgentCounts`, robots.txt `RobotsTxt`, 관리자 저장 `BotBlockAdminService`, User-Agent별 요청 집계(메모리 → 1분마다 묶음으로 `UpdateOrInsert.applyAll`) `UserAgentCounter`·`UserAgentAddressCounter`(IP마다), 관리자 통계 조회 `UserAgentStatsQueryService`·`service/agentview`.
  - 필터는 IP 차단 다음에 돌고 관리자 영역은 건너뜀.
  - 통계 화면의 달 선택은 `dto/common/StatsMonth`(방문자 통계와 공용), 한 줄에 하나인 설정 목록 읽기는 `service/settings/SettingLines`(신고 항목과 공용), 해시 키는 `domain/common/Sha256`
