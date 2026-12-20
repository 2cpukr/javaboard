# 설계 검토 07 · 테스트 영역별 실행과 공통화

**구현 완료**

[코어 6f7c7eda](https://github.com/2cpukr/javaboard/commit/6f7c7eda) 기준이다. 우선 기존 Gradle 프로젝트에서 관련 테스트를 한 번에 선택하고, 실행 시간과 누락 여부를 확인하는 방안을 제안한다. 별도 Gradle 모듈 분리는 보류한다.

## 측정 결과

동일한 검색·쿼리 테스트 18개를 합쳐 실행했을 때 **55.46초에서 34.08초로 21.38초(38.5%) 줄었다.** 한 환경에서 한 번씩 측정한 표본이다. 전체 테스트 단축률은 아직 모른다.

| 실행 순서 | 선택 범위 | 통과 | 경과 시간 |
|---|---|---:|---:|
| 1 | 템플릿 규칙과 검색어 강조 | 10 | 9.53초 |
| 2 | 검색과 쿼리 통합 | 18 | 34.08초 |
| 3 | 검색만 | 8 | 24.94초 |
| 4 | 쿼리만 | 10 | 30.52초 |

JDK 25, Gradle 9.9.4, H2를 썼다. .env를 제외한 임시 사본에서 DB 관련 환경변수 없이 testClasses를 먼저 완료했다. 아래 각 명령의 전체 경과 시간을 재고 테스트 XML로 통합·분리 실행의 클래스 목록과 개수, 실패·생략 0건을 확인했다. 첫 행은 비교에서 제외했다.

```bash
./gradlew test --tests '*Template*Test' --tests '*SearchHighlighterTest'
./gradlew test --tests '*controller.search.*' --tests '*PageQueriesTest' --tests '*ListColumnsTest'
./gradlew test --tests '*controller.search.*'
./gradlew test --tests '*PageQueriesTest' --tests '*ListColumnsTest'
```

통합 실행의 6개 클래스에서 Spring 기동 로그가 5번 나왔다. 기동 시간 합계는 19.66초(경과 시간의 약 58%)였다. SearchHidingTest와 SiteSearchTest는 같은 환경을 공유했다. 나머지는 캐시 설정, SQL 기록, Hibernate 통계 등이 달랐다. 통합 실행에서도 기동이 5회였으므로 단축분 전체를 컨텍스트 재사용 효과로 볼 수 없다. JVM 준비와 첫 기동 비용도 포함된다.

## 1단계 · 실행 선택과 측정

| 항목 | 제안 | 검증 기준 |
|---|---|---|
| T01 영역별 그룹 | 빠른 단위·규칙 검사, 게시판, 회원, 인증·권한, 관리자, 검색, 쪽지·알림, 파일, 스킨, 앱, MCP, 성능, DB, 브라우저로 분류한다. 기능과 검사 종류를 중복 지정할 수 있게 한다. | 신규 테스트의 분류 누락을 표시한다. 브라우저·실제 PostgreSQL·매뉴얼은 기존 선택 실행 조건을 지킨다. |
| T02 한 번에 실행 | [Gradle 필터와 JUnit 태그](https://docs.gradle.org/current/userguide/java_testing.html)를 비교한다. 여러 그룹의 합집합을 한 test 작업에서 실행한다. | 개별 실행의 테스트 ID 합집합과 일치하고 중복이 없어야 한다. 오타·빈 선택은 알리고 옵션 없는 전체 test는 유지한다. |
| T10 시간 보고 | 그룹별 경과 시간, 기동 횟수, 느린 클래스, 실행·생략·실패 수를 요약한다. | 같은 커밋에서 준비 실행 후 순서를 바꿔 3회 이상 반복하고 중앙값을 비교한다. Gradle 캐시로 실행하지 않은 결과는 제외한다. |

제안 명령은 `./gradlew testQuick`과 `./gradlew test -Pgroups=board,security,performance`이다. 현재는 위의 --tests 명령만 사용한다. 예를 들어 비밀글 권한 변경은 게시판과 보안, 검색 쿼리 변경은 검색과 성능을 함께 고른다.

## 2단계 · 공통 환경과 데이터 준비

- **T03 Spring 환경.** [WithRecordedMail](../../src/test/java/com/javaboard/support/WithRecordedMail.java)처럼 같은 설정을 공유한다. [Spring 캐시 기준](https://docs.spring.io/spring-framework/reference/testing/testcontext-framework/ctx-management/caching.html)에 따라 설정이 실제로 같은지 확인한다. PageQueriesTest와 AdminPageQueriesTest는 ACL 캐시 조건이 달라 일괄 통합하지 않는다. 기동 횟수와 실행 순서별 결과를 비교한다.
- **T04 테스트 데이터.** 테스트 메서드가 있는 소스 278개 중 182개가 Spring Boot 기반으로 분류됐다. [BoardWebTest](../../src/test/java/com/javaboard/controller/board/BoardWebTest.java)와 AdminWebTestSupport의 공통 준비 코드부터 회원·관리자·게시판 생성 도우미로 나눈다. 클래스별 계정 이름과 데이터 격리를 유지한다. 양쪽 저장소에서 실제로 쓰는 부분만 testFixtures에 둔다.
- **T05 인코딩.** 91개 파일에서 passwordEncoder.encode 호출을 확인했다. 반복 비용을 먼저 재고 일반 데이터 생성에 한해 같은 준비 작업 내에서 결과를 재사용한다. 인증·비밀번호 변경 검사는 실제 인코더를 유지한다. 해시를 파일에 저장하지 않는다.
- **T06 대기.** [EmergencyAlertsTest](../../src/test/java/com/javaboard/controller/admin/emergency/EmergencyAlertsTest.java#L164)의 5초 대기는 시간 주입과 기존 MutableClock으로 대체할 수 있는지 검토한다. 제한 직전과 만료 직후를 모두 검사한다. 비동기 작업은 완료 조건과 최대 대기 시간을 둔다.

## 3단계 · 브라우저와 자동 선택

- **T07 Chromium.** 브라우저 테스트 13개 클래스에서 [클래스별 기동](../../src/test/java/com/javaboard/support/BrowserTestSupport.java#L36-L48)과 동일 실행 스레드 내 프로세스 재사용을 비교한다. 테스트마다 BrowserContext를 닫고 쿠키·세션·콘솔 오류를 격리한다. CSP 오류 검사를 유지한다.
- **T08 변경 파일 자동 선택.** 제안 명령은 `./gradlew testChanged`이다. 비교 기준과 추가·수정·삭제·이름 변경 파일, 선택 근거를 출력한다. 템플릿은 규칙과 관련 화면, 저장소 쿼리는 기능과 성능 검사를 묶는다. 공통 보안·마이그레이션·빌드 설정·미분류 변경이나 비교 기준 불명확 시 전체 검사로 돌린다. 필요한 선택 실행이 생략되면 따로 표시한다.
- **T09 병렬 실행.** 공유 상태가 없는 단위·규칙 검사부터 제한적으로 측정한다. 공유 H2, 설정 변경, [정적 SQL 기록](../../src/test/java/com/javaboard/support/SqlLog.java), 외부 서비스 대역은 우선 순차 실행한다. 메모리 사용량과 반복 실행 실패를 시간과 함께 비교한다.

## 교차 검토 요청

Claude Code는 코어와 2cpu-custom의 테스트 기반을 대조하고 T01~T10별로 동의·부분 동의·반대, 근거와 반례, 영향과 발생 가능성, 최소 변경안과 부작용, 우선순위를 PR 댓글로 남겨 주세요. 특히 1단계만 먼저 적용할 때의 누락 방지 방법과 실제로 공유할 수 있는 설정을 확인해 주세요. 검토 중에는 구현·병합하지 않습니다.

## 교차 검토

Claude Code가 [코어 6f7c7eda](https://github.com/2cpukr/javaboard/commit/6f7c7eda)와 2cpu-custom c412bee를 읽고 [PR #302 댓글](https://github.com/2cpukr/javaboard/pull/302#issuecomment-7887896711) 12개로 답했다. 측정은 4코어 컨테이너, JDK 25, 테스트 힙 4g, 각 1회다. 바꾼 사본은 측정용 임시 사본이고 커밋하지 않았다.

| 실행 | 경과 | 결과 |
|---|---:|---|
| main 그대로 | 416초 | 1,174개 중 1개 실패(main에서도), 89개 생략(선택 실행) |
| 테스트에서만 BCrypt 강도 10→4 | 306초(클래스 합 293초) | 같음, -108초 |
| + `containsSubsequence` 두 줄을 indexOf로 | 266초(클래스 합 251초) | 같음, -42초 더 |
| main + Gradle 포크 2개 | 273초 | 순서 의존 실패 1개 더(AppAccountTest) |
| 브라우저 테스트 13개 클래스 | 168초 | 1개 실패(main에서도), Chromium 기동 합 1.8초 |

| 항목 | Claude 의견 | 근거 |
|---|---|---|
| T01 그룹 | 부분 동의 | 테스트 패키지가 main과 같은 기능별 모양이라 `@Tag` 대신 패키지·이름 패턴 파일 하나로 정의. 어느 그룹에도 없는 클래스는 실패로 알림 |
| T02 한 번에 실행 | 동의 | 실행마다 Gradle·JVM·첫 컨텍스트 10~15초. 18개 측정의 단축은 대부분 이 비용. 최종 판정은 전체 테스트 |
| T03 환경 공유 | 부분 동의, 나중 | 컨텍스트 33개 기동 77초, 캐시 한도 64로 올려도 33개(밀림 없음). SQL 세기 설정 묶음·가짜 서버 묶음만 합치면 10~20초 |
| T04 데이터 도우미 | 동의, 나중 | 시간보다 신뢰성. raw `INSERT INTO` 50곳, `MarketBoardTest`가 V104의 NOT NULL 칸 때문에 깨짐 |
| T05 인코딩 재사용 | 방법 반대 | BCrypt가 CPU 샘플의 38%, 그중 85%가 서버 로그인 확인. 테스트에서만 강도 4로 낮추는 편이 -108초이고 코드가 단순 |
| T06 고정 대기 | 동의, 나중 | `EmergencyAlertsTest` 5초가 대부분, 나머지 동시성 대기는 그대로 |
| T07 Chromium | 반대 | 13번 기동 합 1.8초(1%) |
| T08 자동 선택 | 동의, CI 뒤 | 오늘 "바뀐 부분만" 규칙으로 main에 실패 2건. 선택은 로컬 도구, 머지 판정은 CI 전체 테스트 |
| T09 병렬 | 동의, 순서 의존 정리 뒤 | 포크 2개 -34%, 숨어 있던 순서 의존 1건 드러남 |
| T10 보고 | 동의 | 테스트 XML 요약 스크립트 하나. 느린 메서드 상위 목록으로 A2를 찾음 |

추가 발견:
- A1. BCrypt: T05.
- A2. AssertJ `containsSubsequence`가 큰 한글 HTML에서 문자열을 계속 잘라 복사함. 한 메서드가 20~27초. 81곳.
- A3. PR마다 전체 테스트를 도는 CI가 없음(migrations·manual만).
- A4. main 실패 2건: `MarketBoardTest`(a077beba), `BoardFeaturesBrowserTest` 상담 문의(afbfad7a).
- A5. `AppAccountTest` 순서 의존.
- A6. AGENTS "5" 테스트 범위 문구.

## 최종 결정

메인테이너가 Claude 권고대로 정했다(2026-12-20, "클로드의 의견을 review에 넣고, pr을 잠궈주고, 클로드 추천 처럼 개선해줘. pr마다 전체 테스트 돌리는 ci를 먼저 두고"). 리뷰 PR #302는 병합하지 않고 닫는다.

| 구분 | 항목 |
|---|---|
| 먼저 | A3 PR마다 전체 테스트 CI. 브라우저 테스트는 화면·스크립트가 바뀐 PR에서 |
| 지금 | A4 main 실패 2건 고침, A1·T05 테스트에서만 BCrypt 강도 4(운영 강도 10은 테스트로 고정), A2 순서 검사 공통 헬퍼와 다시 쓰지 않게 막는 검사, T01 패키지 패턴 그룹과 미분류 검사, T02 `-Pgroups` 한 번에 실행, T10 시간 보고, A6 AGENTS 문구 |
| 나중 | T08 변경 파일 자동 선택, T03 두 묶음만, T04 데이터 도우미(raw SQL부터), T06 `EmergencyAlertsTest` 5초, T09 포크 2개(A5 정리 뒤) |
| 하지 않음 | T07 Chromium 재사용, T05의 해시 재사용 |

같은 날 메인테이너가 "깨지는 테스트 수정하고, 개선도 다 해줘"라고 해, "나중" 항목도 같은 개선 PR에서 했다.

## 구현·검증 결과

개선 PR(브랜치 `claude/project-thread-lo8b74`, 0.1.72-beta)에서 구현했다. 작업 기록은 [2026-12-20-test-groups-fixes.txt](../prompts/2026-12-20-test-groups-fixes.txt).

| 항목 | 구현 |
|---|---|
| A3 CI | `.github/workflows/tests.yml`(모든 PR·main, 전체 테스트, 요약은 실행 Summary), `browser-tests.yml`(화면·스크립트·컨트롤러가 바뀐 PR과 매일) |
| A4 | `MarketBoardTest`는 포인트 규칙을 엔티티로 저장, 상담 문의 브라우저 테스트는 비회원 비밀번호 입력 |
| A5 | `AppAccountTest`가 선택 동의를 스스로 끄고 시작, 마케팅 동의를 켠 `MarketingAdminTest`·`MarketingConsentReminderTest`는 끝날 때 끔 |
| A1·T05 | `support/CheapPasswordHashing`(testFixtures, `spring.factories`), 운영 비용 10은 `MigratedPasswordEncoder.STRENGTH`와 테스트로 고정 |
| A2 | `support/TextOrder.inOrder`(testFixtures) 75곳, 목록 6곳은 그대로, `TestHelperUsageTest`가 다시 쓰는 것을 막음 |
| T01·T02 | `./gradlew test -Pgroups=...`: 패키지 이름이 곧 그룹, 종류 그룹(quick·rules·performance·browser)은 `gradle/test-groups.properties`, 패턴이 클래스를 못 찾으면 `TestGroupsTest` 실패 |
| T08 | `scripts/test-changed.py`: 바뀐 파일로 그룹 선택, 공통 기반·마이그레이션·모르는 경로는 전체, quick은 늘, 화면이면 `--browser` |
| T10 | `scripts/test-report.py` |
| T03 | `@WithSqlCounts`(HomeQueriesTest·ListColumnsTest), MemberAclTest를 AclQueryCountTest와 같은 설정으로. 가짜 서버 묶음은 하지 않음: 클래스마다 서버 상태(보낸 메시지, 응답 규칙)를 따로 두는데, 합치면 그 상태를 나눠 써야 하고 줄어드는 기동은 2~3번(약 4초) |
| T04 | 엔티티 표 raw INSERT 3곳(SocialLoginWebTest, AdminReadOnlyMenuTest, AdminScreensBrowserTest)을 엔티티로. 마이그레이션 테스트의 raw SQL과 로그·통계 표는 그대로(그 시점 스키마·날짜를 일부러 씀). 도우미 모으기는 기능을 고칠 때 그 테스트부터 |
| T06 | `EmergencyAlertsTest`: 5초 대기 대신 바로 다시 보내면 429인지 확인하고 마지막 발송 시각을 5초 앞으로 옮김 |
| T09 | Gradle 테스트 JVM 2개가 기본(`-PtestForks=1`로 하나) |
| A6 | AGENTS "5", CLAUDE.md, README "테스트"·"Pull Request 보안 검사", DEVELOPMENT, COMMON_CODE |

측정(4코어 컨테이너, JDK 25, build.gradle 기본 힙 1g, 각 1회):

| 실행 | 경과 | 결과 |
|---|---:|---|
| 개선 전 main(6f7c7eda, 힙 4g) | 416초 | 1개 실패 |
| 개선 뒤, JVM 하나 | 241초 | 1,197개 중 실패 0, 생략 96(선택 실행) |
| 개선 뒤, JVM 둘(기본) | 200초 | 실패 0 |
| 브라우저 테스트 13개 클래스 | 141초(전 168초) | 88개 실패 0 |
| `-Pgroups=quick` | 8초 | 규칙 검사 13개 클래스 |

남은 것: 2cpu-custom도 `CheapPasswordHashing` 등록과 `TextOrder`로 바꾸기(이 PR 머지 뒤 사이트 저장소 PR), 2cpu-custom CI(javaboard를 옆에 받아 합친 빌드). 실제 PostgreSQL 테스트는 이번 변경과 상관없어 돌리지 않았다.
