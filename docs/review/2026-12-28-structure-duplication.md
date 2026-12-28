# 코드 구조와 중복 재검토

**교차 검토 대기** · 2026-12-28 · [javaboard 0.6.55-beta](https://github.com/2cpukr/javaboard/commit/f8a5369513ab05bf70d5c99e8d26391d4f2c75a1) · [2cpu-custom #110](https://github.com/2cpukr/2cpu-custom/commit/ee8abcc72a58cdbb5d587cda315f3fd1a4d6791e)

우선 **공유 테스트 DB에 설정이 남는 R01**을 해결할 것을 제안한다. R02~R09는 유지보수 제안이다. 지금 목록이 잘못 나오거나 모음 자료가 유실된 사례는 확인하지 않았다. 이 문서의 R 번호는 [이전 구조 검토](2026-12-21-code-structure-maintainability.md)와 [성능 검토](2026-12-28-board-search-performance.md)의 번호와 별개다.

[모듈 경계 검토](2026-12-27-module-boundaries-tests.md) 이후 코어와 사이트의 Java 코드, 화면, 스크립트, 테스트를 대조했다. 최초 검토 시 코어 서비스 58개 영역의 서로 다른 import 관계 332개에서 순환을 찾지 못했다. 이 집계는 소스의 import 기준이며 실행 중 빈 의존성까지 판정하지 않는다. 코어와 사이트의 분리, 기존 앱 응답 형식, 테스트 상속 구조를 유지하고 아래 범위만 검토한다.

| 항목 | 우선순위 | 교차 검토할 결정 |
|---|---|---|
| R01 | 높음 | 포인트 설정이 남는 테스트부터 공통 복원 도구로 옮길까? |
| R02 | 높음 | 목록과 검색의 필터 중 무엇을 공유하고 어떤 조건을 따로 둘까? |
| R03 | 높음 | 개인·사이트 모음의 항목 추가와 삭제를 어디까지 공유할까? |
| R04 | 중간 | 게시판 생성과 수정에 공통인 일곱 설정값을 한 곳에서 적용할까? |
| R05 | 중간 | 게시판 조회 서비스에서 단건 조회와 잠금을 먼저 분리할까? |
| R06 | 중간 | 사이트 모음 관리자 목록 조회와 삭제 처리를 분리할까? |
| R07 | 중간 | 스킨의 선택 기능을 분리할 시점과 호환 범위는 어디까지일까? |
| R08 | 낮음 | 동영상 ID 규칙과 편집기 속성 검증을 어떻게 공유할까? |
| R09 | 낮음 | 화면과 테스트 준비 코드에서 다음 변경 때 함께 정리할 부분은 무엇일까? |

## R01. 테스트가 끝나도 포인트 설정이 남는다

[장터](../../src/test/java/com/javaboard/controller/market/MarketBoardTest.java#L54-L76)와 [Q&A](../../src/test/java/com/javaboard/controller/qna/QnaBoardTest.java#L136-L157)는 클래스가 끝나면 `point.enabled`를 무조건 끈다. [나눔](../../src/test/java/com/javaboard/controller/giveaway/GiveawayTest.java#L50-L60)은 준비하면서 켜고 이전 값으로 돌리지 않는다. [동시 수정](../../src/test/java/com/javaboard/controller/board/ConcurrentEditTest.java#L79-L94)에서도 종료 시 끄는 코드를 확인했다.

**재현 방법**은 한 JVM에서 JUnit Launcher로 아래 클래스를 표 순서대로 하나씩 실행하는 것이다. 매번 같은 Spring 컨텍스트와 H2 DB인지 확인하고 클래스 실행 직전과 종료 직후에 `site_settings`에서 `point.enabled` 한 값만 읽었다. Gradle의 테스트 선택 인자 순서만으로는 실행 순서를 보장할 수 없다.

| 실행 순서 | 클래스 | 시작 전 | 종료 후 | 통과 |
|---|---|---|---|---:|
| 1 | MarketBoardTest | 켜짐 | 꺼짐 | 4 |
| 2 | GiveawayTest | 꺼짐 | 켜짐 | 14 |
| 3 | QnaBoardTest | 켜짐 | 꺼짐 | 12 |
| 4 | PostCollectionTest | 꺼짐 | 꺼짐 | 8 |
| 5 | SiteCollectionTest | 꺼짐 | 꺼짐 | 5 |

43건이 모두 통과해도 다음 클래스가 받는 초기 상태가 달라졌다. 이 실험에서 테스트 실패는 발생하지 않았다. 운영 DB와 무관한 테스트 격리 문제다.

- **제안** — 네 클래스에서 설정 변경을 [WebIntegrationTest의 siteSettings()](../../src/testFixtures/java/com/javaboard/support/WebIntegrationTest.java#L96-L113)와 [TestSettings](../../src/testFixtures/java/com/javaboard/support/TestSettings.java#L37-L72)로 통일한다. 클래스 안에서 각 메서드가 요구하는 초기 상태는 유지하고, 클래스 종료 시에는 최초 값을 복원한다. 장터·Q&A의 잔액 설정과 조회도 공통 도우미 후보이다.
- **범위** — [기존 예외 목록](../../gradle/test-old-helpers.txt)의 설정 SQL 52개 파일은 전체 잔여량이다. 모두 복원에 실패한다는 뜻은 아니다. 해당 패턴이 사라진 파일만 목록에서 빼고 나머지는 기능별로 확인한다.
- **검증** — 처음에 켜진 경우와 꺼진 경우, 정순과 역순에서 각 클래스 실행 전후 값이 같은지 비교한다. [TestHelperUsageTest](../../src/test/java/com/javaboard/support/TestHelperUsageTest.java)도 통과해야 한다.

## R02. 게시판 목록과 검색이 같은 필터를 세 번 조립한다

[본인 글 목록](../../src/main/java/com/javaboard/service/board/ArticleQueryService.java#L117-L134), [일반 필터 목록](../../src/main/java/com/javaboard/service/board/BoardListPages.java#L60-L75), [검색 결과](../../src/main/java/com/javaboard/service/board/BoardSearchPages.java#L159-L179)에 카테고리·사진·상태 조건이 반복된다. [목록 분기](../../src/main/java/com/javaboard/service/board/ArticleQueryService.java#L284-L295)에서 처음 만든 조건은 본인 글 경로에서만 쓴다. 새 필터를 한 경로에 빠뜨리기 쉽다.

- **제안** — 세 조건만 `Article`과 `ArticleSummary` 양쪽에 적용할 수 있게 묶는다. 본인 글 범위, 비밀글 노출 규칙과 카테고리 전용 조회는 각 경로에 둔다.
- **추가 후보** — [게시판 검색](../../src/main/java/com/javaboard/service/board/BoardSearchPages.java#L122-L156)과 [통합검색](../../src/main/java/com/javaboard/service/search/SiteSearchMatches.java#L116-L153)은 이미 `SearchCountLimit`을 쓴다. 추가 집계 여부와 마지막 쪽 보정 계산만 더 묶을 가치가 있는지 검토한다. 게시판별 합산, 캐시 키와 무효화 방식은 다르다.
- **검증** — 같은 게시글로 카테고리·사진·상태를 조합해 회원·비회원·관리자별 기대 목록을 대조한다. 빈 결과와 마지막 쪽, 캐시 적중·미적중, 조회 SQL 수와 본문 열 제외도 확인한다.

## R03. 개인 모음과 사이트 모음의 항목 저장 절차가 겹친다

[CollectionItems](../../src/main/java/com/javaboard/service/collection/CollectionItems.java#L79-L124)와 [SiteCollectionPicks](../../src/main/java/com/javaboard/service/collection/site/SiteCollectionPicks.java#L87-L123)는 중복 확인, 개수 상한 확인, 첫 위치 계산, 저장, 삭제를 각각 구현한다. 허용 조건 `takes`와 순서 변경 `CollectionOrder`는 이미 공유한다.

- **제안** — 기존 잠금을 잡은 안쪽에서 공통 저장 처리를 호출하고 실제 추가 여부를 돌려받는다. 삭제도 같은 항목 찾기와 제거만 공유한다. 개인 모음의 작성자 확인과 `postAdded()`, 사이트 모음의 관리 권한·게시 중단 요청 재확인·작성자 알림은 각자 맡는다.
- **검증** — 중복 추가와 상한 직전의 동시 추가, 게시 중단과 추가가 겹친 경우, 첫 위치와 삭제 후 순서를 확인한다. 이미 담은 글에는 알림이 다시 가지 않아야 한다. 잠금 순서와 감사 기록의 트랜잭션도 유지한다.

## R04. 게시판 생성과 수정이 같은 일곱 설정값을 적용한다

[BoardAdminService의 생성과 수정](../../src/main/java/com/javaboard/service/board/BoardAdminService.java#L87-L125)은 전체 공지, 나눔, 글 아래 목록, 사진 필터, 댓글 사진·동영상, 모음 허용을 같은 여섯 호출로 두 번 적용한다. 현재 두 경로의 값은 일치한다.

- **제안** — 두 경로에서 공유하는 설정 적용만 서비스 내부 메서드로 묶는다. 정렬 순서, 저장, 카테고리 처리, 생성 이벤트와 복사 순서는 그대로 둔다. 스키마·화면·요청 형식 변경은 필요 없다.
- **검증** — 생성 후 일곱 값의 저장 결과를 읽고, 수정으로 각 값을 반전해 다시 읽는다. 복사 대상으로 정한 설정 묶음만 바뀌는지도 확인한다.

## R05. 게시판 조회 서비스가 단건 조회와 여러 화면 구성을 함께 맡는다

[ArticleQueryService](../../src/main/java/com/javaboard/service/board/ArticleQueryService.java#L46-L83)는 329줄, 생성자 의존성 9개다. [게시글 찾기·잠금·열람 확인](../../src/main/java/com/javaboard/service/board/ArticleQueryService.java#L164-L213)과 [게시판별 최신 글·전체 공지](../../src/main/java/com/javaboard/service/board/ArticleQueryService.java#L215-L258)가 목록·검색과 한 클래스에 있다.

- **제안** — 단건 조회와 잠금을 먼저 분리할 때 의존성이 실제로 줄어드는지 비교한다. 기존 호출부와 앱 응답을 유지하고, 최근 글 조회와 행 변환은 변경 이유가 분명할 때만 추가로 나눈다.
- **검증** — 다른 게시판 글의 404, 비밀글 열람, 잠금의 기존 트랜잭션 필수 조건과 동시 수정 결과, 홈과 앱의 응답 필드·정렬을 확인한다.

## R06. 사이트 모음 관리에서 목록 조회와 삭제를 따로 검토한다

[SiteCollectionAdmin](../../src/main/java/com/javaboard/service/collection/site/SiteCollectionAdmin.java#L35-L76)은 생성자 의존성이 12개다. 관리자 목록에서 닉네임은 한 번에 가져오지만 계정명과 글 수는 행마다 조회한다. [countIn](../../src/main/java/com/javaboard/repository/collection/PostCollectionItemRepository.java#L36-L40)은 여러 모음의 건수를 한 번에 반환하며 검토한 두 저장소의 Java 호출부에서 사용처를 찾지 못했다. 모음은 최대 30개라 긴급한 성능 문제로 보기는 어렵다.

- **제안** — 목록 조회를 먼저 분리하고 `countIn`을 쓸 때는 결과 행이 없는 모음도 0건으로 표시한다. [삭제 절차](../../src/main/java/com/javaboard/service/collection/site/SiteCollectionAdmin.java#L112-L129)는 담당자 해제, 첫 화면 초기화, 게시 중단 요청 유지, 항목·이미지 정리가 함께 필요하다. 분리 이득과 트랜잭션이 복잡해지는 비용을 비교한다.
- **검증** — 관리자 목록의 모음 수를 늘려 SQL 수를 비교한다. 삭제 도중 실패했을 때 설정과 감사 기록도 함께 되돌아가는지, 원 게시글과 글쓴이의 중단 요청이 유지되는지 확인한다.

## R07. 게시판 스킨의 선택 기능을 늘리는 방식

[BoardSkin](../../src/main/java/com/javaboard/service/board/skin/BoardSkin.java)은 최초 검토에서 362줄, 기본 구현 메서드 44개였다. [#800](https://github.com/2cpukr/javaboard/pull/800)에서 바로가기 아이콘 `shortcutIcon()`이 추가되어 현재 371줄, 45개다. [Q&A 답변 채택](../../src/main/java/com/javaboard/service/qna/QnaBoardSkin.java#L139-L174), [장터 재등록](../../src/main/java/com/javaboard/service/market/MarketBoardSkin.java#L142-L164) 등 특정 스킨의 기능도 기본 인터페이스에 있다.

- **제안** — 다음 특수 게시판을 설계할 때 기능별 인터페이스나 선택 객체로 묶는 방법과 기본 메서드 유지 비용을 비교한다. 당장 전체 스킨을 바꾸는 작업은 보류할 것을 권한다.
- **검증** — 기존 스킨이 변경 없이 동작하는지, [hasPostExtras](../../src/main/java/com/javaboard/service/board/skin/BoardSkin.java#L208-L223)의 재정의 감지와 비회원 캐시 동작, 웹·앱의 표시 결과를 확인한다.

## R08. 동영상 ID와 편집기 속성 검증이 반복된다

[YoutubeNode](../../src/main/java/com/javaboard/service/editor/parts/YoutubeNode.java#L25-L64)와 [TiktokNode](../../src/main/java/com/javaboard/service/editor/parts/TiktokNode.java#L25-L64)는 ID 추출·타입 확인·정규식 검사·JSON 재구성·텍스트 변환이 겹친다. 댓글 주소를 읽는 [VideoLink](../../src/main/java/com/javaboard/dto/board/VideoLink.java#L44-L61)도 제공사별 ID 형식을 정의한다.

- **제안** — 제공사별 ID 유효성 규칙을 한 곳에서 관리하고 편집기 두 노드의 속성 검증 절차를 공유한다. 주소 해석, 플레이어 주소, 화면 비율은 제공사별로 둔다.
- **검증** — 정상 ID, 길이 경계, 누락·숫자형 속성, 추가 속성을 비교한다. 저장하는 속성, 기존 글 재표시, 텍스트 변환 결과가 같아야 한다.

## R09. 화면과 테스트 준비 코드의 작은 중복

공통 동작을 변경할 때 아래 후보부터 검토한다. 각 화면의 권한·스타일·요청값과 개별 테스트의 검증문은 유지한다.

| 위치 | 공유 후보와 유지할 차이 |
|---|---|
| [관리자 등록](../../src/main/resources/static/admin/users-ui/users.js#L14-L35)과 [회원 등록](../../src/main/resources/static/admin/members-ui/members.js#L39-L62) | 생성 창 초기화와 공통 필드 읽기만 공유한다. OTP 예외와 회원 그룹 처리는 구분한다. |
| [앱 사용 통계](../../src/main/resources/templates/admin/app-use.html#L66-L77)와 [트래픽](../../src/main/resources/templates/admin/app-traffic.html#L35-L46) | 날짜와 플랫폼별 표 머리글을 조각으로 묶고 수치와 단위는 따로 둔다. |
| [관리자](../../src/main/resources/templates/admin/site-collection.html#L63-L72)와 [회원](../../src/main/resources/templates/my/site-collection.html#L88-L97)의 모음 검색 | 게시판·정렬·기간 선택을 공유하고 각 화면의 스타일을 유지한다. |
| [EditorBrowserTest](../../src/test/java/com/javaboard/browser/EditorBrowserTest.java#L110-L164) | 기기별 화면 준비, 로그인, 글쓰기 진입을 묶는다. |
| [SnailGameTest](../../src/test/java/com/javaboard/controller/minigame/SnailGameTest.java#L40-L55)와 [AppMiniGameTest](../../src/test/java/com/javaboard/controller/app/AppMiniGameTest.java#L32-L47) | 공통 설정 준비와 복원을 확인한다. 웹·앱별 검증은 각각 둔다. |

**검증** — 변경한 화면에서 실제 전송값과 선택 상태를 확인한다. 모바일·PC 브라우저 테스트와 게임 테스트를 단독·묶음으로 돌려 결과를 비교한다.

## 검토 때 확인한 범위

- [0.6.53-beta #799](https://github.com/2cpukr/javaboard/commit/6983b5167d2a81efe4aae7d8afd1f70d5c1c61c4)에서 빠른 검사 52건, 게시판·검색·모음·모듈 경계 10개 클래스 61건, R01 관찰용 순차 실행 43건이 각각 통과했다. 실행 간 겹치는 테스트가 있어 합산하지 않는다.
- #800·[#801](https://github.com/2cpukr/javaboard/pull/801)의 변경 내역을 대조했다. Q&A 테스트의 안내 문구 기대값은 바뀌었고 R01의 설정 변경·복원 코드는 그대로다. 0.6.55-beta에서 빠른 검사 52건을 다시 실행해 모두 통과했다.
- 전체 CI, 브라우저 실행과 사이트 결합 빌드는 이번 검토에 포함하지 않았다. 위 항목별 검증은 개선을 채택할 경우의 제안이다.

## 교차 검토와 결정

제안 순서는 R01 → R04·R08 → R03·R06 → R02·R05 → R09다. R07은 별도 설계 논의로 둔다. Claude Code는 두 저장소의 실제 호출부와 테스트를 확인해 항목별로 동의·부분 동의·반대, 근거와 반례, 변경 부작용, 지금 처리할 범위와 보류할 범위를 PR 댓글로 남긴다. 메인테이너 결정과 구현 결과는 아직 없다.
