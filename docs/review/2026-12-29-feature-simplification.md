# 불필요한 기능과 과도한 설계 검토

**구현 완료(R01·R02·R05)** · 2026-12-29 · [javaboard 0.7.03-beta (#854)](https://github.com/2cpukr/javaboard/commit/ba9866e72b74e984bcf706055529e4389defc12d) · [2cpu-custom #114](https://github.com/2cpukr/2cpu-custom/commit/0b8339924872aadd81360412ea3a3da8990c70e7)

**R01과 R02를 먼저 검토할 것을 권한다.** 처리 대상이 없는 정기 작업 세 개가 각각 매분 결과를 남긴다. 관리자 대시보드에서 사용하지 않게 된 회원 수 집계도 계속 실행된다. 두 항목 모두 이용자가 쓰는 기능을 유지하면서 저장과 집계를 줄일 여지가 있다.

| 항목 | 확인한 현상 | 권고 |
|---|---|---|
| [R01](#r01) | 매분 실행하는 세 작업이 처리할 일이 없어도 성공 기록을 저장 | 우선 개선 |
| [R02](#r02) | 관리자 대시보드 교체 후에도 이전 회원 수 집계가 남음 | 별도 집계 제거 검토 |
| [R03](#r03) | 회원순위 표시를 꺼도 지난주·지난달 집계는 실행 | 다시 켤 때의 동작 결정 |
| [R04](#r04) | 최고 관리자 설정 326개 중 102개는 링크를 따라가서 수정 | 화면 개편 시 검토 |
| [R05](#r05) | 운영 코드에서 호출을 찾지 못한 메서드와 사용하지 않는 화면 값 | 관련 작업 때 정리 |
| [R06](#r06) | 선택적 저장소와 사이트 확장 구조 등 | 현행 유지 |

## R01

### 처리할 일이 없는 정기 작업의 성공 기록

코어 63개 클래스에 `@Scheduled`가 68곳 있다. 이 중 다음 세 작업은 기본 설정에서 1분마다 실행된다.

| 작업 | 매분 실행 시각 | 하루 예정 횟수 |
|---|---:|---:|
| [약관 예약 게시](../../src/main/java/com/javaboard/service/policy/PolicyScheduleJob.java#L22-L26) | 0초 | 1,440 |
| [투표 마감 알림](../../src/main/java/com/javaboard/service/poll/PollCloseNotices.java#L50-L64) | 15초 | 1,440 |
| [나눔 추첨](../../src/main/java/com/javaboard/service/giveaway/GiveawayDraw.java#L79-L97) | 30초 | 1,440 |

[ScheduledJobWatch](../../src/main/java/com/javaboard/service/system/ScheduledJobWatch.java#L56-L84)는 cron으로 실행된 작업의 결과를 저장한다. 세 작업에 처리할 자료가 없는 시험 DB에서 감시기의 시작·종료 콜백 사이에 실제 메서드를 한 번씩 호출했다. `job_runs` 행이 **3건 증가**했다.

[운영 문서](../features/08-system-status.md#L17-L18)는 몇 분마다 도는 작업은 기록하지 않고 하루 몇 줄만 남아 보관 기간을 두지 않는다고 설명한다. 기본 일정으로 서버 한 대가 빠짐없이 실행하면 세 작업만으로 하루 4,320건, 30일 129,600건, 365일 1,576,800건, 5년 7,884,000건이다. 이는 일정에 따른 계산이며 실제 운영 건수나 디스크 사용량은 측정하지 않았다.

**제안** 실패와 실제 처리 결과는 보존한다. 세 작업의 처리 건수가 0인 성공은 생략하거나 요약한다. 관리자가 실행 누락과 대상 없음의 차이를 확인할 수 있도록 최근 실행 시각을 유지한다. 각 작업의 내부에서 예외를 잡고 계속 진행하는 경우도 있으므로, 정상 반환만으로 처리할 일이 없었다고 판정하지 않는다. 기존 기록의 보관 기간은 별도로 결정한다.

**검증 기준** 대상 없음, 정상 처리, 일부 실패, 전체 실패를 각각 확인한다. 실패 기록과 기존 알림이 사라지지 않고, 관리자 화면에서 최근 실행 여부를 알 수 있어야 한다. 운영 문서의 기록 기준도 맞춘다.

## R02

### 현재 접속 회원 수를 따로 세는 경로

[대시보드 변경 이력](https://github.com/2cpukr/javaboard/commit/40d0c01023674c7b8f19154d3908b4723585ab6c)에서 기존 `currentMembers()` 호출이 사라졌다. [현재 대시보드](../../src/main/java/com/javaboard/controller/admin/dashboard/AdminDashboardController.java#L96-L100)는 [CurrentVisitorList.counts()](../../src/main/java/com/javaboard/service/online/CurrentVisitorList.java#L88-L93)로 회원·비회원·봇·MCP 수를 구한다. 코어와 2cpu-custom 운영 코드에서 예전 회원 수의 소비처를 찾지 못했다.

| 경로 | 남아 있는 처리 | 보존할 기능 |
|---|---|---|
| [DB](../../src/main/java/com/javaboard/repository/presence/CurrentVisitorRepository.java#L17-L21) | 전체 수를 읽는 한 쿼리에서 회원 수까지 조건부 합산 | 공개 접속자 합계와 최대 동시접속 |
| [Redis](../../src/main/java/com/javaboard/service/presence/RedisPresenceStore.java#L24-L48) | 회원 전용 정렬 집합에 추가·집계·만료 처리 | 전체 접속자 정렬 집합 |
| [관리자 목록](../../src/main/java/com/javaboard/service/online/CurrentVisitorList.java#L115-L122) | 서버 메모리의 방문자와 MCP 호출자를 구분 | 종류별 수와 목록 |

**제안** [이전 집계의 회원 수](../../src/main/java/com/javaboard/service/presence/CurrentVisitors.java#L120-L140)만 제거한다. DB에서는 쿼리 한 번 안의 계산이 줄고, Redis를 쓰는 사이트에서는 회원 전용 집합 관리가 줄어든다. 공개 합계와 관리자 목록은 집계 대상이 서로 다르므로 유지한다.

**검증 기준** 동일 회원의 여러 기기, 비회원, 봇, MCP, 일별 최대 접속 수를 확인한다. 외부 사이트에서 공개 메서드를 사용하는지 먼저 확인한다. 회원 키 형식을 바꿀 경우 전환 중 같은 사람이 두 번 집계될 수 있으므로 기존 키 유지와 Redis의 옛 회원 집합 정리 방법을 함께 검토한다.

## R03

### 순위를 끈 사이트에서도 집계가 계속된다

[RankingSettings](../../src/main/java/com/javaboard/service/ranking/RankingSettings.java#L13-L24)는 `ranking.size=0`이면 페이지·아이콘·앱 목록을 숨긴다. [RankingBuilder](../../src/main/java/com/javaboard/service/ranking/RankingBuilder.java#L49-L82)는 매시 10분에 지난주와 지난달을 확인하며 아직 집계하지 않은 기간만 계산한다. 표시 인원과 무관하게 최대 100등까지 저장해 나중에 표시 인원을 늘릴 수 있다.

시험 회원의 공개 글 한 건을 지난주로 설정하고 순위를 껐다. 회원의 `/rankings` 요청은 404였다. `countFinished()` 호출 후 집계 기간이 두 건 생성됐고 해당 회원의 순위 행은 0건에서 1건이 됐다.

**결정할 사항** 0이 화면 숨김을 뜻하면 현행 유지가 합리적이다. 다시 켰을 때 지난 순위를 즉시 제공할 수 있고, 그사이 삭제된 글에도 당시 순위를 유지할 수 있다. 장기 미사용 사이트에서 집계를 중단하려는 목적이라면 재활성화 시점에 누락된 기간을 계산하는 비용과 결과 차이를 검토한다. [이미 계산한 순위의 유지 정책](../features/07-member-rankings.md#L3-L6)을 고려한다.

## R04

### 사이트 설정에서 같은 관리 화면으로 가는 항목

기본 코어의 설정 제공 컴포넌트는 117개, 등록된 관리자 메뉴는 54개였다. 시험용 최고 관리자 계정으로 받은 [사이트 설정 화면](../../src/main/resources/templates/admin/site-settings.html#L63-L81)은 **326행**이었다. 응답 본문을 UTF-8로 환산한 크기는 640,655바이트(약 626 KiB)다. 네트워크 전송량과 실제 브라우저 렌더링 시간은 측정하지 않았다.

| 수정 위치 | 항목 수 |
|---|---:|
| 설정 화면에서 직접 수정 | 224 |
| 미니게임 | 34 |
| 메일 | 16 |
| 봇 차단 | 11 |
| 약관 기본 화면 | 9 |
| 출석체크 | 8 |
| 금지어 | 6 |
| 그 밖의 전용 화면·화면 내 별도 위치 | 18 |

102행에는 전용 수정 위치로 가는 링크와 그룹 이동 버튼이 각각 있다. 현재도 그룹 탭과 검색이 있고 행마다 값과 설명이 달라 전체 행 수만으로 사용 불편을 단정할 수 없다.

**제안** UX 검토 때 같은 위치로 연결되는 항목을 기본 보기에서 묶고, 펼치거나 검색하면 개별 값을 볼 수 있는 방식을 비교한다. 설정값, 검색, 개별 그룹 이동, 권한에 따른 표시와 수정 제한은 유지한다. 단순히 화면에서 접는 것만으로는 응답 크기가 줄지 않는다. 화면 변경은 시안 확인과 승인 후 결정한다.

## R05

### 관련 작업 때 정리할 작은 항목

코어와 2cpu-custom에서 확인한 사용처를 기준으로 분류했다. 외부 플러그인과 다른 사이트의 사용 여부는 확인하지 못했다.

| 대상 | 관찰과 권고 |
|---|---|
| [BoardPageController.commentDisplays](../../src/main/java/com/javaboard/controller/admin/board/BoardPageController.java#L47) | [게시판 설정 화면](../../src/main/resources/templates/admin/boards.html#L507-L513)은 두 라디오 선택지를 직접 선언한다. 전달하는 모델 값만 제거할 수 있다. |
| [AdminListSettings.parsePageSize](../../src/main/java/com/javaboard/service/settings/AdminListSettings.java#L57) | 호출처를 찾지 못했다. 다음 설정 정리 때 삭제 검토 |
| [MemberRecords.idOfUsername·nicknameOf](../../src/main/java/com/javaboard/service/member/MemberRecords.java#L60-L68) | 운영 호출처를 찾지 못한 공개 메서드다. 외부 확장 사용 여부부터 확인 |
| [LinkedText.hasAddress](../../src/main/java/com/javaboard/dto/common/LinkedText.java#L31) | 테스트와 공통 코드 안내에 남아 있다. 공통 API로 계속 제공할지 검토 |
| [JobRuns.latest](../../src/main/java/com/javaboard/service/system/JobRuns.java#L42-L46) | 관리자 화면은 [페이지별 조회](../../src/main/java/com/javaboard/service/system/JobRunQueryService.java)를 쓴다. 기존 테스트의 용도를 고려해 R01 검토 때 판단 |

R02의 `currentMembers()`는 별도 집계 비용이 있어 위 정리 목록에서 분리했다. 위 항목만을 위한 대규모 변경은 권하지 않는다.

## R06

### 유지할 구조

| 구조 | 유지 근거 |
|---|---|
| Redis 선택 지원과 DB 파티션 | Redis는 선택할 때만 연결하고 파티션은 기간별 데이터 정리에 사용한다. |
| 코어와 사이트 분리, 이벤트 연결 | 사이트별 기능을 코어 업데이트와 분리하고 각 모듈이 자기 데이터를 처리한다. |
| 감사 로그 분리와 설정 레지스트리 | 감사 대상·기록 시점이 다르고 설정 소유권과 관리자 권한을 구분한다. |
| 게시판 스킨, 앱·MCP 지원 | 실제 사용 경로와 외부 호환성이 있다. 전면 변경의 효과를 입증할 이용 자료가 없다. |

사용 빈도는 운영 자료로 확인하지 못했다. 이번 검토에서는 이 구조들을 유지할 것을 권한다.

## 검증 범위

- 기존 테스트 20개 클래스 113건 통과. 접속자 집계와 목록, Redis 저장소 동작과 전환, 관리자 설정과 대시보드, 정기 작업·알림, 통계, 나눔·투표·약관을 확인했다. Redis 저장소 검사는 모의 객체와 설정 전환 테스트를 사용했다.
- 저장소 밖에 둔 H2 임시 검사 3건으로 R01의 성공 기록 증가, R03의 비활성 순위 집계, R04의 설정 수와 응답을 확인했다. 관찰 당시의 동작을 기록한 결과다.
- 실제 운영 DB, 실제 Redis 서버, 전체 CI, 다른 사이트의 확장 코드는 이번 검증 범위에서 제외했다. 소스·테스트·설정은 변경하지 않았다.

## Claude 교차 검토 요청

1. 코어와 2cpu-custom에서 R01~R06을 확인하고 각 항목에 동의·부분 동의·반대, 코드 근거와 반례, 효과와 부작용을 PR 댓글로 남겨 주세요.
2. R01은 실패·실행 누락 확인을 보존할 최소 변경, R02는 외부 사용처와 전환 영향, R03은 다시 켤 때의 동작을 중점적으로 검토해 주세요.
3. 지금 고칠 항목, 정책이나 시안 확인이 필요한 항목, 관련 작업 때 정리할 항목, 보류할 항목을 구분해 주세요. 이번에는 리뷰만 진행하고 파일 수정·구현·병합·PR 닫기는 하지 마세요.

## 교차 검토 결론

Claude Code가 코어·2cpu-custom·javashop의 소스와 대조하고 저장소 밖 사본에서 다시 실행했다([항목별 의견](https://github.com/2cpukr/javaboard/pull/856#issuecomment-8175946640)).

| 항목 | 의견 | 분류 | 근거 |
|---|---|---|---|
| R01 | 동의(방법은 다름) | 개선 권장 | 최근 실행은 시스템 상태의 "예약 작업"에 이미 있다. 처리 건수를 세지 않고 자주 도는 작업의 성공만 남기지 않으면 충분하다 |
| R02 | 동의 | 개선 권장 | 세 저장소 어디에도 쓰는 곳이 없다. 성능 효과는 거의 없고 코드가 줄어든다 |
| R03 | 동의 | 현행 유지 | 0은 화면 숨김이다. 다시 켜면 지난 순위를 바로 보인다 |
| R04 | 부분 동의 | 보류 | 압축하면 약 48KB이고 그룹 탭과 검색이 있다 |
| R05 | 부분 동의 | 조건부 개선 | 단독으로는 하지 않고 R01·R02와 묶는다. `MemberRecords.idOfUsername`은 javashop이 쓰므로 남긴다 |
| R06 | 동의 | 현행 유지 | 실제로 쓰는 구조다 |

나눔 추첨은 한 건의 실패를 안에서 잡고 계속하므로 전에도 성공으로 기록됐다. 이 실패는 오류 기록에 남으며 이번 변경으로 달라지지 않는다.

## 최종 결정

2026-12-29 메인테이너 결정: **R01·R02·R05를 PR 하나로 고치고, 이미 쌓인 세 작업의 성공 기록을 한 번 지운다.** R04는 보류하고, R03·R06은 현행을 유지한다.

## 구현·검증 결과

개선 PR은 [#864](https://github.com/2cpukr/javaboard/pull/864), 작업 기록은 [2026-12-29-quiet-minute-jobs.txt](../prompts/2026-12-29-quiet-minute-jobs.txt)이다. 전체 검사를 통과해 0.7.13으로 머지했고, 리뷰 PR [#856](https://github.com/2cpukr/javaboard/pull/856)은 이 문서로 옮긴 뒤 닫았다.

- **R01** `@JobLabel(frequent = true)`를 붙인 작업은 실패만 `job_runs`에 남는다. 실패 알림은 그대로다. 한 시간에 두 번 이상 도는 `cron` 작업에 이 표시가 빠지면 `JobLabelTest`가 실패한다.
- **쌓인 기록** V185가 세 작업의 성공 기록만 지운다. 실패 기록과 다른 작업의 기록은 남는다(`V185FrequentJobRunsTest`).
- **R02** 회원 수를 따로 세는 코드와 Redis의 회원 전용 집합을 지웠다. 전체 접속자 수와 관리자 목록은 그대로다.
- **R05** `commentDisplays`, `parsePageSize`, `nicknameOf`와 그 쿼리, `hasAddress`를 지웠다. `idOfUsername`(javashop)과 `JobRuns.latest`(테스트)는 남겼다.
