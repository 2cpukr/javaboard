# 01. javaboard와 2cpu-custom의 책임 분리

**2026-12-18 초안 · 2026-12-19 메인테이너 승인 · 2026-12-19 구현 완료**

검토 기준은 [javaboard bbbd23e](https://github.com/2cpukr/javaboard/tree/bbbd23e68bc9ad6d5fb7acce3e78caae5a545061)와 [2cpu-custom 1ca67c8](https://github.com/2cpukr/2cpu-custom/tree/1ca67c846cbd389eb64f0f2eb934f6c42117814f)이다. 두 저장소의 소스와 변경 이력을 읽었다. 서버 실행과 브라우저 검증은 하지 않았다.

## 검토 배경과 결론

2cpu가 코어를 수정하지 않고 업데이트를 받으면서 자체 화면과 기능을 유지할 수 있는지 검토했다. **현재 두 저장소와 빌드 방식을 유지하고, 화면 변경이 두 저장소에 중복되는 부분부터 줄이자.** 우선 모바일 출석 경로(R05)를 확인하고, 사이드바 중복(R01)을 줄이기 전에 결합 화면 테스트(R06)로 현재 동작을 기록하는 순서를 제안한다.

- 사이트의 `settings.gradle`이 Gradle `includeBuild`로 코어를 가져오고 `build.gradle`이 코어의 진입점으로 실행한다. 코어에서 사이트를 참조할 필요가 없다.
- 사이트의 `TwoCpuAdminController`는 코어의 `@AdminMenu`, `@AdminPage`, `SiteSettingService`를 사용한다. 사이트 전용 메뉴와 설명은 사이트에서 관리한다.
- 코어의 [CustomScreensConfig](../../src/main/java/com/javaboard/config/custom/CustomScreensConfig.java)는 일반 화면을 외부 폴더, 사이트 JAR의 custom, 코어 순으로 찾는다. 기존 관리자 화면은 보호하고 사이트 JAR에 새 관리자 화면을 추가할 수 있다.

## Codex 최초 검토 의견

### R01. 사이드바에서 같은 마크업을 두 번 관리한다

[코어 사이드바](../../src/main/resources/templates/fragments/sidebar.html)와 사이트의 `custom/templates/fragments/sidebar.html`을 비교하면 로그인 카드 장식, 레벨·닉네임 배치, 아이디와 통계 표시가 주로 다르다. 게시판 메뉴와 회원그룹 표시는 거의 같다. 코어에서 메뉴를 고쳐도 사이트가 복사한 부분에는 반영되지 않는다.

기존 `member-actions`처럼 먼저 게시판 메뉴를 코어 조각으로 분리해 양쪽에서 사용하자. 로그인 카드 장식은 사이트 CSS로 처리할 수 있는지 살펴본다. 프로필은 아이디가 HTML에도 출력되지 않아야 하므로 별도 조각으로 교체할 가치가 있다. 변경 전후에 비회원과 회원에게 보이는 게시판이 각각 같은지 확인한다.

### R02. 기본 머리글이 사용하지 않는 배너 위치도 관리자에게 보인다

[BannerSlot](../../src/main/java/com/javaboard/domain/banner/BannerSlot.java)의 `HEADER_SMALL`과 `HEADER_LARGE`는 2cpu 머리글에서 사용한다. 기본 머리글에는 출력 위치가 없지만 `BannerGroupPageController`는 모든 enum 값을 제공한다. 기본 설치에서 관리자가 위치를 지정해도 배너가 보이지 않을 수 있다.

우선 관리자 안내에 해당 위치를 사용하는 템플릿이 필요하다고 명시하는 방안과 사용 가능한 위치만 표시하는 방안을 비교하자. 새 위치가 더 필요해질 때 사이트별 등록 방식을 검토한다. 기존 저장값과 관리 화면 호환성을 확인하기 전에는 enum 변경을 보류하자는 의견이다.

### R03. 출석 기능과 화면 배치의 변경 기준을 구분한다

[출석 화면](../../src/main/resources/templates/attendance.html)은 달력, 오늘 출석, 순위, 규칙을 조각으로 나누고 세 칸 배치를 기본으로 사용한다. [배치 변경 이력](https://github.com/2cpukr/javaboard/commit/3c813e0)에는 2cpu 화면을 참고한 이유가 나온다. 다른 사이트도 쓸 수 있는 배치라면 그대로 유지할 수 있다.

출석 판정과 포인트 계산은 코어에서 유지하자. 2cpu만 카드 순서를 바꾸고 싶을 때 기존 조각을 재사용할 수 있는지 먼저 확인한다. 사이트가 전체 화면을 복사해야 한다면 배치 부분만 교체하는 방안을 검토한다.

### R04. 사이드바 폭이 코어의 HTML 구조에 묶여 있다

사이트 `custom/static/site-ui/custom.css`의 `.grid:has(> div > #site-sidebar)`는 [기본 레이아웃](../../src/main/resources/templates/layouts/default.html)의 중간 div와 열 배치에 의존한다. 코어에서 요소를 하나 더 감싸면 사이트의 170px 지정이 사라질 수 있다.

코어에 레이아웃 전용 클래스나 폭을 지정하는 CSS 변수를 제공하는 방안을 비교하자. 기본 화면의 4열 배치와 사이트의 고정 폭을 모두 유지하고, 1024px 경계 양쪽에서 본문과 사이드바 순서를 확인한다.

### R05. 모바일에서 출석 링크가 사라질 수 있다

[quick-icons.html](../../src/main/resources/templates/fragments/quick-icons.html)은 출석이 켜져 있어도 메뉴가 구성되면 출석 아이콘을 숨긴다. 사이트 사이드바의 메뉴는 `hidden lg:block`이고 사이트 머리글에는 메뉴가 없다. 따라서 메뉴에 출석 링크를 넣어도 좁은 화면에서는 두 경로가 모두 숨겨진다. 코어 기본 사이드바도 같은 조건을 사용한다.

출석을 켜고 로그인한 뒤 아래 조합에서 홈과 게시판을 각각 확인한다. 다른 경로 유무는 브라우저에서 확인할 사항이다.

| site.menu | 좁은 화면에서 예상되는 사이드바 | 넓은 화면에서 예상되는 사이드바 |
|---|---|---|
| 비어 있음 | 출석 아이콘 | 출석 아이콘 |
| 출석 링크 포함 | 두 경로 모두 숨김 | 메뉴 링크 |
| 게시판 코드만 지정 | 두 경로 모두 숨김 | 두 경로 모두 숨김 |

메뉴에서 출석을 의도적으로 제외한 경우와 링크를 넣었지만 화면 폭 때문에 보이지 않는 경우를 구분해야 한다. 후자는 모바일 메뉴 제공과 작은 화면에서 아이콘 유지 중 어느 쪽이 적절한지 검토하자.

### R06. 사이트와 코어를 함께 사용하는 화면을 검증한다

검토 시점에 사이트 저장소에 자체 테스트가 없다. 코어만 검사하면 사이트 템플릿의 조각 이름 오류나 관리자 메뉴 연결 문제를 놓칠 수 있다.

사이트 저장소에서 결합한 애플리케이션으로 비회원·회원 홈, 사이트 로고와 프로필, 관리자 메뉴 권한 허용·거부를 확인하는 테스트부터 제안한다. 화면 폭에 따라 달라지는 R05는 브라우저에서 검사한다. 코어에서는 기본 화면과 범용 확장 동작을 검증한다.

### R07. 코어 업데이트 시 사이트에서 확인할 항목을 남긴다

사이트는 코어의 템플릿 조각 이름, 모델 속성, HTML 구조에 의존한다. Java 컴파일만으로는 변경 영향을 모두 알 수 없다. [기존 문서 규칙](../DOCS_GUIDE.md)에 따라 코어 작업 기록에 사이트가 옮겨야 할 변경을 적고, 사이트 업데이트 시 해당 변경과 R06 결과를 대조하자. 우선 이 방식으로 충분한지 검토한다.

## 최종 결정 (2026-12-19)

메인테이너는 [Codex 권고안](https://github.com/2cpukr/javaboard/pull/130#issuecomment-7860072151)에 [Claude Code 최종 검토](https://github.com/2cpukr/javaboard/pull/130#issuecomment-7860085142)와 [모바일 메뉴 결정](https://github.com/2cpukr/javaboard/pull/130#issuecomment-7860093327)을 반영한 방식을 승인했다. 위 초안과 다른 부분은 이 결정을 따른다.

| 항목 | 결정과 근거 |
|---|---|
| R01 사이드바 | 채택. 사이트가 교체하는 파일 안에서는 같은 이름의 코어 조각을 재사용하기 어렵다. 코어 공통 부분은 `sidebar-parts.html`로 분리한다. 사이트는 배치와 `profile-name.html`만 교체해 프로필 HTML에 아이디를 넣지 않는다. |
| R02 배너 위치 | 기본 머리글이 지원하지 않는 위치를 관리자에게 안내한다. 등록 방식은 새 위치 수요가 생길 때 검토한다. |
| R03 출석 화면 | 처음엔 보류, 2026-12-19 채택. 카드 조각을 `fragments/attendance.html`로 옮겨, 사이트가 `attendance.html`을 덮어써 배치만 바꿔도 카드는 코어 것을 쓴다. |
| R04 레이아웃 | 채택. `site-columns`, `site-main-column`, `site-sidebar-column` ID를 제공해 사이트가 코어의 내부 태그 구조에 기대지 않게 한다. |
| R05 모바일 메뉴 | 채택. 처음부터 접어 화면 흔들림을 막는다. `lg:hidden` 버튼과 `site-ui/common.js`로 열고 닫으며 `aria-controls`와 `aria-expanded`를 적용한다. PC에서는 `lg:block`으로 항상 표시한다. 스크립트가 실행되지 않으면 모바일 메뉴는 열리지 않는다. |
| R06 결합 테스트 | 단계적으로 채택. 실제 DB 접근은 Hibernate 초기화 전에 차단한다. 기존 가짜 SNS 개발 서버에 영향을 줄 수 있는 테스트 기반 공용화는 미룬다. |
| R07 업데이트 | 채택. 지원하는 조각, ID, 모델 속성을 문서화하고 변경 영향을 작업 기록에 남긴다. 해시 검사는 업데이트 누락이 반복되면 재검토한다. |
| 바닥글과 사이트 관리자 | 중복된 링크 출력을 코어 `footer-links.html`에 모으고 사이트가 목록을 전달한다. 사용하지 않는 `settings.findAll()`과 의존성을 제거한다. |

로그인 아이디와 포인트 정책 링크 표시 설정, 레이아웃 CSS 변수 체계는 추가하지 않는다.

## 구현과 검증 계획

1. **A · 2cpu-custom** — H2 메모리 DB를 사용한다. 테스트 전용 `META-INF/spring.factories`에 `ApplicationContextInitializer`를 등록해 H2 외의 연결을 차단한다. 홈·로고·사이드바·바닥글·게시판·로그인 화면과 관리자 메뉴 등록·비로그인 접근 제한을 검사한다.
2. **B · javaboard** — 공통 조각, 메뉴, 레이아웃 ID, 배너 안내를 적용한다. A를 기존 사이트와 새 코어 조합으로 실행한다. DEVELOPMENT, COMMON_CODE, FEATURES, 관리자 매뉴얼과 README에 관련 변경을 반영한다. Tailwind 클래스를 바꾸면 CSS를 다시 빌드한다.
3. **C · 2cpu-custom** — 공통 조각과 ID를 적용하고 중복 및 미사용 조회를 제거한다. 기존 사이트는 사이드바를 덮어쓰므로 모바일 메뉴는 C부터 적용된다. B와 C를 이어서 병합하고 함께 배포한다.

양쪽 화면에서 390·1023·1024·1280px, 모바일에서 닫은 뒤 PC로 전환, 키보드 조작과 CSP 오류를 확인한다. 메뉴 미설정·출석 포함·출석 제외, 회원별 게시판 접근 권한, 사이트 사이드바 170px도 검증한다.

## 구현 결과 (2026-12-19)

| 단계 | PR | 내용 |
|---|---|---|
| A | [2cpu-custom #10](https://github.com/2cpukr/2cpu-custom/pull/10) 첫 커밋 | 합친 화면 테스트(H2), 테스트 classpath의 `ApplicationContextInitializer`로 실제 DB 차단 |
| B | [javaboard #138](https://github.com/2cpukr/javaboard/pull/138) | `sidebar-parts.html`·`profile-name.html`·`footer-links.html`, 레이아웃 id, 휴대폰 메뉴 버튼(`common.js`), 배너 위치 안내, DEVELOPMENT "4" 호환 약속 |
| C | [2cpu-custom #10](https://github.com/2cpukr/2cpu-custom/pull/10) 둘째 커밋 | 코어 부품·조각 사용, id로 170px, 로그인 상자는 CSS, 쓰지 않던 설정 조회 제거 |

A·C는 B에 기대므로 한 PR에 커밋을 나눠 담았고, B를 먼저 머지한 뒤 이어서 머지한다. R03은 처음엔 보류했다가 메인테이너 요청으로 뒤에 구현했다(출석 카드를 `fragments/attendance.html`로 분리, [작업 기록](../prompts/2026-12-19-attendance-card-fragments.txt)).

검증: A 테스트는 옛 코어와 새 코어 모두 통과(기존 사이트 호환). 코어 브라우저 테스트로 390px 접힘·열기·Enter로 닫기, 1023·1024·1280px 전환, 데스크톱 표시를 확인했다. 합친 jar를 PostgreSQL로 띄워 메뉴 비움·출석 링크 포함 조건에서 390·1023·1024·1280px, 휴대폰에서 닫고 넓히기, 사이드바 170px, 가로 스크롤·중복 id·CSP 오류 없음을 확인했다. 회원별 게시판 권한은 코어 `BoardArticleTest`와 2cpu `TwoCpuScreensWebTest`가 검사한다. 자세한 내용은 [작업 기록](../prompts/2026-12-19-core-site-parts.txt).

R06에서 미룬 테스트 기반 공용화는 2026-12-20에 했다: `WebIntegrationTest`·`TestDatabaseGuard`를 코어 `src/testFixtures`로 옮기고 2cpu-custom이 `testFixtures('com.javaboard:javaboard')`로 쓴다. 테스트 라이브러리는 `testFixturesCompileOnly`라 가짜 SNS 개발 서버(`bootRunFakeSns`)의 실행 classpath는 그대로이고, 가드 등록(`spring.factories`)은 각 저장소의 `src/test`에 남는다([작업 기록](../prompts/2026-12-20-shared-test-base.txt)).

**설계 검토 종료 · 구현 완료.**
