# D05·D06·D07·D08·D10 포인트와 A vs B 재검토

**구현 완료(D08), D05·D06 보류** · 2026-12-29 · [javaboard 0.6.86-beta (#836)](https://github.com/2cpukr/javaboard/commit/6da6684cc7fcfbb08828f9bd155642aa8d8365b6) · [2cpu-custom #113](https://github.com/2cpukr/2cpu-custom/commit/5cbdc1bc803f952f3f24fae50b55cf8c3fa6cb24)

**먼저 D08의 종료된 투표가 다시 열리는 경우를 검토한다.** 한 회원이 같은 투표에서 A와 B 양쪽에 한 표씩 남겼다. 두 번째 포인트 지급은 없었다. 투표를 끈 채 종료 시점을 넘기고 교체 기간을 늘리는 경우에 재현했다.

[지난 결정](2026-12-28-data-integrity-lifecycle.md#최종-결정)과 [개선 PR #816](https://github.com/2cpukr/javaboard/pull/816)을 기준으로 보류한 두 건과 수정한 세 건을 다시 확인했다. D09는 메인테이너가 허용한 동작으로 판단해 이번 검토에서 제외했다.

| 번호 | 지난 결정 | 이번 확인 결과 | 검토 제안 |
|---|---|---|---|
| [D05](#d05) | 보류 | 추천자 번호는 글쓴이의 중복 방지 기록에도 남는다. 선물 수신 내역에는 발신자 번호와 당시 닉네임이 남는다. | 보관 범위를 구분하고 일괄 변경은 보류 |
| [D06](#d06) | 보류 | PostgreSQL 19에서 서로 다른 회원의 동시 등록과 동시 수정 모두 중복 후보 2건 | 발생 빈도에 비춰 기존 보류 유지 |
| [D07](#d07) | 일부 수정 | 신고받은 후보를 지워도 등록일 기준으로 7일 제한이 유지된다. | 현행 유지 |
| [D08](#d08) | 기동 시 정리 추가 | 종료된 선택을 지우는 동작은 정상이다. 이후 교체 기간을 연장하면 같은 투표가 다시 열릴 수 있다. | 재개 조건과 중복 집계 검토 |
| [D10](#d10) | 사유별 정리 적용 | 로그인·A vs B 중복 방지 기록만 월별 정리된다. 추천자 번호는 이 작업으로 지워지지 않는다. | 현행 유지, D05와 함께 보관 기준 확인 |

## D05

### 회원 파기 후 상대방에게 남는 포인트 기록

[추천 적립](../../src/main/java/com/javaboard/service/point/RecommendPointListener.java#L29-L44)과 [선물 전송](../../src/main/java/com/javaboard/service/point/gift/PointGiftService.java#L113-L125)을 각각 실행한 뒤 추천자 또는 발신자를 코어의 재파기 경로로 파기했다.

| 동작 | 파기 직후 확인한 값 |
|---|---|
| 회원이 글을 추천해 글쓴이에게 7점 적립 | 추천 행 0건, 글 추천 수 0, 글쓴이 +7점 유지. 글 번호와 추천자 번호가 함께 든 `point_histories`와 `point_once`가 글쓴이에게 각 1건 남음 |
| 회원이 다른 회원에게 1,000점 선물 | 수신자 +1,000점 유지. 수신자의 `GIFT_RECEIVE` 내역에서 발신자 번호와 당시 닉네임이 함께 든 행 1건 확인 |

[추천 정리](../../src/main/java/com/javaboard/service/board/ArticleVoteMemberCleaner.java#L25-L34)는 추천과 집계를 제거한다. [장부 정리](../../src/main/java/com/javaboard/service/point/PointHistoryMemberCleaner.java#L26-L30)는 파기 대상자 본인이 소유한 행을 지운다. 상대방의 [포인트 내역](../features/07-points.md#L11)은 월별 보관 기간을 따르지만, D10에서 확인한 대로 추천 중복 방지 행은 그 기간을 넘겨 남는다. 일반 회원의 파기 후에도 [기존 글과 닉네임을 유지하는 정책](../features/02-member-management.md#L23)이 있어 회원 번호를 통해 남은 활동과 연결할 수 있다.

**판단** 거래 상대방의 잔액·증빙은 그대로 둔다. 추천자 번호가 일반 화면에 노출된다는 결론은 내리지 않았다. 보류를 유지하되, 장부 보관 기간이 끝나도 파기한 추천자의 번호를 중복 방지 목적으로 계속 보관할 이유가 있는지 별도로 판단한다. 파기한 회원은 같은 번호로 다시 추천할 수 없다는 점과 이미 파기한 회원을 포함해 대상 행을 찾는 비용을 함께 살핀다.

## D06

### 동시 수정으로도 같은 대기 후보가 두 개 생긴다

[후보 등록·수정](../../src/main/java/com/javaboard/service/minigame/vote/DailyVoteCandidates.java#L62-L114)은 입력 공백을 정리하고 [대기 후보 비교](../../src/main/java/com/javaboard/repository/minigame/vote/DailyVoteCandidateRepository.java#L50-L54)에서 대소문자와 두 선택지의 순서를 무시한다. 회원별 잠금은 서로 다른 회원에게 각각 적용된다. 수정 시에는 각자 다른 후보 행을 잠근다.

임시 PostgreSQL 19에서 첫 회원의 트랜잭션을 커밋 직전에 대기시키고 두 번째 회원의 요청을 완료한 뒤 첫 트랜잭션을 커밋했다.

| 순서 | 결과 |
|---|---|
| 서로 다른 두 회원이 ‘영화 vs 산 책’과 역순의 같은 후보를 등록 | 대기 2건 |
| 각자 작성한 추천·신고 없는 다른 후보를 같은 두 선택지로 수정 | 대기 2건 |

두 회원은 ‘산’과 ‘책’ 사이에 각각 공백 두 칸과 한 칸을 입력했다. 저장 전 연속 공백이 한 칸으로 정리됐다. 중복 후보는 별개로 추천을 받으므로 추천 수가 나뉠 수 있다. 운영에서 같은 후보를 동시에 제출하는 빈도는 측정하지 않았다.

**판단** 드문 조합이므로 기존 보류 의견을 유지한다. 나중에 대응한다면 등록과 수정 모두에서 같은 판정 기준을 사용하고, 대기 중인 후보만 제한해야 한다. [미진행 후보의 같은 내용 재등록](../features/07-daily-vote.md#L21)과 정상적인 교체는 유지한다.

## D07

### 재등록 제한과 삭제된 후보의 보관 기간은 시작점이 다르다

[등록 제한](../../src/main/java/com/javaboard/service/minigame/vote/DailyVoteCandidates.java#L62-L74)은 작성 시각부터 7일이다. [자진 삭제](../../src/main/java/com/javaboard/service/minigame/vote/DailyVoteCandidates.java#L136-L166) 시 현재 유효한 신고가 있거나 비밀로 닫힌 후보는 `REMOVED`로 바뀐다. [정리 기준](../../src/main/java/com/javaboard/repository/minigame/vote/DailyVoteCandidateRepository.java#L61-L64)은 내려간 시각부터 7일이다.

- 신고가 없는 후보와 관리자가 신고를 조치 불필요로 끝낸 후보는 삭제 후 바로 교체할 수 있다. [기존 검사](../../src/test/java/com/javaboard/controller/minigame/vote/DailyVoteTest.java#L403-L437)에서 확인했다.
- 유효한 신고가 있는 공개 후보의 작성 시각을 6일 전으로 두고 삭제했다. 신고자의 100점은 반환됐고 새 후보 등록은 거절됐다. 작성 시각만 8일 전으로 옮기자 새 등록이 가능했다. 이때 정리를 실행해도 방금 삭제한 행 1건은 남았다.
- [비밀로 닫힌 후보를 작성자가 삭제](../../src/test/java/com/javaboard/controller/minigame/vote/DailyVoteClosedTest.java#L114-L130)하면 신고 포인트를 돌려주지 않고 7일 제한도 유지한다.

**판단** [신고와 자진 삭제 정책](../features/07-daily-vote.md#L12-L19)에 부합한다. 삭제일부터 다시 7일을 기다려야 하는 동작은 관찰하지 않았다.

## D08

### 삭제된 개인 선택과 남은 합계가 다시 열린 투표에서 어긋난다

[기동 시 정리 검사](../../src/test/java/com/javaboard/controller/minigame/vote/DailyVoteTest.java#L439-L455)는 통과했다. 문제는 정리 후 같은 투표가 진행 중으로 다시 판정되는 경우다.

1. 교체 기간을 7일로 두고 한 회원이 A를 선택했다. 시작일과 관련 보상 기록의 날짜를 7일 전으로 맞췄다.
2. A vs B를 끈 상태에서 자정 작업 `nightly()`를 호출했다. 개인 선택은 0건, 기존 합계는 A 1표였다. 다음 투표는 생성되지 않았다.
3. 기간을 14일로 늘리고 기능을 켠 뒤 같은 회원으로 B를 선택했다. 기존 투표 번호가 그대로였으며 A 1표, B 1표가 됐다. 남은 개인 선택은 1건이고, 추가 적립은 0점이었다.

| 종료 처리 당시 기능 | 다시 열 때 교체 기간 | 같은 회원이 B를 누른 뒤 |
|---|---|---|
| 켬 | 14일 | 새 투표에 B 1표. 옛 투표는 A 1표 유지 |
| 끔 | 7일 | 새 투표에 B 1표. 옛 투표는 A 1표 유지 |
| 끔 | 14일 | **같은 투표에 A 1표와 B 1표** |

[DailyVotePicker.purge](../../src/main/java/com/javaboard/service/minigame/vote/DailyVotePicker.java#L161-L186)는 기능을 꺼도 종료한 투표의 개인 선택을 제거한다. 최신 투표의 [종료일 계산](../../src/main/java/com/javaboard/service/minigame/vote/DailyVotePicker.java#L97-L115)은 현재 설정을 사용한다. [DailyVoting.vote](../../src/main/java/com/javaboard/service/minigame/vote/DailyVoting.java#L35-L56)는 남은 개인 선택으로 중복 여부를 판단한다. 따라서 새 질문이 생성되기 전에 기간을 늘리면 이미 지운 선택을 확인할 수 없다.

**판단** [한 투표당 한 번](../features/07-daily-vote.md#L7-L8)이라는 원칙과 어긋난다. 기능 중지와 설정 변경이 겹친 이번 재현 조건을 감안해 우선순위는 중간으로 제안한다. 개인 선택은 지금처럼 정리하고, 정리한 투표의 종료 여부를 투표 단위로 남겨 다시 열리지 않게 하는 방안을 우선 검토한다. 아직 끝나지 않은 투표의 기간 변경은 계속 허용할 수 있다. 실제 운영에서 이런 기간 변경을 하지 않는다면 보류할 수 있다.

## D10

### 월별 정리는 생성 시각과 포인트 사유로 범위를 정한다

[PointRetention](../../src/main/java/com/javaboard/service/point/PointRetention.java#L57-L76)은 장부의 월별 파티션을 제거하기 전에 [정리할 사유](../../src/main/java/com/javaboard/domain/point/PointReason.java#L64-L66)와 다음 달 시작 시각을 구한다. [삭제 조건](../../src/main/java/com/javaboard/repository/point/PointOnceRepository.java#L14-L18)은 `point_once.created_at`이 그 시각보다 이른 행이다.

| PostgreSQL 19에서 같은 과거 월에 넣은 시험 행 | 해당 월 정리 후 |
|---|---|
| 로그인 1건, A vs B 투표 1건, A vs B 신고 1건 | 3건 제거 |
| 글 읽기 1건, 추천 받기 1건, Q&A 보상 예치 1건 | 3건 유지 |

[A vs B 신고](../../src/main/java/com/javaboard/service/minigame/vote/DailyVotePoints.java#L89-L115)는 대상 값이 날짜가 아닌 `report:<후보 번호>`여도 사유가 `DAILY_VOTE`여서 함께 지워진다. [기존 월 경계 검사](../../src/test/java/com/javaboard/service/point/PointRetentionTest.java#L45-L68)는 다음 달 첫 시각의 행을 보존하고 이미 유료로 읽은 글에 다시 차감하지 않는 것을 확인한다.

**판단** 현행 정리를 유지한다. 중복 방지 행을 지운다는 것이 신고 내용이나 투표 선택 내역을 지운다는 뜻은 아니다. D05의 추천자 번호 보관 문제는 전체 추천 기록을 일괄 삭제하지 않고 파기된 회원에 한해 따로 검토한다.

## 검증 범위

- 기존 H2 테스트 8개 클래스 84건과 PostgreSQL 19의 [월별 정리 테스트](../../src/test/java/com/javaboard/db/PostgresFeaturesTest.java#L273-L285) 1건이 통과했다. H2 대상은 `PointTest`, `PointGiftTest`, `PointRetentionTest`, `PurgedMemberRecordsTest`, `DailyVoteTest`, `DailyVoteClosedTest`, `DailyVotePhotoTest`, `DailyVoteTextTest`다.
- 별도 임시 검사로 H2에서 추천·선물·신고와 교체 기간 조합 6건, PostgreSQL 19에서 동시 등록·수정과 월별 정리 2건을 실행했다. 날짜와 요청 순서를 통제한 재현이다. 임시 검사는 저장소에 넣지 않았다.
- PostgreSQL 검사 종료 때 시험 스키마가 이미 삭제돼 접속 통계 저장 경고가 발생했다. 대상 테스트의 결과는 통과였다. 운영 데이터, 실제 자정 대기, 서버 프로세스 재시작, 사이트 결합 빌드, 전체 CI는 이번 범위에 포함하지 않았다.

## Claude 교차 검토 요청

1. D08의 세 가지 순서를 비교해 집계가 달라지는 원인과 실제 운영에서의 발생 가능성을 판단해 주세요. 개인정보를 더 오래 보관하지 않고 종료 상태를 유지할 방법과 부작용을 제시해 주세요.
2. D05와 D10의 보관 범위, D06에서 등록과 수정의 차이, D07에서 재등록과 보관 기간의 기준을 두 저장소의 현재 코드와 대조해 주세요.
3. 다섯 항목별로 동의·부분 동의·반대, 근거와 반례, 권장 조치와 보류 이유를 PR 댓글로 남겨 주세요. 최종 판단 전에는 파일 수정·구현·병합·PR 닫기를 하지 마세요.

## 교차 검토 결론

Claude Code가 두 저장소의 소스와 대조하고 저장소 밖 사본에서 다시 실행했다([항목별 의견](https://github.com/2cpukr/javaboard/pull/838#issuecomment-8170391734)).

| 항목 | 의견 | 분류 | 근거 |
|---|---|---|---|
| D05 | 부분 동의 | 보류 | 추천자 번호가 `point_once`에 계속 남는 것은 맞다. 보여 주는 화면이 없고, 닿는 것은 가명 아이디와 글에 남기기로 한 닉네임이다 |
| D06 | 동의 | 보류 | 차례로 하면 등록과 수정 모두 거절된다. 동시에 들어온 때만의 틈이고 막는 비용이 피해보다 크다 |
| D07 | 동의 | 문제없음 | 등록일부터 7일이라는 정책대로 동작한다 |
| D08 | 동의 | 수정 권장 | 아래 두 경로에서도 같은 일이 생긴다 |
| D10 | 동의 | 문제없음 | 보관 기간의 최솟값(12개월)이 후보가 신고받을 수 있는 기간보다 길다 |

D08은 기능을 켜 둔 채 재시작한 뒤 아무도 투표 화면을 열지 않은 동안 기간을 늘린 때와, 꺼 둔 동안 기간을 줄였다가 되돌린 때에도 재현됐다. 다시 열린 투표는 추천 기록도 지워진 뒤라, 관리자가 내려도 추천한 회원의 포인트가 회수되지 않았다.

## 최종 결정

2026-12-29 메인테이너 결정: **D08만 고친다.** D05·D06은 보류하고, D07·D09·D10은 문제없음으로 끝낸다.

D08은 투표에 끝났다는 표시 한 칸을 두는 방법으로 한다. 회원 정보가 없고, 아직 끝나지 않은 투표의 기간 변경은 전처럼 된다. 고르지 않은 방법과 까닭은 다음과 같다.

| 방법 | 고르지 않은 까닭 |
|---|---|
| 표는 있는데 개인 선택이 없으면 끝난 것으로 보기 | 유일한 투표자가 완전 삭제되면 진행 중인 투표도 끝난 것으로 보인다 |
| `point_once`로 중복 확인 | 포인트가 꺼졌거나 0점이면 기록이 없고, 내린 뒤 바뀐 질문에 다시 고르는 것을 막는다 |
| 걸 때 끝나는 날을 고정 | 기간 설정이 걸려 있는 것에도 적용되는 규칙이 바뀐다 |
| 꺼져 있는 동안 개인 선택을 남기기 | 개인정보 보관이 늘어난다 |

## 구현·검증 결과

개선 PR은 [#841](https://github.com/2cpukr/javaboard/pull/841), 작업 기록은 [2026-12-29-vote-ended.txt](../prompts/2026-12-29-vote-ended.txt)이다. `DailyVotePicker.purge()`가 개인 선택을 지우는 트랜잭션에서 `daily_votes.ended`(V182)를 적고, `running()`이 그 투표를 다시 열지 않는다. 이 표시가 붙은 뒤 기간을 늘리면 다음 vs가 걸린다. 위의 재현 순서와, 걸려 있는 투표의 기간을 늘리는 경우를 `DailyVoteTest`가 확인한다. 화면 모양, 공개 API, 설정, 보관하는 개인정보는 바뀌지 않았다.
