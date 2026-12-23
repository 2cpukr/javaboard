# 오류 기록 (Error records)

- V47 `error_logs`·`not_found_logs`, PostgreSQL은 V48(`db/vendor/postgresql`)이 둘 다 월별 파티션으로(`error_logs`는 `created_at`, `not_found_logs`는 `month_start`). 보관은 `log.error_retention_months`(기본 24, 12~120, 둘 다, `service/errorlog/ErrorLogRetention`이 `RetainedLogs`로 더함, 사용자 결정 2026-12-20)이고 매월 15일 `LogRetention`이 지난 파티션을 지웁니다("DB 파티션"에서 손으로 지울 수도 있음). H2·MariaDB에는 파티션이 없습니다.
- 서버 오류(500): `RestExceptionHandler`(범위 없는 `@RestControllerAdvice`라 화면·API 모두)가 잡은 예외와, 컨트롤러 밖(필터, 화면 템플릿을 쓰는 중)에서 난 예외(`UncaughtErrorFilter`, 모든 요청의 첫 필터)를 `ServerErrorLog`가 기록합니다. 애플리케이션 로그에는 `서버 오류 500: <메서드> <경로> user=<회원 id> ip=<주소>`와 스택 트레이스, DB에는 메서드·경로(쿼리 문자열 없음, 300자)·회원·IP·User-Agent·예외 종류·메시지(1,000자)·스택 트레이스(20,000자).
- 요청 탓인 오류는 500이 아님(보안 점검 2026-12-20, `UncaughtErrorFilter.requestFault`, `RequestFaultTest`): 풀 수 없는 주소·폼 인코딩(`?q=%ff`, Tomcat `InvalidParameterException`)은 400, 같은 세션의 두 요청(더블 클릭)이 새 세션 값을 동시에 넣다 부딪힌 것(`SPRING_SESSION_ATTRIBUTES` 중복 키)은 409로 답하고 오류 기록·관리자 알림을 남기지 않습니다(누구나 보내 알림을 울리고 기록 한도를 채울 수 있었음).
  - 방문자가 준 주소로 보내는 리다이렉트는 `"redirect:" + 값` 대신 `RedirectView`에 `setExpandUriTemplateVariables(false)`를 씁니다(`ChallengeController.back`, `BoardErrorAdvice`의 옮긴 글 주소): 뷰 이름의 `{x}`는 채울 변수로 읽혀 값이 없으면 500이 됩니다.
  - 추천·비추천 더블 클릭(중복 키, 먼저 지워진 행)은 `ArticleVoteService`가 409 "이미 처리된 추천입니다."로 답합니다(수는 한 번만 바뀜).
  - 이미 있는 표는 잠가 읽어(`ArticleVoteRepository.findOneForUpdate`, `FOR UPDATE`) 같은 회원의 동시 요청(두 탭, 스크립트)이 차례로 처리되므로, 추천된 글에 비추천을 한꺼번에 여러 번 보내도 수가 기록과 어긋나지 않습니다(예전에는 추천 수가 -1까지 내려감).
  - 한 요청은 한 번만, 1분에 `javaboard.error-log.max-per-minute`(60)건까지만 DB에 둡니다(넘으면 애플리케이션 로그만). 브라우저가 응답 중에 떠난 것(`DisconnectedClientHelper`)은 오류가 아닙니다.
  - 저장은 별도 트랜잭션(`ServerErrorWriter`, `REQUIRES_NEW`)이고 실패해도 응답은 그대로입니다. 완전 삭제된 회원은 `user_id`만 비웁니다(`ServerErrorMemberCleaner`).
- 401·403은 보안 로그(`security_audit_logs`)에 이미 있어 다시 남기지 않습니다(사용자 결정). 400·409 같은 입력 오류는 남기지 않습니다.
- 없는 주소(404): 컨트롤러도 파일도 없는 주소만 셉니다. 없는 글·게시판처럼 주소는 있는데 내용이 없는 404는 세지 않습니다.
  - 로그인한 사람은 `NoResourceFoundException`에서(`RestExceptionHandler.handleNoResourceFoundException`), 로그인하지 않은 사람은 `security/UnknownAddresses` 필터(세 보안 체인의 인가 필터 바로 앞)에서 셉니다.
  - `UnknownAddresses`: 체인이 이미 거부한 요청이고 그 주소에 컨트롤러 매핑이 없으면 "먼저 로그인"(로그인 화면·401) 대신 404를 줍니다(사용자 결정; 전에는 비회원의 없는 주소가 모두 로그인 화면으로 가서 크롤러가 드러나지 않았음). 거부된 요청에만 작동해 아무것도 열지 않고, 있는 화면은 지금처럼 로그인으로 보냅니다. 파일은 찾아보지 않아 거부된 파일 요청은 있든 없든 404입니다.
  - `NotFoundCounter`가 IP·달(저장 시간대)마다 횟수·마지막 경로·User-Agent·처음·마지막 시각을 메모리에 모았다가 `javaboard.not-found.flush-interval`(60초)마다와 정상 종료 때 `UpdateOrInsert`로 더합니다(IP·달마다 한 행, `uq_not_found_logs_ip_month`). 두 번 쓰기 사이 IP가 10,000개를 넘으면 새 IP는 세지 않습니다. 화면 수는 최대 1분 늦습니다.
- 관리자 "오류 기록"(`/admin/error-logs`, 메뉴 `error-logs`, 그룹 차단): "서버 오류 (500)"(최신순, 목록은 스택 트레이스를 빼고 요약 칸만 읽고(`ServerErrorRepository.findSummaries`), 스택 트레이스는 펼칠 때 `GET /api/admin/error-logs/{id}/stack-trace`(`ErrorLogApiController`, 없는 기록 404)로 한 건만 읽음)와 "없는 주소 (404)"(`?view=not-found&month=yyyy-MM`, 횟수 많은 순, 지금 IP 차단에 걸리면 "차단됨"), 401·403은 보안 로그 링크.
  - 닉네임과 IP는 가려 보내고 "개인정보 보기"로 한 줄씩 봅니다([감사 로그](01-audit-logging.md)).
  - "차단"은 그 IP 하나를 IP 차단에 등록합니다(기록 번호로, `POST /api/admin/ip-blocks/recorded`, [IP 차단](04-ip-blocks.md); 사유 "없는 주소(404) 반복", 기한 없음; IP 차단 메뉴의 관리 권한이 필요하고 감사 `IP_BLOCK_CREATE`). 자동 차단은 없습니다(사용자 결정).
- 구성: `domain|repository|dto/errorlog`, `service/errorlog`(`ServerErrorLog`, `ServerErrorWriter`, `NotFoundCounter`, `RequestOrigin`, `ErrorLogQueryService`, `ServerErrorMemberCleaner`), `security/UnknownAddresses`, `security/UncaughtErrorFilter`, 관리자 `controller/admin/errorlog`(화면 `ErrorLogPageAdminController`, API `ErrorLogApiController`), `admin/error-logs.html`, `admin/error-logs-ui/error-logs.js`.
