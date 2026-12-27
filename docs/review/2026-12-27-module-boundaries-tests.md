# 기능과 테스트의 모듈 경계 재검토

**구현 완료, 항목마다 PR 하나** (리뷰 [PR #759](https://github.com/2cpukr/javaboard/pull/759)는 병합하지 않고 닫음)

[코어 3a08bd439](https://github.com/2cpukr/javaboard/commit/3a08bd439)와 [2cpu-custom d85ad96](https://github.com/2cpukr/2cpu-custom/commit/d85ad96) 기준이다. [테스트 공통화](2026-12-20-test-groups.md)와 [코드 구조 검토](2026-12-21-code-structure-maintainability.md) 이후 남은 경계를 확인했다. 우선 로컬에서 선택한 검사가 실제로 실행되는지 바로잡고, 기능을 변경할 때 함께 정리할 수 있는 경계부터 검토하자.

## 유지할 구조

- 코어 service 아래 Java 소스 960개, 최상위 기능 패키지 58개를 조사했다. 일반·정적 import에서 얻은 서로 다른 기능 간 방향성 있는 참조 330개에 순환은 없었다. 이 검사는 실행 시점의 빈 의존 관계나 모든 하위 패키지의 독립성을 보장하지 않는다.
- 사이트는 코어 testFixtures의 WebIntegrationTest, AdminRefusalTestSupport, AllScreensBrowserTestSupport, ScreenQueriesTestSupport, VisitorAccessTestSupport를 실제로 사용한다. 이 공통 기반을 유지한다. 지금은 별도 Gradle 프로젝트로 분리할 근거가 약하다.
- 게시판 밖의 11개 서비스 패키지, 20개 파일이 repository.board의 이름이 Repository로 끝나는 타입을 직접 import한다. 기존에 허용한 스킨·집계용 조회까지 일괄 포장하지 않는다. 상태 변경이나 정책이 여러 곳에 나뉘는 사례부터 본다.

## 먼저 검토할 테스트 실행 문제

### T01 · 높음 · 로컬에서 --browser 요청이 사라지는 경우

[변경 파일 선택기](../../scripts/test-changed.py#L199-L216)는 전체 테스트로 전환되지 않았고 화면 표시가 있을 때만 브라우저 환경변수를 설정한다. [BrowserTest](../../src/testFixtures/java/com/javaboard/support/BrowserTest.java#L17-L19)는 환경변수가 없으면 생략된다. 기본 환경에서 변경 파일 목록과 Gradle 호출을 대역으로 바꿔 실제로 넘기는 명령과 환경을 확인했다.

| 변경 파일 | --browser 지정 결과 | 예상 영향 |
|---|---|---|
| static/site-ui/editor.js | browser,quick 및 환경변수 true | 정상 선택 |
| templates/admin/layout.html | 전체 test, 환경변수 미설정 | 공통 화면을 수정해도 브라우저 생략 |
| 두 파일 함께 | 전체 test, 환경변수 미설정 | 변경 범위를 넓히면 앞서 포함한 검사도 생략 |
| browser/EditorBrowserTest.java | 해당 클래스와 quick, 환경변수 미설정 | 변경한 브라우저 클래스 자체가 생략 |

[CI](../../.github/workflows/tests.yml#L64-L70)는 화면 여부를 따로 결정한다. 위 결과는 로컬 선택기에 해당한다. 실행할 그룹의 범위와 브라우저 활성화 여부를 독립적으로 결정하고, 공통 레이아웃과 브라우저 테스트 파일 자체도 인식하자. [선택기 테스트](../../src/test/java/com/javaboard/support/TestChangedScriptTest.java)에 네 경우와 옵션 없는 경우를 넣고 환경변수와 선택된 클래스를 함께 검사한다. 실제 Chromium 실행 시 생략 수까지 확인한다.

### T02 · 중간 · 다섯 분류의 합계가 같아도 중복 실행이 숨어 있다

[그룹 정의](../../gradle/test-groups.properties#L35-L43)에서 SecurityTest 클래스는 보안, InParallel 메서드는 데이터로 분류한다. [Gradle](../../build.gradle#L189-L206)은 기능 단독 실행에서만 InParallel을 제외한다. 다음 두 메서드가 보안과 데이터에 모두 선택됐다.

- [InquiryPersonalInfoSecurityTest](../../src/test/java/com/javaboard/controller/board/InquiryPersonalInfoSecurityTest.java#L172)의 askingInParallelDoesNotPassTheLimit
- [MemberInfoViewLimitSecurityTest](../../src/test/java/com/javaboard/controller/admin/member/MemberInfoViewLimitSecurityTest.java#L105)의 askingInParallelDoesNotPassTheLimit

[TestGroupsTest](../../src/test/java/com/javaboard/support/TestGroupsTest.java#L46-L54)는 클래스 중복만 검사한다. [시간 보고](../../scripts/test-report.py#L34-L40)는 메서드 이름을 먼저 본다. 분류 우선순위를 두 곳에서 맞추고 메서드 단위로 누락·중복을 검증하자. 기능과 데이터처럼 여러 그룹을 함께 선택할 때 정당한 테스트까지 제외하지 않도록 합집합도 검사한다.

## 기능 경계 개선 후보

### M01 · 중간 · 문의 데이터 형식을 스킨과 분리

[GuestInquiryBoardSkin](../../src/main/java/com/javaboard/service/board/skin/GuestInquiryBoardSkin.java#L30-L41)이 이름·연락처·동의의 저장 칸과 동의 표기를 정의한다. [저장](../../src/main/java/com/javaboard/service/board/inquiry/GuestInquiryService.java#L83-L92), [내 문의](../../src/main/java/com/javaboard/service/board/inquiry/GuestInquiryMine.java#L138-L139), [보관 기간 정리](../../src/main/java/com/javaboard/service/board/inquiry/GuestInquiryRetention.java#L47-L63)가 이 스킨을 참조한다. 반대로 [InquiryBoardSkin](../../src/main/java/com/javaboard/service/board/skin/InquiryBoardSkin.java#L7)은 inquiry의 집계를 참조한다.

[ModuleBoundaryTest](../../src/test/java/com/javaboard/config/ModuleBoundaryTest.java#L97-L105)가 보는 최상위 board 안에서 생기는 하위 패키지 간 상호 참조다. 저장 칸과 동의 형식의 읽기·쓰기를 한 곳으로 모으고 스킨은 표시를 담당하게 하는 방안을 검토한다. 이전 글의 저장 형식과 만료 대상이 그대로여야 한다. 이 분리만으로 모든 스킨 참조가 없어지는 것은 아니다.

### M02 · 중간 · 회원 동의 변경의 책임

[MarketingConsentReminders](../../src/main/java/com/javaboard/service/marketing/MarketingConsentReminders.java#L81-L87)가 회원 저장소로 대상자를 고르고, [MarketingConsentReminder](../../src/main/java/com/javaboard/service/marketing/MarketingConsentReminder.java#L54-L70)는 잠금·재확인·통지일 갱신을 직접 처리하면서 철회만 [MemberConsentService](../../src/main/java/com/javaboard/service/member/MemberConsentService.java#L152-L174)에 맡긴다.

기능 오류는 확인되지 않았다. 대상자 조회와 동의 상태 변경은 회원 모듈, 일정과 채널 선택은 마케팅 모듈로 구분할 실익을 검토한다. 단순 위임 메서드만 늘어난다면 보류한다. 회원별 트랜잭션, 잠금 후 재확인, 중복 통지 방지와 철회 감사 기록은 유지해야 한다.

### M03 · 중간 · 게시판 조회와 앱 응답의 결합

[ArticleQueryService](../../src/main/java/com/javaboard/service/board/ArticleQueryService.java#L245-L265)의 내부 레코드 RecentArticle을 [앱 홈](../../src/main/java/com/javaboard/dto/app/AppHomeView.java#L11-L14), [최근 글](../../src/main/java/com/javaboard/dto/app/AppRecentPage.java#L12), [글 목록](../../src/main/java/com/javaboard/dto/app/AppArticlePage.java#L20)이 응답에 그대로 쓴다. 내부 조회 모델 변경이 세 화면의 JSON에 동시에 반영될 수 있다.

먼저 세 응답의 필드와 자료형을 검증하는 테스트를 확인한다. 같은 계약을 공유한다면 서비스 밖의 공용 조회 타입으로 두고, 앱과 웹 요구가 달라질 때만 별도 변환을 고려한다. 공개 API 변경은 제안하지 않는다.

## 테스트 기반 개선 후보

### T03 · 중간 · 게시판 테스트 상속 범위 축소

[BoardWebTest](../../src/test/java/com/javaboard/controller/board/BoardWebTest.java#L39)는 회원 준비, ACL, 글·답글, 편집기 사진, 질문 상태, 앱 파일 업로드까지 제공한다. 직접 상속 선언 138개 중 87개가 controller/board 밖에 있다. 상속 수만으로 모두 중복이라고 판단할 수 없다.

[PlainHttpSessionTest](../../src/test/java/com/javaboard/config/PlainHttpSessionTest.java#L16-L30)는 게시판 동작을 쓰지 않는다. 기존 [TestMembers](../../src/testFixtures/java/com/javaboard/support/TestMembers.java#L40-L53)와 WebIntegrationTest만으로 대체할 첫 후보이다. 테스트 전용 계정 준비, 사진·업로드 도우미를 사용하는 곳부터 나누고 2cpu-custom도 쓰는 기반 클래스의 공개 메서드는 유지한다.

### T04 · 낮음 · 테스트 도우미 사용 규칙을 파일 단위로 확인

[TestHelperUsageTest](../../src/test/java/com/javaboard/support/TestHelperUsageTest.java#L18-L51)의 기존 설정 SQL 52개와 회원 직접 생성 112개는 각 패턴에 걸린 파일 수의 상한이다. 기존 한 파일을 정리하면서 새 파일에 같은 패턴을 넣으면 총수가 늘지 않는다. 실제로 그런 변경이 있었다는 뜻은 아니다. 새 파일 유입을 검사하려면 기준 브랜치와 경로 집합의 차이를 비교하거나 기존 예외 목록을 줄여 가는 방안을 검토한다. 이름 변경과 마이그레이션 테스트 예외의 관리 비용도 비교한다.

## 교차 검토 결론

Claude Code가 main `68da33e22`에서 T01·T02를 직접 재현하고 나머지는 두 저장소의 실제 사용처와 대조했다. 댓글로 두 번 주고받은 뒤 무엇을 고칠지는 일곱 항목 모두 의견이 같아졌다([교차 검토](https://github.com/2cpukr/javaboard/pull/759#issuecomment-8118714163), [Codex의 답](https://github.com/2cpukr/javaboard/pull/759#issuecomment-8118785824), [최종 검토](https://github.com/2cpukr/javaboard/pull/759#issuecomment-8118876665)).

| 항목 | 확인한 것 | 결론 |
|---|---|---|
| T01 | 브라우저 테스트 파일을 바꾸고 `--browser`로 돌리면 11개가 모두 생략되고 성공으로 끝났다. 환경변수를 주면 같은 테스트가 실제로 돌았다 | 가장 먼저 고친다 |
| T02 | 보안과 데이터에서 두 번 도는 테스트 2개(약 1.5초). 빠진 테스트는 매뉴얼 사진 2개뿐. 이름이 `Test`로 끝나지 않는 클래스는 다섯 분류 어디에도 들지 않는데 아무 검사도 잡지 못한다(새로 찾음) | 우선순위 낮음. 이름 검사와 함께 고친다 |
| M03 | 앱이 받는 글 목록의 JSON 이름 7개를 바꿔도 관련 테스트 477개가 모두 통과했다 | 타입은 그대로 두고 응답 필드를 테스트로 지킨다 |
| T04 | 한 파일이 정리되고 다른 새 파일에 같은 패턴이 들어온 일이 실제로 있었다 | 숫자 대신 파일 목록으로. 새 예외와 없어진 예외를 모두 잡는다 |
| M01 | 저장 형식만 옮겨서는 스킨과 문의의 상호 참조가 풀리지 않는다. `InquiryBoardSkin` 하나를 옮기면 풀린다 | 스킨 이동만 |
| M02 | 잠금, 재확인, 통지, 기록이 한 트랜잭션에 모여 있다 | 지금대로 |
| T03 | 게시판 밖의 87개 중 61개가 게시판 도우미를 실제로 쓴다 | 한꺼번에 바꾸지 않는다 |

방법이 갈린 세 곳은 이렇게 정리했다. T01의 두 번 실행은 결과를 따로 보관하지 않고 앞이 실패하면 멈춘다. 브라우저 테스트가 0건이면 실패로 보는 검사는 넣지 않는다(환경변수가 넘어가면 Chromium이 없을 때 실패하고, 맞는 테스트가 없으면 Gradle이 실패한다). T02의 비교는 Gradle을 여섯 번 돌리지 않고 JUnit이 찾은 목록으로 `TestGroupsTest` 안에서 한다.

## 최종 결정

메인테이너 결정(2026-12-27): T01, T02(이름 검사 포함), M03의 응답 테스트에 더해 **T04와 M01의 스킨 이동까지 지금 고친다.** 항목마다 PR 하나로 하고, 리뷰 PR #759는 닫는다.

| 하지 않는 것 | 까닭 |
|---|---|
| M01의 문의 저장 형식 분리 | 상호 참조가 풀리지 않고, 동의 표기가 달라지면 보관 기간 정리가 옛 문의를 놓칠 수 있음 |
| M02 회원 동의 책임 나누기 | 나누면 더 복잡해짐. 같은 상태를 바꾸는 곳이 더 생기면 다시 봄 |
| M03의 타입 이동 | 옮겨도 JSON과 위험이 그대로임 |
| T03 상속 일괄 변경 | 대부분 실제로 쓰는 도우미임. 새 테스트는 `TestMembers`부터 씀 |

## 구현·검증 결과

| 항목 | PR | 결과 |
|---|---|---|
| T01 | [#761](https://github.com/2cpukr/javaboard/pull/761) | `--browser`면 전체를 돌리는 변경도 브라우저 테스트를 이어서 돌리고, 바뀐 브라우저 테스트는 그 클래스만 실제로 돈다. 옵션이 없으면 빠졌다고 알린다. `TestChangedScriptTest`가 가짜 `gradlew`로 넘어가는 환경변수까지 본다 |
| T02 | [#763](https://github.com/2cpukr/javaboard/pull/763) | 한 분류만 고르면 `InParallel` 메서드는 데이터에서만 돈다. `TestGroupsTest`가 JUnit이 찾은 모든 테스트의 분류가 정확히 하나인지 본다(예외는 매뉴얼 사진 클래스 하나). Gradle 실행 계획으로 대조: 1,235 + 156 + 408 + 481 + 173 = 2,453, 겹침 0, 빠진 것은 매뉴얼 2개뿐 |
| M03 | [#766](https://github.com/2cpukr/javaboard/pull/766) | `AppArticleListFieldsTest`가 첫 화면 `recent`, 최근 글 `rows`, 다른 게시판 공지 `globalNotices`, 게시판 `rows`의 필드 이름·자료형·값을 본다(아이콘과 카테고리는 있는 글과 없는 글로). 필드 이름을 바꾸거나 숫자를 글자로 바꾸면 실패하는 것을 확인했다. 새 필드는 더해도 된다. 서비스 코드와 JSON은 그대로 |
| T04 | [#767](https://github.com/2cpukr/javaboard/pull/767) | 숫자 상한 52·112를 `gradle/test-old-helpers.txt`의 파일 목록으로 바꿨다. 목록에 없는 파일이 도우미를 쓰지 않거나, 이미 옮긴 파일의 줄이 남아 있으면 `TestHelperUsageTest`가 그 파일 이름을 대며 실패한다. 목록만 바뀌면 `test-changed.py`는 `quick`만 돌린다 |
| M01 | [#769](https://github.com/2cpukr/javaboard/pull/769) | `InquiryBoardSkin`을 `service/board/inquiry`로 옮겨 스킨이 문의를 참조하지 않는다(바탕 `QuestionBoardSkin`은 공개). 스킨 id, 순서, 저장 칸, 동의 표기는 그대로. `ModuleBoundaryTest`가 다시 참조하지 못하게 막는다 |

### 사전 검토의 실행 계획

[사전 검토 기록](../prompts/2026-12-27-module-boundaries-tests.txt) 기준으로 코어 quick 46개가 통과했다. 다음 명령은 분류별로 실행 직후 build/test-results/test의 XML을 따로 보관하고 testcase의 classname과 name 쌍을 비교한다. 실행할 때마다 같은 결과 폴더를 덮어쓰므로 이전 결과를 먼저 보관한다.

```sh
./gradlew test --test-dry-run -Pgroups=security
./gradlew test --test-dry-run -Pgroups=data
# 같은 방식으로 feature, performance, screen도 각각 확인
./gradlew test --test-dry-run
```

| 실행 계획 | 기능 | 성능 | 화면 | 보안 | 데이터 | 단순 합계 | 중복 제거 |
|---|---:|---:|---:|---:|---:|---:|---:|
| 다섯 분류 | 1,230 | 156 | 407 | 478 | 173 | 2,444 | 2,442 |

필터 없는 전체 계획은 2,444건이었다. 다섯 분류에 없는 두 건은 [매뉴얼 촬영 전용](../../src/test/java/com/javaboard/manual/AdminManualScreenshots.java#L44-L45)으로, 일반 기능 테스트 누락으로 보지 않는다. 이 수치는 선택 결과이며 전체 테스트 통과 수가 아니다. 브라우저·실제 PostgreSQL·사이트 통합 테스트는 실행하지 않았다.
