# 데이터 정합성·수집·보관·파기 검토

**구현 완료** · 2026-12-28 · [javaboard 0.6.61-beta (#808)](https://github.com/2cpukr/javaboard/commit/05d98636eba469c73f6a163d74dc48266178e9ef) · [2cpu-custom #112](https://github.com/2cpukr/2cpu-custom/commit/577742038174bf605a24cf72f8bf8c869b971e30)

우선 **다른 판에 적용되는 섯다 선택(D01)**과 **미인증 가입 취소를 복원할 때 남는 닉네임(D02)**을 검토한다. 2cpu 이관 전에는 **옛 아이디 보관(D03)**과 **기초 잔액 처리(D04)**를 결정해야 한다. 아래 우선순위와 처리 방법은 검토 제안이고, 정한 것은 [최종 결정](#최종-결정)에 있다. 운영에서 발생한 피해나 실제 회원 데이터는 확인하지 않았다.

## 한눈에 보기

| 항목 | 대상 | 우선순위 | 교차 검토할 질문 |
|---|---|---|---|
| [D01](#d01) | 코어 · 섯다 | 높음 | 이전 화면에서 보낸 선택이 새 판의 포인트를 바꾸지 않게 하려면 무엇을 비교해야 할까? |
| [D02](#d02) | 코어 · 회원 | 높음 | 미인증 가입 취소와 일반 회원 파기를 복원 시에도 구분할 수 있을까? |
| [D03](#d03) | 2cpu-custom · 회원 이관 | 이관 전 높음 | 옛 아이디를 남기지 않으면서 재이관으로 회원이 되살아나는 일을 막을 수 있을까? |
| [D04](#d04) | 2cpu-custom · 포인트 | 이관 전 높음 | 기초 잔액의 만료와 음수 잔액 처리를 어떻게 정할까? |
| [D05](#d05) | 코어 · 포인트 | 중간 | 회원 파기 뒤 상대방 장부에 남겨야 하는 증빙은 무엇일까? |
| [D06](#d06) | 코어 · 오늘의 한 표 | 중간 | 두 회원이 동시에 같은 후보를 올리면 하나만 남길 수 있을까? |
| [D07](#d07) | 코어 · 오늘의 한 표 | 정책 결정 | 후보를 자진 삭제하면 7일 안에 교체할 수 있어야 할까? |
| [D08](#d08) | 코어 · 오늘의 한 표 | 중간 | 자정 작업이 빠져도 지난날의 개인 선택을 언제까지 지울 수 있을까? |
| [D09](#d09) | 코어 · 오늘의 한 표 | 중간 | 1년 전 회원 질문을 다시 쓸 때 신고와 검수를 어떻게 유지할까? |
| [D10](#d10) | 코어 · 포인트 | 정책 결정 | 중복 지급 방지 기록을 사유별로 언제까지 보관해야 할까? |

## 검증 범위와 한계

- 코어의 기존 데이터 검사(`./gradlew test -Pgroups=data -PtestForks=1 --max-workers=2`)를 별도 PostgreSQL 19와 H2에서 실행했다. **68개 클래스 183건 통과, 실패·생략 0건**이었다. 이 수에는 PostgreSQL 마이그레이션 16건, 기능 11건, 시간 제한 4건이 포함된다.
- 별도로 임시 H2 환경에서 코어 6개 실험과 2cpu 이관 실험 1개를 실행했다. 한 실험에서 여러 항목을 함께 관찰했다. 아래에 입력 조건, 호출 경로, 관찰 결과를 기록했다. 이 실험은 기존 검사 건수에 포함되지 않으며 PR에는 테스트 코드를 추가하지 않는다.
- D01은 서비스 호출과 폼·컨트롤러 대조, D02는 재파기 메서드 직접 호출, D05는 추천 적립과 같은 형식의 장부 입력으로 확인했다. D06의 동시 등록은 H2에서 재현했다. PostgreSQL에서의 동일 조건 재현과 실제 두 기기·백업 파일을 포함한 검증은 별도로 필요하다.
- 운영 데이터, 실제 2cpu 원본 DB, 전체 CI, 브라우저 및 사이트 전체 결합 빌드는 검증 범위에서 제외했다. [이전 보안 검토](2026-12-28-security-privacy-followup.md)에서 결정한 오류 기록 원문 유지와 S07은 이번 검토 범위에 포함하지 않는다.

<a id="d01"></a>

## D01. 섯다의 이전 화면이 새 판을 끝낼 수 있다

[선택 폼](../../src/main/resources/templates/games/sutda.html#L58-L63)에는 판을 구분할 값이 없다. [컨트롤러](../../src/main/java/com/javaboard/controller/minigame/SutdaController.java#L72-L87)는 회원 번호만 전달하고 [게임 서비스](../../src/main/java/com/javaboard/service/minigame/sutda/SutdaGame.java#L141-L185)는 그 회원이 현재 보유한 판을 잠가 처리한다. 같은 판을 두 번 끝내지 못해도 그 사이 새 판이 생기면 요청의 대상이 달라진다.

**관찰** — 300점 판을 끝내고 500점 판을 시작한 다음, 이전 탭의 ‘가기’와 동일한 `go(회원 번호)`를 호출했다. 새 판의 500점이 추가로 걸려 총 베팅액이 1,000점으로 처리됐다. 이 수치는 승패 정산 전 베팅액이다.

**제안과 확인 기준** — [기존 판 날짜와 회차](../../src/main/java/com/javaboard/domain/minigame/SutdaRound.java#L22-L55)가 회원 안에서 유일한지 먼저 확인한다. ‘가기’와 ‘죽기’ 모두 화면이 가리킨 판과 잠근 판이 다르면 거절한다. 두 탭에서 첫 판 종료 후 다음 판을 시작하고 이전 탭의 선택을 보내도 새 판, 포인트, 사용 횟수가 그대로여야 한다. 날짜가 바뀌어 회차 번호가 다시 같아지는 경우도 포함한다.

<a id="d02"></a>

## D02. 미인증 가입 취소를 복원하면 닉네임이 남는다

[가입 취소 정책](../features/02-email-verification.md#L9-L11)은 미인증 가입자의 닉네임을 해제한다. [일반 정리와 재파기](../../src/main/java/com/javaboard/service/member/MemberPurgeService.java#L76-L120)를 비교하면 `cancelUnverified`만 닉네임을 가명으로 바꾼다. [외부 기록](../../src/main/java/com/javaboard/service/member/MemberLedger.java#L47-L53)은 미인증 가입 취소도 `PURGED`로 적고 [복원 처리](../../src/main/java/com/javaboard/service/member/MemberLedgerReplay.java#L92-L109)는 일반 파기와 같은 방식으로 전달한다.

**관찰** — 가입 40일 전, 인증 대기, 레벨 1, 미인증 이메일이 있는 두 회원을 준비했다. 한 명은 30일 기준으로 가입 취소하고 다른 한 명은 `redo(..., true)`로 파기했다. 둘 다 파기 완료 상태였지만 두 번째 회원만 원 닉네임이 남았다.

**제안과 확인 기준** — 미인증 취소를 복원할 수 있는 최소 정보와 기존 기록 파일을 읽는 방법을 검토한다. 일반 탈퇴 회원의 닉네임 유지 정책은 보존한다. 새 기록·기존 기록·반복 복원에서 닉네임과 중복 판정용 키, 재가입 가능 여부를 확인한다. 백업 당시의 가입 대기 상태와 실제 파기 당시 상태가 다를 수 있다.

<a id="d03"></a>

## D03. 2cpu 회원 이관표에 옛 아이디가 남는다

[이관표 V1000](https://github.com/2cpukr/2cpu-custom/blob/577742038174bf605a24cf72f8bf8c869b971e30/src/main/resources/db/migration/V1000__Twocpu_legacy_ids.sql)은 `MEMBER`에 옛 아이디와 새 회원 번호를 저장한다. [회원 이관](https://github.com/2cpukr/2cpu-custom/blob/577742038174bf605a24cf72f8bf8c869b971e30/src/main/java/com/javaboard/sites/twocpu/legacy/MemberImportStep.java#L96-L117)과 [매핑 저장](https://github.com/2cpukr/2cpu-custom/blob/577742038174bf605a24cf72f8bf8c869b971e30/src/main/java/com/javaboard/sites/twocpu/legacy/LegacyIds.java#L31-L43)은 재실행 때 이 행을 사용한다. [옛 주소 연결](https://github.com/2cpukr/2cpu-custom/blob/577742038174bf605a24cf72f8bf8c869b971e30/src/main/java/com/javaboard/sites/twocpu/legacy/LegacyUrls.java#L30-L55)은 게시판·글·댓글 매핑을 사용한다.

**관찰** — [사이트의 가상 이관 데이터](https://github.com/2cpukr/2cpu-custom/blob/577742038174bf605a24cf72f8bf8c869b971e30/src/test/java/com/javaboard/sites/twocpu/legacy/LegacyImportWebTest.java)를 H2 MySQL 모드에서 읽어 이관하고 코어의 완전 삭제 경로를 실행했다. 계정은 파기됐지만 옛 아이디와 새 회원 번호가 일치하는 매핑 행이 한 건 남았다. 이관한 탈퇴 회원도 [운영 안내](https://github.com/2cpukr/2cpu-custom/blob/577742038174bf605a24cf72f8bf8c869b971e30/MANUAL.md#L105-L113)에 따라 파기될 수 있다.

**제안과 확인 기준** — 사이트 저장소에서 재이관 가능 기간과 종료 후 필요한 매핑을 구분한다. 회원 매핑을 단순 삭제하면 재실행 시 이미 파기한 계정을 새로 만들 수 있다. 옛 아이디 보관을 줄이면서 재생성을 막는 방안을 함께 제시한다. 이관 → 파기 → 프로세스 재시작 → 동일 자료 재이관 순서로 계정 부활, 글쓴이 재연결, 옛 글 주소 이동을 확인한다.

<a id="d04"></a>

## D04. 이관 포인트의 기초 잔액과 음수 처리 기준이 필요하다

[이관 코드](https://github.com/2cpukr/2cpu-custom/blob/577742038174bf605a24cf72f8bf8c869b971e30/src/main/java/com/javaboard/sites/twocpu/legacy/MemberImportStep.java#L166-L201)는 `Math.max(0, member.points())`를 회원 잔액에 직접 넣는다. [코어의 사용·만료 처리](../../src/main/java/com/javaboard/service/point/PointLedger.java#L154-L241)는 적립 내역의 잔여량을 사용한다.

| 가상 원본 잔액 | 이관 후 회원 잔액 | 관찰 |
|---:|---:|---|
| 1,500점 | 1,500점 | 장부의 잔여 포인트 합계는 0점 |
| -25점 | 0점 | 이관 시 음수 잔액이 사라짐 |

이관된 양수 잔액은 사용할 수 있다. 다만 기초 적립 행이 없어 기존 장부만으로 이관분의 잔액·만료를 설명할 수 없다. 음수 초기화와 이관분의 만료 면제가 의도된 정책인지 확인해야 한다.

**제안과 확인 기준** — 사이트가 이관 기초 잔액을 어떻게 기록할지 결정한다. 원래 잔액과 조정액, 이관 후 잔액을 대조하되 기존 계정에 글만 연결하는 경우를 구분한다. 양수·0·음수, 이후 적립·사용·만료, 재실행 시 이중 적립 여부를 확인한다. 코어 확장이 필요하면 공통으로 쓸 수 있는 범위만 별도 제안한다.

<a id="d05"></a>

## D05. 추천자 파기 후에도 글쓴이 장부에 추천자 번호가 남는다

[추천 포인트 처리](../../src/main/java/com/javaboard/service/point/RecommendPointListener.java#L29-L44)는 대상 값에 글 번호와 추천 회원 번호를 함께 넣는다. [추천 기록 정리](../../src/main/java/com/javaboard/service/board/ArticleVoteMemberCleaner.java#L25-L34)는 추천 행과 글의 집계를 정리한다. [포인트 기록 정리](../../src/main/java/com/javaboard/service/point/PointHistoryMemberCleaner.java#L26-L30)는 파기하는 회원이 소유한 장부와 중복 방지 행을 지운다.

**관찰** — 글쓴이에게 추천 보상과 같은 형식의 `RECOMMENDED` 적립을 기록하고 추천자를 파기했다. 글쓴이의 `point_histories`와 `point_once`에 추천자 번호가 들어간 행이 한 건씩 남았다. [포인트 선물](../../src/main/java/com/javaboard/service/point/gift/PointGiftService.java#L115-L125)도 상대 회원 번호와 닉네임을 저장한다. 선물은 소스에서만 확인했다.

**제안과 확인 기준** — 추천 취소·재추천 방지와 선물 증빙에 각각 어떤 정보가 필요한지 정한다. 파기 후 연결 정보가 필요한 기간과 조회 주체를 확인한다. 상대방의 지급액과 잔액, 거래 증빙을 유지하면서 식별 정보를 줄일 수 있는지 검토한다. 기존의 일반 회원 닉네임 유지 결정도 고려한다.

<a id="d06"></a>

## D06. 서로 다른 회원이 같은 후보를 동시에 등록할 수 있다

[후보 등록](../../src/main/java/com/javaboard/service/minigame/vote/DailyVoteCandidates.java#L42-L61)은 회원별로 잠근 뒤 [후보 중복 조회](../../src/main/java/com/javaboard/repository/minigame/vote/DailyVoteCandidateRepository.java#L31-L42)를 거쳐 저장한다. [V171](../../src/main/resources/db/migration/V171__Daily_vote.sql)의 대기 후보에는 두 선택지의 중복을 막는 제약이 없다.

**관찰** — 첫 트랜잭션에서 ‘검정 vs 흰색’을 등록하고 커밋을 대기시켰다. 두 번째 회원이 별도 트랜잭션에서 ‘흰색 vs 검정’을 등록한 뒤 첫 트랜잭션을 마쳤다. H2에서 같은 뜻의 대기 후보가 두 행 남았다. 추천과 순위가 나뉠 수 있다.

**제안과 확인 기준** — 대기 중인 후보에 한해 순서·대소문자·공백을 같은 기준으로 비교하고 두 요청 중 하나만 등록되게 한다. PostgreSQL에서도 동시 등록을 검증한다. 선정 또는 종료된 후보의 재등록 가능 여부, 기존 중복 행과 추천 처리, 이관 가능한 DB 문법도 비교한다.

<a id="d07"></a>

## D07. 자진 삭제하면 7일 안에도 새 후보를 올릴 수 있다

[기능 안내](../features/07-daily-vote.md)는 회원마다 7일에 하나라고 설명한다. [등록과 자진 삭제](../../src/main/java/com/javaboard/service/minigame/vote/DailyVoteCandidates.java#L52-L69)는 최근 후보 행을 확인한 후 작성자가 삭제하면 그 행을 없앤다.

**관찰** — 같은 회원이 후보 등록 → 자진 삭제 → 다른 후보 등록을 연이어 실행해 두 번째 등록에 성공했다. [기존 테스트](../../src/test/java/com/javaboard/controller/minigame/vote/DailyVoteTest.java#L161-L176)는 첫 후보가 남아 있을 때의 제한과 삭제까지 확인한다.

**결정할 사항** — 잘못 올린 후보의 교체를 허용한다면 안내와 테스트를 맞춘다. 등록 기회 자체를 7일에 한 번으로 제한한다면 삭제한 후보 본문을 남기지 않고도 시점만으로 제한할 수 있는지 검토한다. 자진 삭제와 신고에 따른 삭제를 구분한다.

<a id="d08"></a>

## D08. 자정 정리가 빠지면 전날의 개인 선택이 남는다

[개인정보 안내](../features/07-daily-vote.md#L17-L18)는 날짜가 바뀌면 누가 무엇을 골랐는지 지운다고 설명한다. [정기 작업](../../src/main/java/com/javaboard/service/minigame/vote/DailyVotePicker.java#L129-L145)은 정리 후 투표를 생성하지만 [첫 조회](../../src/main/java/com/javaboard/service/minigame/vote/DailyVotePicker.java#L75-L85)는 당일 투표만 보충한다.

**관찰** — 전날 투표와 선택 행 한 건을 만들고 자정 작업을 건너뛴 상태에서 `current()`를 호출했다. 새 투표가 생겼지만 전날 선택 행은 한 건 남았다. `nightly()`를 실행한 뒤에는 0건이었다.

**제안과 확인 기준** — 기동 시 누락된 정리를 따라잡는 방안을 우선 검토한다. 기능이 꺼져 있거나 방문자가 없어도 과거 행을 정리하고, 당일 선택과 과거 집계는 유지해야 한다. 여러 날 중단 후 재기동과 반복 실행을 시험한다.

<a id="d09"></a>

## D09. 1년 전 회원 질문을 재사용할 때 신고 경로가 사라진다

[질문 선택](../../src/main/java/com/javaboard/service/minigame/vote/DailyVotePicker.java#L102-L112)은 준비한 질문을 모두 쓴 뒤 1년 전 투표가 있으면 두 문구를 복사한다. [오늘의 투표 조회](../../src/main/java/com/javaboard/service/minigame/vote/DailyVoteQueryService.java#L79-L85)와 [신고 폼](../../src/main/resources/templates/games/vote.html#L20-L27)은 후보 번호가 있어야 신고할 수 있다.

**관찰** — 준비한 질문을 소진한 상태와 후보 연결이 사라진 1년 전 질문을 만들어 당일 투표를 생성했다. 과거 문구는 재사용됐고 후보 번호는 비어 있었다. 신고 버튼이 생기지 않는 조건은 소스로 확인했다. 실제 1년 동안의 운영 결과를 관찰한 것은 아니다.

**결정할 사항** — 운영자가 준비한 질문만 순환할지, 과거 회원 질문도 계속 활용할지 정한다. 후자라면 재게시 시점의 금지어 규칙과 신고·내리기 경로를 확인한다. 신고를 위해 기존 회원의 신원을 장기간 보관할 필요가 있는지도 따진다.

<a id="d10"></a>

## D10. 포인트 중복 방지 기록의 필요 기간이 사유마다 다르다

[point_once](../../src/main/resources/db/migration/V29__Points.sql#L10-L18)는 회원·대상·사유별로 [중복 지급과 차감](../../src/main/java/com/javaboard/service/point/PointLedger.java#L63-L82)을 막는다. [포인트 장부 보관 기간](../../src/main/java/com/javaboard/service/point/PointRetention.java#L15-L40)은 `point_histories`에 적용된다. 검토한 두 저장소에서 회원 파기 외에 `point_once`를 주기적으로 정리하는 경로를 찾지 못했다.

[로그인 적립](../../src/main/java/com/javaboard/service/point/ActivityPointListener.java#L44-L55)과 [투표 적립](../../src/main/java/com/javaboard/service/minigame/vote/DailyVotePoints.java#L41-L55)은 날짜를 포함한다. 투표 참여 여부가 남을 수 있지만 선택한 답은 들어 있지 않다. 하루 로그인 적립 1만 건과 투표 적립 5천 건이 모두 새 행으로 기록된다면 연간 약 548만 건이다. 운영 실측과 구분한 규모 예시이며 다른 사유는 제외했다.

**결정할 사항** — 날짜가 지난 뒤에도 재처리가 가능한 사유와 기간을 조사한다. 글 읽기·추천처럼 오래된 행을 지우면 중복 차감이나 재지급이 생길 수 있는 경우를 구분한다. 일괄 삭제는 제안하지 않는다. 만료 기준을 도입한다면 지연 요청·재시도·백업 복원 전후에 같은 대상의 지급과 차감이 한 번만 반영되는지 확인한다.

## 교차 검토 결론

Claude Code가 두 저장소의 실제 소스와 대조하고 H2와 실제 PostgreSQL 16에서 가상 데이터로 다시 실행했다([항목별 의견과 표](https://github.com/2cpukr/javaboard/pull/810#issuecomment-8143565054)). 열 항목의 관찰은 모두 소스와 맞는다. 검토하면서 한 가지(N1)를 더 찾았다.

| 항목 | 의견 | 결론 |
|---|---|---|
| D01 | 동의 | 판의 날짜와 회차가 회원 안에서 유일하므로 그 값을 폼에 넣고, 잠근 판과 다르면 409로 거절한다 |
| D02 | 동의 | 기록 파일의 형식은 그대로 두고, 복원한 DB에서 아직 가입 인증을 기다리는 회원이면 닉네임도 가명으로 바꾼다 |
| D03 | 이관 전에 | 파기할 때마다 매핑을 지우면 다시 이관할 때 계정이 되살아난다. 지운다면 이관을 모두 끝낸 뒤 한 번에 |
| D04 | 이관 전에 | 기초 적립 줄을 남기면 보관 기간이 지날 때 소멸하고, 남기지 않으면 만료되지 않는다. 운영자가 정할 일 |
| D05 | 보류 | 그 번호로 닿는 것은 가명 아이디와 글에 남기기로 한 닉네임뿐이고 보여 주는 화면이 없으며, 내역은 보관 기간이 지나면 지워진다 |
| D06 | 보류 | PostgreSQL에서도 재현되지만 같은 순간에 같은 질문을 올려야 하고, 피해는 후보가 둘로 보이는 것뿐이다 |
| D07 | 일부만 | 잘못 올린 후보는 지우고 다시 올릴 수 있게 두고, 신고받은 후보만 7일 제한을 지킨다 |
| D08 | 동의 | 서버가 켜질 때도 정리한다. 첫 조회에서 정리하면 투표를 꺼 둔 사이트에 남는다 |
| D09 | 보류 | 준비한 질문 100개를 모두 쓴 뒤의 일이고, 그날 신고로 내려간 질문은 다시 나오지 않는다 |
| D10 | 일부만 | 날짜마다 한 번인 것(로그인, 오늘의 한 표)만 포인트 내역과 같은 기간에 지운다. 글 읽기·추천의 줄을 지우면 다시 빠지거나 다시 준다 |
| N1(새 발견) | 고침 | Q&A 질문에 건 포인트의 내역이 보관 기간이 지나 지워지면, 채택해도 답변한 회원이 0점을 받는다 |

## 최종 결정

메인테이너 결정(2026-12-28): **D01·D02·D07·D08·D10과 N1은 위 결론대로 고치고, D03·D04·D05·D06·D09는 보류하거나 하지 않는다.** 이 문서는 개선 PR로 옮긴다.

| 하지 않는 것 | 까닭 |
|---|---|
| D03 옛 아이디 매핑, D04 이관 기초 잔액 | 2cpu-custom의 이관에만 해당하고 코어의 동작은 바뀌지 않음 |
| D05 추천자 번호, D06 같은 후보 동시 등록, D09 1년 전 질문의 신고 | 위 교차 검토 결론의 까닭과 같음 |

## 구현·검증 결과

개선 PR은 [#816](https://github.com/2cpukr/javaboard/pull/816), 작업 기록은 [2026-12-28-data-lifecycle-fixes.txt](../prompts/2026-12-28-data-lifecycle-fixes.txt)이다. 화면 모양과 공개 API는 바뀌지 않았고, 데이터만 옮기는 마이그레이션 V173이 있다. "오늘의 한 표"는 그사이 이름이 "A vs B"로, 하루가 교체 기간(기본 7일)으로 바뀌었고([#815](https://github.com/2cpukr/javaboard/pull/815)), 아래는 바뀐 뒤에도 같다.

| 항목 | 결과 |
|---|---|
| D01 | 섯다의 가기·죽기가 화면이 본 판(`SutdaRound.key()`, 날짜와 회차)을 함께 보낸다. 다른 판이면 409이고 새 판·포인트·판 수가 그대로다(`SutdaGameTest`) |
| D02 | `MemberPurgeService`에서 가입 취소와 다시 파기가 같은 조건을 쓴다. 탈퇴한 회원의 닉네임은 전처럼 남는다(`MemberLedgerTest`) |
| D07 | 세고 있는 신고가 있는 후보를 지우면 줄을 지우지 않고 내려간 것으로 둔다. 신고한 회원은 전처럼 포인트를 돌려받고, 줄은 7일 뒤에 지워진다(`DailyVoteTest`) |
| D08 | 서버가 켜질 때 `DailyVotePicker.purge()`가 한 번 돈다. 투표를 꺼 두어도 지난 선택이 지워지고 오늘 것과 표 수는 남는다(`DailyVoteTest`) |
| D10 | 포인트 내역의 한 달을 지울 때 그 달 끝까지의 `LOGIN`·`DAILY_VOTE` 줄을 `point_once`에서 지운다(`PointRetentionTest`, `PostgresFeaturesTest`). PostgreSQL에서 1,095만 줄 가운데 한 달치 46만 5천 줄을 지우는 데 1.4초 |
| N1 | `QnaHolds`가 1년이 넘은 질문은 글에 적힌 채택 포인트로 셈한다. 채택·고치기·지우기·옮기기·돌려주기가 모두 이것을 쓴다(`QnaBoardTest`). 이미 건 질문은 V173이 `point_once`에 적는다(`V173QnaHoldsNotedTest`) |
