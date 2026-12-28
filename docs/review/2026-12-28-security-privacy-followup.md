# 보안과 개인정보 보호 재검토

**교차 검토 대기** · 2026-12-28 · 코어 [#790 · 0.6.46-beta](https://github.com/2cpukr/javaboard/commit/be80024f0516ccd72bbc7b350a6be24fb9938a24)

[이전 보안 검토 #207](2026-12-20-privacy-data-minimization.md) 이후 구현과 운영 안내를 대조했다. 먼저 **백업 복원 후 파기 결과 확인(S01)**과 **오류 기록의 개인정보 최소화(S02)**를 검토할 것을 제안한다. 개인정보처리방침 견본은 감사 기록의 연결 방식(S03)과 SNS 로그인 처리(S05)를 실제 동작에 맞춰 설명할 필요가 있다.

S01~S07은 이번 문서 안에서 쓰는 번호다. 우선순위는 메인테이너가 결정할 개선 순서에 대한 제안이다. 실제 유출이나 침해가 확인된 항목은 없다. 운영 서버·실제 개인정보·외부 백업·2cpu-custom의 배포 환경은 확인하지 않았다. 침투 시험과 법률 적합성 판정도 범위에서 제외했다.

| 항목 | 우선순위 | 교차 검토에서 정할 사항 |
|---|---|---|
| S01 | 높음 | 복원 후 탈퇴·파기 처리가 완료됐음을 어떻게 확인할까? |
| S02 | 높음 | 오류 진단에 필요한 정보를 유지하면서 민감한 값이 기록되지 않도록 어떻게 검증할까? |
| S03 | 중간 | 회원 파기 후에도 유지되는 감사 기록의 연결을 어떻게 안내할까? |
| S04 | 중간 | 모듈별 회원 데이터 정리 검사를 어디까지 확대할까? |
| S05 | 중간 | SNS 토큰의 일시적 사용과 보관 여부를 어떻게 구분해 안내할까? |
| S06 | 낮음 | 오류 기록 보관에 관한 후속 결정을 이전 검토와 어떻게 연결할까? |
| S07 | 중간 | 메모리가 적은 개발 환경에서 검사를 어떻게 안정적으로 실행할까? |

## S01 · 백업 복원 후 탈퇴·파기 처리

**확인한 동작** — [MemberLedger](../../src/main/java/com/javaboard/service/member/MemberLedger.java#L72-L133)는 회원 번호·처리 종류·시각을 DB 밖에 기본 30일 보관한다. [MemberLedgerReplay](../../src/main/java/com/javaboard/service/member/MemberLedgerReplay.java#L46-L77)는 기동 시 필요한 처리를 다시 수행한다. 회원별 재처리 실패는 경고를 남기고 다음 건을 진행하며, 반환값은 다시 처리한 건수다. 운영자는 이 숫자만으로 모든 대상의 처리 결과를 알기 어렵다.

**검토 제안** — [복원 절차](../../INSTALL.md#L1074-L1077)에 기록 읽기 성공 여부와 대상·처리·제외·실패 건수를 대조하는 단계를 둔다. 기록을 읽지 못하면 정리를 중단하고 마지막 정상 파일을 보존하는 방법, 임시 파일 작성 후 원자적 교체, 관리자 경보와 재처리를 검토한다. 경보에는 개인별 원문을 추가하지 않는다.

**검증 기준** — [MemberLedgerTest](../../src/test/java/com/javaboard/service/member/MemberLedgerTest.java#L87-L185)의 6건은 통과했다. 추가로 기록 읽기·쓰기 실패, 일부 처리 실패 후 재시도, 중복 실행을 검증한다. 별도의 PostgreSQL 복원 훈련에서는 백업과 기록의 보관 범위가 맞고 재처리가 끝났는지 서비스 재개 전에 확인한다. 이번 검토에서는 복원 훈련을 실행하지 않았다.

## S02 · 오류 로그의 개인정보 최소화

**확인한 동작** — [ServerErrorLog](../../src/main/java/com/javaboard/service/errorlog/ServerErrorLog.java#L67-L103)는 예외를 애플리케이션 로그에 출력하고 예외 메시지와 스택 트레이스를 DB에도 기록한다. [관리자 경보](../../src/main/java/com/javaboard/service/errorlog/ServerErrorAlerts.java#L50-L58)는 종류와 발생 위치 등으로 요약한다. 관리자 화면의 마스킹과 개별 열람 감사는 [별도 서비스](../../src/main/java/com/javaboard/service/member/LogPersonalViewService.java#L60-L76)에서 처리한다.

**검토 제안** — 오류 진단에 필요한 종류·발생 위치·시각은 유지한다. 예외 원문을 남기는 기존 결정과 [OWASP 로그 제외 기준](https://cheatsheetseries.owasp.org/cheatsheets/Logging_Cheat_Sheet.html#data-to-exclude)을 대조해 기록 단계에서 제외할 값과 상세 열람 범위를 정한다.

**검증 기준** — 실제 개인정보나 인증값을 쓰지 않고 테스트 전용 표식을 사용한다. 같은 오류에 대해 애플리케이션 로그·DB·모듈 기록·외부 알림으로 전달되는 내용을 각각 확인한다. 민감한 표식이 남지 않고 담당자가 오류의 종류와 발생 위치를 구분할 수 있어야 한다.

## S03 · 회원 파기 뒤 감사 기록의 연결

**확인한 차이** — [방침 견본 3항](../policies/privacy.md#L42)은 파기 후 회원과의 연결을 끊는다고 안내한다. [MemberPurgeService](../../src/main/java/com/javaboard/service/member/MemberPurgeService.java#L20-L26)와 [AuditLogMemberCleaner](../../src/main/java/com/javaboard/service/auditlog/AuditLogMemberCleaner.java#L14-L47)는 기존 로그인 아이디를 가명으로 바꾸고 감사 기록의 회원 참조를 유지한다. [회원 관리 테스트](../../src/test/java/com/javaboard/controller/admin/member/MemberManagementTest.java#L386-L421)는 파기 후에도 같은 회원 번호를 참조하고 상세의 아이디가 가명으로 교체되는지 확인한다. [관리자 매뉴얼](../../manual/members.md#L124-L131)도 같은 사람의 기록을 이어 볼 수 있다고 설명한다.

**결정 요청** — 감사 이력의 연속성을 유지할 경우 방침 견본에 아래처럼 안내하는 방안을 검토한다. 공개 게시물의 닉네임 유지와 감사 기록의 가명 처리는 구분한다.

> 회원 정보를 파기한 뒤에는 기존 로그인 아이디를 가명으로 대체합니다. 보안 및 감사 목적으로 보관 기간 동안 같은 회원의 활동 기록을 서로 연결할 수 있습니다.

운영자는 실제 적용한 방침과 보관 기간을 별도로 대조한다. 이번 PR은 견본이나 파기 정책을 변경하지 않는다.

## S04 · 회원 데이터 파기 검사의 범위

**확인한 범위** — [MemberDataCleanerCoverageTest](../../src/test/java/com/javaboard/service/member/MemberDataCleanerCoverageTest.java#L37-L55)는 JPA에서 User를 직접 참조하는 엔티티에 담당 정리 코드가 등록됐는지 확인한다. 기본 자료형으로 저장한 회원 번호, 복합키, 파일과 발송 대기 데이터의 최종 상태는 이 검사만으로 판단할 수 없다. 예를 들어 [서버 오류 기록](../../src/main/java/com/javaboard/domain/errorlog/ServerError.java#L50-L51)은 숫자형 회원 번호를 쓰며 [별도의 정리 코드](../../src/main/java/com/javaboard/service/errorlog/ServerErrorMemberCleaner.java)가 그 연결을 해제한다.

**검토 제안** — 모듈별로 삭제·연결 해제·가명 처리·기간 보관 중 어떤 정책이 적용되는지와 그 근거를 명시한다. 기존 검사를 유지하고, 대표 데이터를 넣은 뒤 파기 결과를 확인하는 동작 검사를 보완한다. 회원 번호를 가리키는 모든 칸에 일괄 삭제를 적용하지 않는다.

**검증 기준** — 로그인 정보와 연락처의 삭제, 감사 기록의 가명 처리, 보관 정책에 따른 쪽지·사진 처리, 발송 대기 자료 정리를 각 모듈의 책임에 맞춰 확인한다. 코어와 사이트 확장에 같은 기준을 적용할 수 있는지도 검토한다.

## S05 · SNS 로그인 안내

**확인한 차이** — [방침 견본 2항](../policies/privacy.md#L27)은 접근 토큰을 받지 않는다고 설명한다. [SocialCalls](../../src/main/java/com/javaboard/security/social/SocialCalls.java#L67-L79)는 로그인 과정에서 접근 토큰을 받아 사용자 정보를 확인한다. [로그인 설정](../../src/main/java/com/javaboard/config/SecurityConfig.java#L446-L458)은 [NoStoredClients](../../src/main/java/com/javaboard/config/SecurityConfig.java#L525-L545)를 사용해 로그인 후 재사용할 인증 정보를 저장하지 않는다.

**결정 요청** — 확인한 웹 SNS 로그인 흐름을 기준으로 아래 문구를 제안한다. 실제로 제공하는 SNS와 앱의 처리 범위도 대조한 후 확정한다.

> SNS 비밀번호는 수집하지 않습니다. SNS 로그인 과정에서 발급받은 접근 토큰은 사용자 확인에만 사용하며 로그인 처리 후 별도로 보관하지 않습니다.

## S06 · 오류 기록 보관 정책의 변경 이력

[이전 검토의 S01](2026-12-20-privacy-data-minimization.md#최종-결정) 이후 [후속 결정](../prompts/2026-12-20-error-point-attendance-retention.txt#L10)으로 자동 보관 기간이 도입됐다. 현재 [ErrorLogRetention](../../src/main/java/com/javaboard/service/errorlog/ErrorLogRetention.java#L15-L20)과 [RetainedLogs](../../src/main/java/com/javaboard/service/partition/RetainedLogs.java#L11-L21)의 기본값은 24개월이고 설정 범위는 12~120개월이다. [관리자 안내](../../manual/audit.md#L30-L40)는 PostgreSQL 월별 파티션 정리와 파티션이 없는 DB의 수동 관리를 구분한다.

**검토 제안** — 기존 결정의 맥락을 남기고 그 뒤에 달라진 정책과 현행 안내의 링크를 덧붙인다. 기존 작업 기록은 그대로 둔다.

## S07 · 메모리가 적은 환경에서 보안 검사 실행

메모리 3.7 GiB, 테스트 JVM 최대 힙 1 GiB, 테스트 프로세스 1개로 시작했다. 첫 실행에서 힙 점유율이 99%대에 머물고 전체 가비지 컬렉션이 반복돼 검토자가 실행을 중단했다. 중단 시점에 TurnstileTest에서 연결 오류 2건과 생략 1건이 기록됐다. 원인을 제품 동작으로 단정할 근거는 없다.

완료된 119개 클래스의 결과는 보존했다. TurnstileTest 전체와 미실행 클래스를 합친 24개 클래스에는 [Spring 테스트 컨텍스트 캐시](../../src/test/resources/spring.properties)의 상한을 16에서 4로 낮춘 임시 실행 설정을 적용했다. TurnstileTest 5건을 포함해 161건이 통과했다. 저장소의 기본 설정은 유지했다.

**검토 제안** — 저사양 개발 환경에서 사용할 분할 실행 방법과 캐시 상한 선택 방법을 검토한다. 컨텍스트 재생성에 드는 시간도 비교한다. 이 결과만으로 CI 기본값을 변경하지 않는다.

## 기존 테스트 검증 결과

[테스트 분류](../../gradle/test-groups.properties)의 security·rules·quick과 관련 기능 검사를 격리된 코어 사본에서 실행했다. 중단된 클래스의 결과는 재실행 결과로 대체했다.

| 실행 묶음 | 클래스 | 최종 통과 |
|---|---:|---:|
| 첫 실행에서 완료된 클래스 | 119 | 530 |
| 개인정보·로그·메일·쪽지·복원 등 추가 검사 | 15 | 112 |
| 회원 관리 | 1 | 35 |
| 중단된 클래스 재실행 및 남은 검사 | 24 | 161 |
| **합계** | **159** | **838** |

최종 실패와 생략은 각각 0건이다. 이 중 보안 분류는 115개 클래스, 553건이다. 관리자 OTP와 메뉴 권한, 회원 상태 변경에 따른 세션 처리, 비밀글 열람, 개인정보 마스킹·열람 감사, 사진 메타데이터 제거, 편집기 문서 검증과 운영 프로필 검사가 포함된다. 결과는 검토 기준 커밋의 기존 테스트에 해당한다. 새 제안의 구현 검증과 전체 CI는 별도다.

## Claude Code 교차 검토 요청

[설계 검토 절차](../DOCS_GUIDE.md#설계-검토-docsreview)에 따라 코어와 2cpu-custom의 관련 코드를 대조한다. S01~S07별로 동의·부분 동의·반대, 코드 근거와 반례, 발생 조건과 영향, 개선 비용과 부작용, 담당 범위와 우선순위를 PR 댓글에 남긴다. 공개 댓글에는 실제 개인정보·운영 로그·인증 정보·민감한 재현 절차를 포함하지 않는다. 이번 단계에서는 수정·구현·병합·닫기를 진행하지 않는다.
