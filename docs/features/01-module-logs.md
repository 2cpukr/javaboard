# 모듈이 따로 남기는 기록 (Module logs)

- 사용자 결정(2026-12-23): 쇼핑몰처럼 따로 관리하는 모듈의 기록은 사이트 기록과 섞지 않습니다. 모듈이 `service/modulelog/ModuleLogs` 빈을 더하면, 코어가 그 모듈의 주소와 정기 작업에 대해 적던 것을 모듈에 넘기고 코어의 테이블·관리자 알림에는 남기지 않습니다. 빈이 없는 사이트에서는 아무것도 바뀌지 않습니다.
- 넘기는 것(`ModuleLogRecord.Kind`): 서버 오류(`ServerErrorLog`), 없는 주소(`NotFoundCounter`, IP마다 센 수), 공격 시도(`AttackCounter`, IP와 종류마다 센 수), 로그인 성공·실패와 거부된 요청(`AuditRecorder.recordLoginSuccess`·`recordSecurityFailure`), 스로틀링(`RateLimitRecorder`), 느린 쿼리(`SlowQueryLog`), 정기 작업 결과(`ScheduledJobWatch`, 코어처럼 실패한 것과 날짜로 도는 것만). 내용은 코어가 적던 칸 그대로이고 쿼리 문자열·요청 본문·자격 증명은 없습니다. 1분 한도와 IP마다 한도도 코어와 같습니다.
- 누구 것인지(`ModuleLogRouter`): 요청이면 `ownsPath(경로)`, 모듈 관리자 입구(`AdminEntrance`)로 온 요청이면 `ownsPath("/<입구>")`(비밀 경로는 넘기지 않음), 정기 작업이면 클래스의 패키지(`jobPackage()`). 느린 쿼리는 쿼리를 돌린 스레드에서 정합니다.
- 코어에 남는 것: `/login`·`/admin/login`의 로그인(사이트 계정), 하루 방문자 수처럼 주소를 남기지 않는 통계, 애플리케이션 로그.
- 모듈이 할 일: 자기 관리자에게 알리기(오류·작업 실패의 코어 알림은 나가지 않음), 보관 기간과 지우기, 회원 파기 때 정리(`MemberDataCleaner`). 로그인 실패가 많은지 보는 감시(`SignInFailureWatch`)는 모듈의 `signInFailuresSince`도 더해 셉니다. `write`가 던진 예외는 애플리케이션 로그에만 남고 요청은 그대로 진행됩니다.
- 테스트 `ModuleLogsWebTest`. 쓰는 곳: javashop `ShopModuleLogs`.
