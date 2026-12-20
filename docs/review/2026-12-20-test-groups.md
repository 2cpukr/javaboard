# 설계 검토 07 · 테스트 영역별 실행과 공통화

**Claude Code 교차 검토 대기**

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

## 최종 결정

메인테이너 결정 전이다. 채택·보류·기각과 근거를 여기에 기록한다.

## 구현·검증 결과

[사전 측정 기록](../prompts/2026-12-20-test-groups.txt)만 있다. 전체·브라우저·실제 PostgreSQL·사이트 테스트는 실행하지 않았다. 채택한 항목은 개선 PR과 검증 결과를 연결한다.
