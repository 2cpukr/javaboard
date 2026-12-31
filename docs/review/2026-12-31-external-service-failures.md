# 외부 서비스 장애와 의존성 격리 검토

**결정 완료, E02·E01·N1·E05를 고침** · 2026-12-31 · 리뷰 PR [#928](https://github.com/2cpukr/javaboard/pull/928)(닫음) · [최초 검토 d6e8d82c4](https://github.com/2cpukr/javaboard/commit/d6e8d82c4938c6de930d1bf309546890accb6c33) · [등록 전 확인 9dea416c9](https://github.com/2cpukr/javaboard/commit/9dea416c9f616e124e7265164db500978426d514)

**E02를 먼저 검토할 것을 권한다.** AI가 이전 글을 검사하는 사이 작성자가 글을 고치면, 이전 판정으로 수정본이 잠길 수 있다. E01처럼 외부 응답이 늦어지면 그 사이 글이 바뀔 가능성도 커진다. 두 문제는 각각 검증해야 한다.

| 항목 | 관찰 | 영향 | 검토자 권고 |
|---|---|---|---|
| [E01](#e01) | AI 응답 본문을 기다리며 40초 초과 | 높음 | 본문까지 전체 대기 시간 제한 |
| [E02](#e02) | 수정 전 판정으로 수정본이 잠기고 재검사 생략 | 높음 | 판정 적용 전 검사 대상 재확인 |
| [E03](#e03) | Redis 지연이 접속자 집계를 거쳐 페이지 응답에 영향 | Redis 사용 시 높음 | 도입 시 대기 및 재접속 제한 |
| [E04](#e04) | 링크 요약과 자세히 보기의 하루 한도 동시 초과 | 중간 | 집계 기준 결정 후 한도 확보 방식 개선 |
| [E05](#e05) | 만료 기기와 일시 실패 기기가 섞이면 푸시 재시도 누락 | 중간 | 결과 조합에 따라 재시도 판단 |
| [E06](#e06) | 관리자 시험 발송이 DB 트랜잭션 안에서 대기 | 낮음 | 관련 작업 때 검토 |

## E01

### 응답 본문이 늦으면 40초를 넘어도 다음 AI로 넘어가지 않는다

최초 검토 이후 AI 통신이 [AiHttp](https://github.com/2cpukr/javaboard/blob/9dea416c9f616e124e7265164db500978426d514/src/main/java/com/javaboard/service/ai/AiHttp.java#L15-L55)로 모였다. [채팅](https://github.com/2cpukr/javaboard/blob/9dea416c9f616e124e7265164db500978426d514/src/main/java/com/javaboard/service/ai/AiService.java#L127-L135)과 [임베딩](https://github.com/2cpukr/javaboard/blob/9dea416c9f616e124e7265164db500978426d514/src/main/java/com/javaboard/service/ai/AiEmbedding.java#L65-L78)이 같은 전송 코드를 사용한다. 연결 제한은 5초이고 요청에는 40초를 지정한다. [AiChat](https://github.com/2cpukr/javaboard/blob/9dea416c9f616e124e7265164db500978426d514/src/main/java/com/javaboard/service/ai/AiChat.java#L126-L142)은 첫 서비스의 실패를 받은 뒤 대체 서비스를 시도한다.

**재현** Java 25에서 로컬 HTTP 서버가 200 헤더와 본문 첫 바이트를 보낸 뒤 42.5초 후 나머지를 보내게 했다. 최초 검토에서 `AiService`는 42.528초 뒤 응답을 받았다. 등록 전 최신 `AiHttp.send`로 다시 시험했을 때 40초 제한을 넘겨 **42.517초 뒤 HTTP 200**으로 끝났다. 대체 서비스 전환은 이 시험에서 직접 실행하지 않았다.

한 요청이 멈춰 있으면 [같은 종류의 발송 작업](https://github.com/2cpukr/javaboard/blob/9dea416c9f616e124e7265164db500978426d514/src/main/java/com/javaboard/service/outbox/OutboxQueue.java#L146-L161)이 다음 묶음으로 넘어가지 못할 수 있다. 독자가 직접 여는 [한국어로 자세히 보기](https://github.com/2cpukr/javaboard/blob/9dea416c9f616e124e7265164db500978426d514/src/main/java/com/javaboard/service/linksummary/LinkDetails.java#L57-L88)도 응답을 기다린다. 다른 종류의 발송 작업은 별도 실행 경로를 쓴다.

**제안과 검증** [PageReader](https://github.com/2cpukr/javaboard/blob/9dea416c9f616e124e7265164db500978426d514/src/main/java/com/javaboard/service/linksummary/PageReader.java#L124-L143)의 전체 응답 대기 및 취소 방식을 참고한다. 정상 응답, 헤더 지연, 본문 중간 중단, 시간 초과 후 취소, 두 번째 AI 전환을 확인한다. 서비스별 제한과 독자가 기다릴 총시간도 구분한다. Firebase·Telegram·GitHub 인증·Turnstile은 유사한 HTTP 호출을 찾아본 범위이며 같은 현상을 각각 재현하지는 않았다.

## E02

### 검사 중 수정한 글이 이전 판정으로 비밀글이 된다

[AdCheck](https://github.com/2cpukr/javaboard/blob/9dea416c9f616e124e7265164db500978426d514/src/main/java/com/javaboard/service/adcheck/AdCheck.java#L25-L31)는 저장할 때 글 번호를 대기열에 넣는다. [AdChecker](https://github.com/2cpukr/javaboard/blob/9dea416c9f616e124e7265164db500978426d514/src/main/java/com/javaboard/service/adcheck/AdChecker.java#L60-L82)는 검사할 내용을 읽은 뒤 트랜잭션을 끝내고 AI에 묻는다. [AiReports](https://github.com/2cpukr/javaboard/blob/9dea416c9f616e124e7265164db500978426d514/src/main/java/com/javaboard/service/report/AiReports.java#L54-L72)는 결과를 적용할 때 글의 존재와 기존 AI 신고를 확인하지만, 현재 내용이 검사한 내용과 같은지는 확인하지 않는다.

| 순서 | 시험 동작 | 확인한 결과 |
|---|---|---|
| 1 | 광고 검사를 켠 게시판에서 글 작성 후 첫 AI 응답 보류 | 최초 글의 검사가 시작됨 |
| 2 | 같은 글의 본문을 일반 내용으로 수정 | 수정본 저장 및 화면 반영 확인 |
| 3 | 최초 검사에 99점 반환, 이후 호출은 0점으로 응답하도록 설정 | 수정본이 AI 판정으로 잠김 |
| 4 | 검사 대기열이 비면 방문자로 조회 | HTTP 403, AI 호출은 총 1회 |

등록 전 최신 코드에서도 수정 직후 방문자 조회가 **HTTP 200에서 이전 판정을 반영한 뒤 403으로** 바뀌었다. 작성자 화면의 AI 잠금 표시와 AI 호출 1회를 확인했다. 기존 신고가 있으면 수정본 검사도 생략한다. [AI로 잠긴 글](../features/05-ad-check.md)은 작성자가 직접 해제하거나 수정할 수 없어 관리자의 판단이 필요하다.

**제안과 검증** AI를 기다리는 동안 DB 연결을 놓는 구조는 유지한다. 결과를 적용하는 트랜잭션에서 검사한 내용 또는 버전과 현재 글의 일치 여부를 확인한다. 변경된 경우 옛 판정을 폐기하고 최신 글이 검사되는지 확인한다. 비교 직후의 동시 수정도 검토한다. 글을 고치지 않은 경우, 비밀글 전환·삭제, 이미 관리자가 처리한 신고가 있는 경우도 확인한다. [관리자가 처리한 글을 다시 신고하지 않는 정책](../features/05-ad-check.md)과 구분한다.

## E03

### 선택 기능인 Redis가 느리면 사이트 요청도 기다린다

[기본 접속자 저장소](https://github.com/2cpukr/javaboard/blob/9dea416c9f616e124e7265164db500978426d514/src/main/resources/application.yml#L197-L199)는 DB다. Redis를 선택한 경우 [사이트 화면 요청](https://github.com/2cpukr/javaboard/blob/9dea416c9f616e124e7265164db500978426d514/src/main/java/com/javaboard/controller/site/CurrentVisitorsAdvice.java#L25-L33)에서 [접속 기록과 현재 인원 조회](https://github.com/2cpukr/javaboard/blob/9dea416c9f616e124e7265164db500978426d514/src/main/java/com/javaboard/service/presence/CurrentVisitors.java#L84-L137)를 순서대로 한다. 저장 실패 시 최근 기록 시각이 갱신되지 않고, 조회 실패 시 이전 캐시 시각도 그대로여서 다음 요청이 다시 기다릴 수 있다.

**재현** 접속을 받은 뒤 950ms 동안 응답 없이 대기하고 연결을 닫는 로컬 모의 서버를 사용했다. 접속자 처리 두 번에 각각 1,920ms와 1,909ms가 걸렸고, 한 번에 연결을 두 번씩 시도했다. 시험 환경의 Redis 명령 제한은 60초였다. 측정한 시간은 `CurrentVisitors.visit`에 걸린 시간이다. 운영 페이지 전체 지연이나 60초 대기를 측정한 값은 아니다.

**제안과 검증** Redis를 쓰는 사이트는 연결과 명령 대기 시간을 짧게 제한하고 실패 직후에는 일정 시간 마지막 집계 값을 사용하는 방법을 검토한다. 연결 거부, 연결 후 무응답, 복구를 구분해 응답 시간과 집계 재개 여부를 확인한다. [기존 테스트](https://github.com/2cpukr/javaboard/blob/9dea416c9f616e124e7265164db500978426d514/src/test/java/com/javaboard/service/presence/RedisPresenceSwitchTest.java)는 연결 거부 시 화면이 열리는지 확인한다. 기본 DB 설치에서는 우선순위를 낮춘다.

## E04

### 서로 다른 링크 요청이 남은 한도를 동시에 사용한다

[LinkSummaryBudget](https://github.com/2cpukr/javaboard/blob/9dea416c9f616e124e7265164db500978426d514/src/main/java/com/javaboard/service/linksummary/LinkSummaryBudget.java#L27-L31)은 저장된 요약의 `askedAt`과 상세 결과의 `triedAt`을 기준으로 합산한다. [요약 작업](https://github.com/2cpukr/javaboard/blob/9dea416c9f616e124e7265164db500978426d514/src/main/java/com/javaboard/service/linksummary/LinkSummaryWriter.java#L70-L97)과 [자세히 보기](https://github.com/2cpukr/javaboard/blob/9dea416c9f616e124e7265164db500978426d514/src/main/java/com/javaboard/service/linksummary/LinkDetails.java#L73-L97)는 호출 전에 한도를 확인하고 결과는 나중에 저장한다. 주소별로 같은 요청을 합치는 처리는 서로 다른 주소에는 적용되지 않는다.

**재현** 일일 한도를 1로 두고 서로 다른 링크 두 개의 상세 요청을 동시에 시작했다. 두 요청이 모두 AI에 도착할 때까지 응답을 보류했다. 모의 AI 호출 2회와 모의 저장소의 저장 호출 2회를 확인했다. 실제 청구액은 측정하지 않았다.

**결정할 사항** 하루 한도가 AI 호출 시도, 처리한 주소, 생성된 결과 중 무엇을 제한하는지 정한다. 원문을 못 읽어도 상세 조회 시도가 저장될 수 있고, AI 장애로 저장하지 않고 끝나는 경로도 있다. 한도를 엄격히 지켜야 한다면 [광고 검사 한도](https://github.com/2cpukr/javaboard/blob/9dea416c9f616e124e7265164db500978426d514/src/main/java/com/javaboard/service/adcheck/AdCheckBudget.java#L28-L47)처럼 호출 전에 남은 수량을 원자적으로 확보하는 방식을 검토한다. 재시도·대체 AI·원문 조회 실패 시 차감 기준과 동시 요청 시 결과를 시험한다.

## E05

### 한 기기는 만료되고 다른 기기는 일시 실패하면 아무도 받지 못한다

[AppPushService](https://github.com/2cpukr/javaboard/blob/9dea416c9f616e124e7265164db500978426d514/src/main/java/com/javaboard/service/app/push/AppPushService.java#L127-L139)는 `FAILED` 이외의 결과가 하나라도 있으면 전송 완료로 본다. 따라서 `GONE`도 성공처럼 처리된다. [PushOutboxHandler](https://github.com/2cpukr/javaboard/blob/9dea416c9f616e124e7265164db500978426d514/src/main/java/com/javaboard/service/app/push/PushOutboxHandler.java#L30-L36)가 정상 반환하면 [대기열에서 삭제](https://github.com/2cpukr/javaboard/blob/9dea416c9f616e124e7265164db500978426d514/src/main/java/com/javaboard/service/outbox/OutboxQueue.java#L174-L185)한다.

**재현** 기기 두 개를 등록한 상황에서 모의 전송 결과를 만료와 일시 실패로 설정했다. 만료된 등록은 정리됐지만 발송 핸들러가 정상 종료했다. 두 기기가 모두 일시 실패하면 재시도에 필요한 예외가 발생했다.

| 결과 조합 | 권장 처리 |
|---|---|
| 모두 만료 | 등록 정리 후 종료 |
| 모두 일시 실패 | 재시도 |
| 만료와 일시 실패만 있음 | 만료 등록 정리 후 남은 기기에 재시도 |
| 한 대 이상 성공 | 현행 유지. 이미 받은 기기의 중복 알림 방지 |

**검증 기준** 위 네 조합에 대해 실제 성공 유무, 만료 등록 정리, 대기열 재시도 여부를 함께 확인한다. 앱 안의 알림 기록과 기기 푸시 전송은 구분한다.

## E06

### 관리자 시험 발송이 외부 응답을 기다리는 동안 트랜잭션이 유지된다

[시험 메일](https://github.com/2cpukr/javaboard/blob/9dea416c9f616e124e7265164db500978426d514/src/main/java/com/javaboard/service/mail/MailAdminService.java#L81-L105)과 [시험 Telegram](https://github.com/2cpukr/javaboard/blob/9dea416c9f616e124e7265164db500978426d514/src/main/java/com/javaboard/service/emergency/EmergencyAlertAdminService.java#L137-L149)은 트랜잭션 안에서 DB를 사용하고 외부 응답을 기다린다. 시험 발송 간격은 각각 10초와 5초로 제한된다. 일반 회원 메일과 긴급 알림은 별도 전송 경로를 쓴다.

**코드 검토 의견** 관리자 전용이고 사용 빈도가 제한되므로 보류 가능하다. 관련 화면을 변경할 때만 발송 중 DB 연결 점유 시간을 재고, 외부 호출을 분리하더라도 감사 기록의 트랜잭션 규칙과 성공·실패 표시가 유지되는지 확인한다. 실제 연결 풀 고갈은 재현하지 않았다.

## 검증 범위

- 최초 검토에서 관련 기존 테스트 22개 클래스 128건 통과. 별도 시험 5건으로 E01~E05의 현상을 확인했다. 임시 시험은 관찰한 문제를 재현하는 목적이며 저장소에 추가하지 않았다.
- 등록 전 최신 코드에서 E01·E02를 다시 시험했다. E03~E06의 관련 구현을 대조했다. 실제 운영 서버, 외부 유료 API, 전체 CI를 대상으로 시험하지 않았다.
- 서버 한 대를 전제로 [발송 종류별 대기열과 재시도](https://github.com/2cpukr/javaboard/blob/9dea416c9f616e124e7265164db500978426d514/src/main/java/com/javaboard/service/outbox/OutboxQueue.java#L32-L52), [DB 감시 전용 스레드](https://github.com/2cpukr/javaboard/blob/9dea416c9f616e124e7265164db500978426d514/src/main/java/com/javaboard/config/SchedulingConfig.java#L12-L26)는 유지할 것을 권한다.

## 교차 검토 (Claude)

[PR 댓글](https://github.com/2cpukr/javaboard/pull/928#issuecomment-8239636607)에 항목마다 재현 결과, 가능성, 고치는 방법과 부작용을 적었다. 2cpu-custom에는 AI·푸시·Redis·메일 발송 코드가 없어 모두 코어의 문제다. 새로 확인한 것만 옮긴다.

- **E01**: DeepSeek은 바쁠 때 일반 요청에 빈 줄을 계속 보낸다고 [문서](https://api-docs.deepseek.com/quick_start/rate_limit)에 적혀 있다. 이때 헤더는 이미 와 있어 40초 제한이 듣지 않고 둘째 AI로도 넘어가지 않았다(46초 늦춘 본문을 46.7초 기다림). 임베딩도 같다.
- **E02**: 수정본 검사 누락은 옛 점수가 신고 기준 이상일 때만 생긴다. 일반 글로 통과한 뒤 광고로 고치는 우회는 이미 막혀 있다.
- **N1**(새로 찾음): 광고 검사는 AI에 묻기 전에 하루 한도를 하나 쓰고, AI가 답하지 않아도 돌려주지 않았다. 대기열이 다섯 번까지 다시 하므로 글 하나가 한도 5개를 쓴다. 기본 한도 500이면 장애 중의 글 100개로 끝나고, AI가 돌아와도 자정까지 새 글을 검사하지 않는다.
- **E03**: 실제 Redis를 멈춰 세우면 기본 설정에서 65초가 지나도 기다렸다. 제한을 1초로 줄여도 연결 시도가 한 번에 하나씩이라 8명이 동시에 오면 8.8~16.5초 걸렸다.
- **E05**: 만료 등록은 한 번에 지워지고 앱 안의 알림은 남아 심각성은 낮다.

## 최종 결정

2026-12-31 메인테이너 결정: **E02, E01, N1, E05를 고치고 E03, E04, E06은 그대로 둔다.**

- **E02**: AI의 답을 적용하기 직전에 글을 잠그고(수정과 같은 잠금 `lockOnBoard`) 다시 읽어, AI에 보낸 제목·본문·링크와 같을 때만 신고하거나 닫는다. 다르면 버린다. 수정할 때 넣은 검사가 대기열에 있어 수정본은 따로 검사된다. 기다리는 사이 비밀글이 됐거나 게시판이 검사를 껐으면 아무것도 하지 않는다.
- **E01**: 40초를 본문까지의 제한으로 바꾼다. 같은 코드가 네 곳(`PageReader`, `ThemeImport`, `TiktokShortLinks`, `ProductLinks`)에 있어 `service/web/WholeAnswer`로 모은다. 끊은 요청도 AI 회사가 요금을 셀 수 있다. Firebase·Telegram·GitHub·Turnstile은 본문을 늦게 보낸다는 근거가 없어 고치지 않는다.
- **N1**: AI가 답하지 않은 검사는 하루 한도에서 돌려준다("AI 답 보기"와 같은 기준). AI가 거절한 것은 다시 묻지 않으므로 센 채로 둔다.
- **E05**: 한 대도 받지 못했고 일시 실패한 기기가 있으면 다시 보낸다. 한 대라도 받았으면 다시 보내지 않는 것은 그대로다(두 번 울리지 않게).
- **E03**: 고치지 않는다. Redis는 서버 여러 대로 접속자를 셀 때만 쓰는 선택 기능이고 서버 한 대에는 영향이 없다. Redis를 켜기로 하면 시간 제한과 실패 뒤 잠깐 쉬기를 함께 넣는다(시간 제한만으로는 부족).
- **E04**: 현행 유지. 한도가 거의 찬 순간에 동시에 처리 중이던 수만큼만 넘고, 이 한도는 비용이 크게 나가지 않게 막는 어림 값이다.
- **E06**: 보류. 관리자 시험 단추에만 해당한다.

## 구현·검증 결과

- 개선 PR: [#936](https://github.com/2cpukr/javaboard/pull/936). 작업 기록: [2026-12-31-external-service-failures.txt](../prompts/2026-12-31-external-service-failures.txt). 스키마·설정·화면은 바뀌지 않았다.
- 새 테스트: `WholeAnswerTest`(본문이 끝나지 않는 응답을 끊고 연결을 닫음), `AiServiceTest`(본문이 늦으면 `Unavailable`), `AdCheckWebTest`(묻는 사이 고친 글, 이름만 바뀐 게시판, 답하지 않은 검사의 한도), `AppPushRetryTest`(기기 결과의 조합).
- 교차 검토 때 가짜 AI 서버로 실제 40초 제한에서 끊기고 둘째 AI가 답하는 것을 확인했다. 실제 AI 서비스, Firebase, 운영 서버에서는 확인하지 않았다.
