# 코드 구조·중복·유지보수성 재검토 (설계 검토 08)

- 상태: 구현 완료([#362](https://github.com/2cpukr/javaboard/pull/362), 2cpu-custom [#52](https://github.com/2cpukr/2cpu-custom/pull/52))
- 기준 코드: javaboard [`44212c7a`](https://github.com/2cpukr/javaboard/tree/44212c7a) (0.2.26-beta), 2cpu-custom [`a278d2a0`](https://github.com/2cpukr/2cpu-custom/tree/a278d2a0)
- 목표: 기능을 계속 더해도 고칠 곳이 한 곳에 모이고, 한 기능을 바꿀 때 다른 기능을 건드리지 않게 한다. 한 번에 큰 리팩터링을 하지 않고 기능별 작은 PR로 나눈다.
- 앞선 검토: 2026-12-20~21 구조 리뷰(PR 317·322·323·336), 큰 클래스 리뷰(PR 324·325·327·328), 복잡성 리뷰(PR 318~321). 그때 고친 것과 하지 않기로 한 것은 아래에서 "결정됨"으로만 적고 다시 제안하지 않는다.
- 이 검토는 코드를 고치지 않았다. 수치는 기준 커밋에서 스크립트로 잰 값이다(측정 방법은 끝의 "측정 방법").

## 이미 결정된 것 (다시 제안하지 않음)

| 항목 | 결정 |
|---|---|
| 설정 읽기 반복 | `SettingCache`로 모음(PR 317), `new CachedSetting` 금지 검사(`ModuleBoundaryTest`) |
| 회원 계정 직접 읽기 | `MemberRecords`로 모음, `UserRepository`는 회원·인증·관리자 계정·포인트만(PR 317) |
| 관리자 화면 입력칸·저장 스크립트 반복 | `admin-input`·`admin-button` 등 부품 클래스, `adminApi.saveForm`, `adminDialogs.confirmDelete`(PR 322) |
| 서비스 패키지 서로 참조(두 모듈 사이) | 0쌍, `KNOWN_CYCLES` 없앰(PR 323·336) |
| 글 보기 조립 | `PostReader`·`PostPanels`(PR 328), 기간 입력 `InputPeriods`(PR 327), id별 개수 `IdCounts`(PR 325) |
| `ArticleQueryService` 홈용 분리, `SecurityConfig` 체인별 분리 | 하지 않음 |
| 의존성 9~10개 서비스, 배너·팝업 통계 조회, 404 예외 63곳, 구현이 하나뿐인 인터페이스 | 그대로 둠 |
| 관리자 "설정 추가", 안 쓰는 칸 | 삭제함(PR 318~321) |
| 옛 2cpu.co.kr 변환기가 코어 표에 SQL로 넣기 | 그대로(2cpu-custom AGENTS "1", `LegacyImportWebTest`가 칸 확인) |

## 수치 요약

| 항목 | javaboard | 2cpu-custom |
|---|---|---|
| main Java 파일 / 줄 | 1,578개 / 95,582줄(빈 줄 빼고 주석 14%) | 23개 / 1,354줄 |
| 파일 크기 분포 | 50줄 이하 868, 51~100 437, 101~150 169, 151~200 69, 201~250 26, 250 초과 9 | 최대 266줄(`ArticleImportStep`) |
| 생성자 의존성 | 스프링 빈 687개 중 8개 이하 678, 9~11개 9(최대 10: `MarketingAdminService`), 12개 이상 0 | 최대 8(`LegacyImporter`, 변환 단계 모음) |
| 컨트롤러 | 233개, 요청 매핑 최대 11개(`AppBoardController` 232줄) | 1개 |
| 7줄 이상 그대로 같은 Java(엔티티 게터·`@PrePersist` 꼴 제외) | 0곳 | 0곳 |
| 템플릿·JS 8줄 이상 같은 묶음 | 템플릿 3쌍, JS 5쌍(아래 R11) | 0 |
| 테스트 | 330개 파일 / 45,661줄 | 577줄 |
| 서비스 패키지 / 패키지 사이 의존 | 46개 / 228개 방향, 두 모듈 서로 참조 0, **세 모듈 이상 고리 2묶음(R01)** | — |
| 이벤트 | 이벤트 29종, 리스너 101개(`ArticleDeletingEvent` 16, `ArticleSavedEvent` 12, `ArticleCopiedEvent` 10) | 감사 작업 종류 1개 |

## 지금 잘 되어 있는 것

- **큰 클래스·많은 의존성(질문 3·4)**: 지난 리뷰 뒤 의존성 12개 이상인 클래스가 없다. 250줄 넘는 9개 중 `SecurityConfig`(505줄)는 결정됨, `PhotoMetadata`(375)·`AttachmentStore`(371)·`RichDocuments`(364)는 사진 형식·편집기 문서 형식을 다루는 한 가지 일이라 크다(나눌 이유 없음). `Board`(306)는 R02.
- **상속(질문 11)**: 추상 클래스 8개, 하위 클래스 최대 7개(`TextLengthLimit`), 상속 깊이 2. 지나친 상속 없음.
- **공통 모듈(질문 12)**: `service/common`은 9개 작은 도우미뿐. `service/system`은 다른 모듈 28곳이 쓰지만 44번이 `@JobLabel` 애너테이션이라 문제 아님. 집중은 `service/settings` 한 곳(R06).
- **컨트롤러가 저장소를 쓰지 않음**, 서비스가 컨트롤러를 쓰지 않음(`ModuleBoundaryTest`).
- **2cpu-custom(질문 0)**: 코어를 쓰는 import 11개가 모두 확장 지점(`AuditActionSource`, `SitePublicPages`, `MigratedPasswordEncoder`)이나 공개 값(`ReplyPath`, `MemberStatus` 등). 중복 0, 덮어쓴 코어 조각 4개는 각 20~30줄로 작다.
- **안 쓰는 코드(질문 10)**: 아래 "안 쓰는 코드로 잘못 보지 않은 것"을 빼면 실제로 안 쓰는 것은 없다(R14).

## 검토 항목

표기: **정리** = 기능 변경 없이 할 수 있음(화면·API·DB 그대로), **설계** = 설계·스키마·확장 지점 협의가 필요함. 우선순위는 앞으로 기능을 더할 때 드는 비용 기준.

### R01 세 모듈 이상 고리가 검사에 안 걸림 — 중간 (정리 + 설계)
- `ModuleBoundaryTest.servicePackagesDoNotImportEachOther`는 **두 모듈 사이**(A↔B)만 본다. 세 모듈 이상 고리(A→B→C→A)는 통과한다. 강하게 연결된 묶음을 찾으면 2개다.
  - 8개 모듈: `board`, `notification`, `point`, `attachment`, `editor`, `marketing`, `message`, `partition`. 예: board→notification(`BoardManagers`→`NotificationService`, `PostNotificationPosts`→`NotificationPosts`) → point(`NotificationEventListener`→`PointGrantedEvent`) → board(`BoardPointSettingsService`→`BoardAdminService`). 다른 길: board→notification→marketing→editor→board(`NotificationMarketingSender`→`MarketingDelivery`, `MarketingAdminService`→`RichDocuments`, `EditorContentService`→`ArticleSavedEvent`).
  - 3개 모듈: `common`→`system`(`DailyCounter`→`QueueActivity`) →`settings`(`DatabaseTimeoutSettings`→`CachedSetting`) →`common`(`SiteSettingLayoutService`→`GroupedLayoutOperations`).
- 원인 대부분은 **이벤트 클래스가 보내는 쪽 패키지에 있어서** 받는 쪽이 그 패키지를 import하는 것(예: `PointGrantedEvent`는 point, 받는 notification이 point를 봄), 그리고 board가 notification 서비스를 직접 부르는 것.
- **정리(먼저)**: 검사를 "고리 길이와 상관없이"로 바꾸고 지금 묶음 2개를 알려진 목록으로 적어 둔다. 새 고리가 생기면 실패한다(동작 변경 없음, 테스트 하나).
- **설계(나중)**: common↔settings↔system은 `GroupedLayoutOperations`·`QueueActivity` 위치만 옮기면 풀린다. 8개 묶음은 board→notification 호출을 이벤트로 바꾸거나 알림용 인터페이스를 board 쪽에 두는 방식 협의가 필요하다. 한 번에 풀지 말고 간선 하나씩.
- 이벤트 순서 의존도 숨은 결합이다: `ArticleSavedEvent` 리스너 12개 중 4개가 `@Order(EditorContentService.ORDER)`, `SkinFields.ORDER + 1`, `ArticleSavedEvent.TEXT_ORDER + 1`처럼 다른 클래스의 순서 상수에 기댄다. 순서 상수를 `ArticleSavedEvent` 한 곳에 모으면(정리) 읽기 쉬워진다.

### R02 게시판 설정 칸이 기능마다 늘어남 — 중간 (설계)
- `boards` 표와 `Board` 엔티티가 칸 44개(설정 40개)다. 투표·나눔·MCP·인기글·첨부·편집기·글 아래 목록 등 기능마다 `use_*` 칸을 하나씩 더했다.
- 게시판 켜고 끄기 하나를 더할 때 고치는 곳이 7곳이다: 마이그레이션, `Board`, `BoardRequest`(181줄), `BoardAdminView`, `BoardAdminService`, `admin/boards.html`(485줄, 템플릿 중 가장 큼), `boards-ui/boards.js`(필드 이름·라벨 목록). 예: `useGiveaway` 6개 파일, `usePoll` 10개 파일. AGENTS "3-2 확장은 추가로"(중앙 목록에 덧붙이지 않음)와 어긋난다.
- **설계 제안**: 스킨의 `SkinOption`(boards.skin_options)처럼 **모듈이 게시판 설정을 선언하는 확장 지점**(예: `BoardFeatureOption` 빈: 키·이름·기본값·종류)을 두고, 관리자 게시판 창이 그 목록을 그린다. 새 기능만 이 방식으로 붙이고 기존 칸은 그대로 둔다(스키마·화면 변경이라 협의 필요, 기존 칸 옮기기는 하지 않는 것을 권함).

### R03 설정 캐시 시간 `@Value`가 72번 반복 — 낮음 (정리)
- 설정을 읽는 생성자 72곳이 `@Value("${javaboard.<모듈>.settings-cache-ttl:60s}") Duration`을 따로 받는다. 속성 이름은 20가지(모듈마다 다름)지만 뜻은 같고, 값은 60초 67번·30초 28번(`cache-ttl` 포함)이다. 설정 저장 때는 `SettingCache.onSaved`가 바로 비우므로 이 시간은 서버가 여러 대일 때만 의미가 있다.
- **정리**: `SettingCache`가 기본 시간을 한 번 갖고 `number(설정)`·`flag(선언)`처럼 시간 없이 부르게 한다. 생성자 인자 72개가 줄고 새 설정 클래스가 짧아진다. 테스트의 `settings-cache-ttl=0s`는 한 속성으로 유지. 문서(FEATURES 3곳)에 적힌 `javaboard.board.settings-cache-ttl`은 남기거나 함께 고친다.

### R04 `SiteSettingRepository`를 직접 읽는 곳 10개 — 낮음 (정리)
- `SettingCache`를 거치지 않고 저장소를 직접 읽는 기능 클래스: `MarketingChannelSettings`, `PolicyDocumentService`, `EmergencyAlertAdminService`, `SearchStatsRetention`, `LogRetention`, `MessageRetention`, `MarketingConsentNotice`, `MarketingFooter`, `MiniGameAdminService`, `OtpEnrollment`. 대부분 예약 작업·관리자 화면이라 부하는 작지만, `MarketingChannelSettings.inUse`(마이페이지)와 `PolicyDocumentService`(약관 화면)는 요청마다 읽고, 기본값을 선언 말고 읽는 쪽에도 다시 적는다(`.orElse(DEFAULT)`).
- **정리**: 한 값은 `SettingCache.text/flag/number`, 여러 키 한 번에는 `SiteSettingService`의 공개 읽기 메서드 하나로. `ModuleBoundaryTest`에 "설정 저장소는 settings 패키지와 시드만" 규칙을 더한다.

### R05 관리자 계정 저장소를 16개 클래스가 직접 씀 — 낮음~중간 (정리)
- 지난 리뷰에서 `UserRepository`는 정리했지만 `AdminUserRepository`(관리자 계정, `repository/security`)는 그대로 16곳이다: 회원 모듈 4(`MemberLookup`, `MemberDisplayNames`, `SocialLinkConfirmService`, `AccountRecoveryService`), 게시판 1(`ManagedBoards`), 글쓰기 제한 1(`PostingLimits`), 포인트 1(`PointAdminService`), 관리자 4, 인증 5. 대부분 "이 회원이 관리자인가", "관리자 이름" 같은 같은 질문이다.
- **정리**: 관리자 계정 조회 공개 서비스 하나(예: `service/admin/AdminAccounts`)로 모으고, 인증(`security`)과 관리자 모듈만 저장소를 쓰게 `ModuleBoundaryTest`에 규칙을 더한다. 다른 저장소 직접 사용(`ArticleRepository` 5곳, `UserProfileRepository` 4곳 등)은 같은 게시판 가족(qna·market 스킨)이거나 대시보드 집계라 그대로 둬도 된다.

### R06 패키지와 실제 기능이 어긋나는 곳 — 낮음 (정리, 이동은 협의)
- `service/board`에 파일 79개가 한 층에 있다: 홈(`HomeLayout`, `HomeCache`, `BoardHomeService`, `HomePopularPosts`, `AppHomeLayout`, `SiteMenu`), 공지(`GlobalNotices`, `GlobalNoticeService`, `WideNotice`, `ArticleNoticeAdminService`), 댓글(10여 개), 게시판 관리(`BoardAdminService`, `BoardGroupAdminService`), 스크랩·추천이 섞여 있다. 하위 패키지는 5개뿐.
- `service/member`(55개)에 마케팅 수신 방법 3개(`MarketingChannelAdmin`, `MarketingChannelSettings`, `MarketingChannels`)가 있다(`MarketingRecipients`는 결정됨).
- `service/settings`(29개, 다른 모듈 36곳이 씀)에 설정 기반과 상관없는 시간·글자 도우미가 함께 있다: `DisplayTime`(56곳 import), `ServiceTimeZone`, `InputPeriods`, `DurationText`, `HostList`.
- `dto/common`(26개)에 DTO가 아닌 글자 규칙(`NicknameLook`, `HiddenCharacters`, `SearchWords`, `LinkedText`)과 검증기가 있고, 저장소 7개가 dto를 import한다.
- 관리자 계정이 `domain/security`·`repository/security`에, `security` 패키지(108개)에 인증과 상관없는 요청 필터(요청 한도, IP·User-Agent 차단, Turnstile)가 함께 있다.
- **정리**: 이동만이라 동작은 같지만 AGENTS "1"(패키지 이동은 협의)이라 결정이 필요하다. 권하는 것은 `service/board`의 하위 패키지 셋(`home`, `notice`, `comment`)만, 한 PR에 하나씩. 나머지는 새 파일부터 맞는 곳에 두고 기존 파일은 그대로.

### R07 웹·앱 게시판 목록 조립이 두 벌, 스킨 값이 문자열 키 — 낮음 (정리 + 작은 설계)
- 글 보기는 `PostReader`로 합쳤지만 **목록**은 `BoardReadController.list`와 `AppBoardController.list`가 각자 "게시판 열기 → 권한 → 1:1 문의 범위 → 검색어 검사 → 목록 → 검색 기록"을 조립한다. 1:1 문의 비로그인 처리(`ListScope.OWN && principal == null`)도 두 곳에 있다.
- 스킨의 `listExtras`가 `Map<String, Object>`를 돌려주고, 앱은 `get("rowBadges")`를 `instanceof`로 꺼낸다(스킨 3개가 같은 키를 문자열로 씀). 키 이름이 바뀌면 컴파일이 못 잡는다.
- **정리**: 목록 조립 클래스 하나(`PostReader` 옆, 예: `PostLister`)를 웹·앱이 함께 쓴다. **작은 설계**: `rowBadges`는 `BoardSkin`의 형식 있는 메서드(`rowBadges(...)`)로.

### R08 같은 업무 규칙이 여러 곳에 — 낮음~중간 (정리)
- **비밀글 보기 규칙**이 세 벌: `SecretAccess.sees`(Java), `ArticleTextMatch.visibleTo`(쿼리), `SiteSearchService.stillShown`(캐시한 검색 결과를 다시 거르는 Java 사본). 규칙이 바뀌면 세 곳을 함께 고쳐야 한다. `stillShown`은 `SecretAccess`를 부르게 바꿀 수 있다.
- **비밀글 저장 값 정하기**가 `ArticleService.write`(공지는 예외)·`reply`·`edit`(작성자가 고르는 게시판만)·`CommentService`(목록 범위 ALL만)에 따로 있다. 의도는 맞지만 규칙이 흩어져 있다 → `SecretMode`에 "글 종류별 저장 값" 메서드 하나.
- **쪽 번호 정리** `Math.max(page, 1) - 1`이 19개 파일 22곳, 한 쪽 글 수 상수 `PAGE_SIZE = 20`이 7곳. 관리자 마케팅 목록(`MarketingQueryService`)은 다른 관리자 목록과 달리 관리자 설정 `admin.page_size`를 쓰지 않는다(그것만 20개 고정, 기능 차이).
- **정리**: `PageNavigation`이나 작은 도우미에 쪽 번호→`PageRequest`를 두고, 마케팅 목록은 `AdminListPage`로(목록 수가 설정을 따르게 되므로 이것만 작은 동작 변경).

### R09 트랜잭션 템플릿을 클래스마다 만듦 — 낮음 (정리)
- COMMON_CODE는 별도 커밋에 `NewTransaction`을 쓰라고 하지만 `OutboxQueue.separate`와 `CommentBot`이 `REQUIRES_NEW` 템플릿을 직접 만든다. 일반 트랜잭션 템플릿도 6개 클래스가 `new TransactionTemplate(...)`(`PointRetention`, `PointExpiry`, `ThumbnailQueue`, `MarketingRecaller`, `MarketingWorker`, `OutboxQueue`).
- **정리**: 앞의 둘은 `NewTransaction`으로, 나머지는 스프링이 만들어 주는 `TransactionTemplate` 빈을 주입. 규칙 검사 한 줄 추가.

### R10 테스트 준비 코드 중복 — 중간 (정리)
- 회원 만들기: `new User(` 161번(102개 파일), `passwordEncoder.encode` 138번. 파일마다 `member(...)`·`create(...)` 같은 개인 도우미를 둔다.
- 설정 바꾸기: `UPDATE site_settings` 날 SQL 125번(63개 파일), 같은 꼴의 `private void set(String key, String value)` 30개. AGENTS "5 테스트 작성"(raw SQL 대신 엔티티·리포지토리, 바꾼 설정은 되돌림)과 어긋나고, 되돌리기를 빠뜨리면 같은 컨텍스트의 다른 테스트가 흔들린다.
- 브라우저 테스트 셋(`BoardScreens`·`Editor`·`Gallery`)이 같은 `@Autowired` 묶음과 씨앗 데이터 코드 17~22줄을 반복한다. 가장 큰 테스트는 `AdminScreensBrowserTest` 1,582줄.
- **정리**: testFixtures에 `TestMembers`(회원·프로필·그룹 한 줄)와 `TestSettings`(바꾸고 테스트 끝에 되돌림)를 두고, `TestHelperUsageTest`에 "새 테스트는 날 SQL로 설정 바꾸지 않음" 규칙을 더한다. 기존 테스트는 모듈별로 천천히 옮긴다(2cpu-custom도 같은 도우미를 씀).

### R11 화면 코드 반복 — 낮음 (정리, 화면 같음)
- 관리자 템플릿의 같은 Tailwind 묶음(지난 PR 322에서 입력칸·버튼만 부품으로 바꿈): 카드 `rounded-xl border border-slate-200 bg-white shadow-sm` 71번(45개 파일), 표 `min-w-full divide-y …` 57번, 화면 제목 `text-2xl font-bold tracking-tight text-slate-900` 50번, 대화상자 `w-full max-w-sm|md rounded-xl p-0 shadow-xl …` 44번. 관리자 화면 모양을 한 번에 바꾸기 어렵다.
- `admin/members.html`·`admin/users.html` 52줄, `members.js`·`users.js` 32줄이 같다(계정 만들기 창·오류 표시). 게시판·배너·회원 그룹 화면 셋이 작은 조각(4~8줄)을 반복.
- 사이트 JS `byteSize`(파일 크기 글자)가 `attachments.js`와 `upload-progress.js`에 10줄씩 두 벌이다(Java는 `ByteSizes` 하나).
- **정리**: `admin-card`·`admin-table`·`admin-title`·`admin-dialog` 부품 클래스(모양 그대로, PR 322처럼 화면 사진 픽셀 비교로 같음을 확인), 계정 입력칸 조각 하나, `byteSize`는 `upload-progress.js`의 것을 내보내 함께 씀. 모양이 바뀌지 않으므로 시안 대신 전후 픽셀 비교를 보인다.

### R12 AI 작업이 쌓은 문서 부피 — 낮음 (정리, 문서만)
- `docs/FEATURES.md` 391KB·943줄(한 줄 평균 415자, "사용자 결정" 92번), `docs/COMMON_CODE.md` 62KB(한 줄 최대 2,838자). 매 작업에 AI가 찾아 읽는 문서인데, 한 줄에 규칙 여러 개가 이어져 찾기 어렵고 고칠 때 서로 어긋나기 쉽다. 결정 이력(날짜·"사용자 결정")이 기능 설명에 섞여 있다.
- **정리**: COMMON_CODE를 영역별 짧은 줄(한 줄에 공통 코드 하나)로 나누고, FEATURES의 결정 이력은 `docs/review/` 문서로 옮겨 링크만 남긴다. 테스트 불필요. 영역별로 나눠 여러 번.

### R13 2cpu-custom이 코어 내부 형식을 다시 구현 — 낮음 (설계, 코어 확장 지점)
- `LegacyReplyPath`가 코어 `ReplyPath`의 단계 형식(36진수 두 글자)을 직접 만든다(`Integer.toString(index, 36)`과 0 채우기). 코어가 형식을 바꾸면 옮긴 글 답글 순서가 조용히 틀어진다.
- **설계**: 코어 `ReplyPath`에 공개 메서드(예: `segment(index)` 또는 `of(int... indexes)`)를 더하고 2cpu-custom은 그것만 쓴다(모든 사이트 변환기에 쓸모 있음).
- 덮어쓴 코어 조각 4개(`header`·`sidebar`·`footer`·`profile-name`)는 작고 `TwoCpuScreensWebTest`가 지키므로 그대로.

### R14 실제로 안 쓰는 코드 — 낮음 (정리)
- `MigratedPasswordEncoder.withStrength`: main 코드에서는 부르지 않지만 testFixtures의 `CheapPasswordHashing`이 모든 테스트의 비밀번호 해시를 싸게 만들 때 쓴다(다른 소스 묶음이라 처음 검색에서 빠졌음). 테스트 전용이라고 주석에 적혀 있으므로 그대로 둔다.
- 그 밖에 안 쓰는 클래스·공개 메서드·템플릿·정적 파일·`application.yml`의 `javaboard.*` 설정(32개 모두 읽힘)은 없다.

## 안 쓰는 코드로 잘못 보지 않은 것

이름이 코드에서 한 번만 나와도 다음은 사용 중으로 봤다.
- 스프링이 부르는 것: `@GetMapping` 등 요청 매핑(앱 `writeWithFiles`, MCP `authorizationServer` 등), `@EventListener`·`@TransactionalEventListener`(101개), `@Scheduled`, `@Bean`, `@ExceptionHandler`, `@ModelAttribute`, `ApplicationReadyEvent` 리스너 8개.
- 빈 목록으로 모으는 확장 구현: `BoardSkin`, `LatestSkin`, `McpTool`, `MiniGame`, `SiteSettingDefinitions`(87개), `MemberDataCleaner`, `RetainedLogs`, `WordScanSource`, `AclResourceType` 등 — 직접 부르는 곳이 없어도 `List<인터페이스>` 주입으로 쓰인다.
- 템플릿: 스킨 템플릿 7개(`board/skins/*`, `board/latest/*`)는 `"board/skins/" + id`처럼 문자열을 이어 부르므로 이름 검색에 안 걸려도 쓰인다. 템플릿의 `${@bean.method()}` 호출과 게터(`get*`/`is*`)는 템플릿에서 프로퍼티로 읽힌다.
- 저장소: 스프링 데이터 메서드 이름 쿼리와 `default` 메서드 안에서 부르는 상속 메서드(`AclPolicyRepository.deleteAllByIdInBatch`).
- 2cpu-custom이 쓰는 코어 공개 API(위 11개 import)와 `custom/` 템플릿이 부르는 코어 조각.
- testFixtures(`src/testFixtures`)가 부르는 main 메서드(`MigratedPasswordEncoder.withStrength`).

## 15개 질문별 답

| 질문 | 결과 |
|---|---|
| 1 같은 동작 반복 | Java 그대로 복사는 없음. 반복 흐름: 목록 조립(R07), 쪽 번호·목록 수(R08), 트랜잭션 템플릿(R09), 설정 캐시 시간(R03) |
| 2 공통으로 뺄 수 있는 것 | R03·R05·R07·R08·R09·R10·R11 |
| 3 큰 서비스·컨트롤러 | 250줄 넘는 파일 9개, 나눌 것 없음(위 "잘 되어 있는 것"), `admin/boards.html` 485줄은 R02 |
| 4 의존성 많은 클래스 | 12개 이상 0, 9~10개 9개(결정됨: 그대로) |
| 5 여러 책임 | `Board` 엔티티(R02), `service/board` 한 층(R06), `security` 패키지(R06) |
| 6 결합·순환 | 두 모듈 서로 참조 0, 세 모듈 이상 고리 2묶음(R01), 이벤트 순서 상수(R01) |
| 7 패키지 불일치 | R06 |
| 8 다른 기능 저장소 직접 사용 | `AdminUserRepository` 16곳(R05), `SiteSettingRepository` 10곳(R04) |
| 9 흩어진 업무 규칙 | 비밀글 보기 3벌·저장 4곳, 쪽 번호 22곳(R08), 게시판 설정 7곳(R02) |
| 10 안 쓰는 코드 | 없음(R14, testFixtures가 쓰는 메서드 1개) |
| 11 상속·추상화 | 문제 없음 |
| 12 공통 모듈 집중 | `service/settings`에 시간·글자 도우미(R06) |
| 13 Java·JS·템플릿·CSS·테스트 중복 | 테스트 준비(R10)가 가장 큼, 화면(R11), CSS는 생성 파일(`daisyui-themes.css`) 말고 없음 |
| 14 COMMON_CODE 공통 코드 안 씀 | `NewTransaction`(R09), `AdminListPage`·`admin.page_size`(R08), `ByteSizes`와 같은 JS 사본(R11), `SettingCache`(R04) |
| 15 AI가 쌓은 부채 | 기능마다 게시판 칸 하나(R02), 생성자마다 캐시 시간 인자(R03), 테스트마다 개인 도우미(R10), 큰 규칙 문서(R12) |

## 개선 순서 제안

항목마다 PR 하나, 한 단계가 머지된 뒤 다음 단계. 정리 항목은 바뀐 곳 테스트만 돌리고 전체는 PR CI에 맡긴다.

1. **검사 먼저(동작 변경 없음)**: R01 고리 검사 강화(알려진 묶음 2개 기록) → 이후 PR이 고리를 늘리지 않음을 보장. R14 한 줄.
2. **설정 읽기 정리**: R03(캐시 시간) → R04(직접 읽기 10곳). 두 PR, 같은 `SettingCache` 주변.
3. **테스트 기반**: R10 `TestMembers`·`TestSettings`와 규칙(새 테스트부터), 그 뒤 모듈별로 옮김. 이후 정리 PR들의 테스트가 짧아진다.
4. **모듈 경계**: R05(관리자 계정 조회) → R09(트랜잭션) → R08(비밀글 규칙·쪽 번호; 마케팅 목록 수만 동작 변경).
5. **게시판 목록**: R07(목록 조립, `rowBadges` 형식).
6. **화면 부품**: R11(관리자 부품 클래스, 픽셀 비교) — 화면 사진으로 같음을 보인 뒤.
7. **설계 협의가 필요한 것(각각 따로 결정)**: R02 게시판 설정 확장 지점(새 기능부터), R01 8개 묶음 간선 하나씩 풀기, R06 `service/board` 하위 패키지, R13 코어 `ReplyPath` 공개 메서드 + 2cpu-custom.
8. **문서**: R12는 언제든(테스트 없음), 다른 PR과 겹치지 않게 따로.

## 측정 방법

- 줄 수: `wc -l`(주석 포함). 의존성: 생성자 인자 수(롬복 없음, 필드·세터 주입 `@Autowired` 15곳은 세지 않음).
- 중복: 공백을 정리하고 import·괄호·주석 줄을 뺀 뒤 연속 N줄(Java 7, 템플릿 8, JS 6) 해시가 둘 이상 파일에 나오는지. 엔티티의 게터와 `@PrePersist`/`@PreUpdate` 꼴(AGENTS "2-4" 규칙상 필요)은 중복으로 세지 않음. 가장 비슷한 엔티티는 `CommentImage`·`EditorImage`(저장 파일 칸이 같음)지만 표가 달라 그대로 둠.
- 모듈 의존: `service/<모듈>` 사이 import 그래프, 강하게 연결된 묶음(Tarjan).
- 안 쓰는 코드: main·템플릿·yml·JS·2cpu-custom 전체에서 이름이 한 번만 나오는 공개 메서드를 찾은 뒤 위 "잘못 보지 않은 것" 목록으로 걸러 하나씩 확인.

## 최종 결정

메인테이너 결정(2026-12-21): **R01~R14 모두 고친다**("다 고쳐줘. 낮음 11개까지"). R02는 "게시판 설정 칸은 그룹화": 코드에서 설정 칸을 기능별 묶음으로 나누고(DB 칸은 그대로), 관리자 게시판 설정 창은 관리자 환경설정처럼 위에 묶음 이름을 태그로 늘어놓아 스크롤하지 않게 한다(화면이 바뀌므로 시안 승인 뒤).

| 항목 | 결정 | 구현 |
|---|---|---|
| R01 | 고리를 기록만 하지 않고 푼다 | 게시판이 알림을 부르지 않음(알림 모듈이 `CommentWrittenEvent`·`ArticleRepliedEvent`·새 `BoardManagersToldEvent`를 받음, `PostNotifications` 등 4개를 `service/notification`으로), `DailyCounter`를 `service/system`으로. `ModuleBoundaryTest`가 길이와 상관없는 고리를 찾음(지금 0). 글 저장 순서 상수는 `ArticleSavedEvent`(`TEXT_ORDER`·`AFTER_TEXT`·`FIELDS_ORDER`·`AFTER_FIELDS`) 한 곳 |
| R03 | 채택 | `SettingCache`가 `javaboard.settings.cache-ttl`(기본 60초) 하나를 가짐, 기능 클래스의 `@Value` 캐시 시간 인자 72곳 없앰. 30초였던 설정(메일·출석·앱·MCP 등)도 60초(저장한 서버는 바로, 다른 서버만 최대 60초) |
| R04 | 채택 | `service/settings/StoredSettings`(캐시 없이 지금 값), 10곳 교체, 설정 저장소는 settings 모듈만(검사) |
| R05 | 채택 | `security/AdminAccounts`, 7곳 교체, 인증·`service/admin`만 저장소(검사) |
| R08 | 채택 | `SecretMode.newPost`·`edited`·`newComment`, 검색 캐시는 `SecretAccess`, `PageNavigation.index` 22곳, 마케팅 관리자 목록이 `admin.page_size`를 따름 |
| R09 | 채택 | `NewTransaction` 2곳, `TransactionTemplate` 빈 주입 5곳, `new TransactionTemplate` 금지(검사) |
| R14 | 정정 | `withStrength`는 testFixtures가 써서 그대로 |
| R06 | 채택(셋만) | `service/board`의 하위 패키지 `home`(홈·메뉴 6개)·`notice`(공지 4개)·`comment`(댓글 10개). 나머지(member의 마케팅 수신 방법, settings의 시간 도우미, dto/common, security 필터)는 옮기지 않고 새 파일부터 맞는 곳에 |
| R07 | 채택 | `service/post/PostLister`(검사한 검색어로 목록·제목 뒤 표시·검색 통계, 1:1 문의 비로그인 확인)를 웹 `BoardListModel`과 앱이 함께 씀. 스킨의 제목 뒤 표시는 형식 있는 `BoardSkin.rowBadges`(문자열 키 없앰), `ArticleListView.ids()` |
| R10 | 채택 | testFixtures `TestMembers`(`members()`)·`TestSettings`(`siteSettings()`, 저장소로 바꾸고 테스트 클래스가 끝나면 되돌림). 설정을 SQL로 바꾸던 테스트 15개 옮김, 남은 52개 파일은 모듈별로 천천히(`TestHelperUsageTest`가 늘지 않게 막음) |
| R11 | 채택 | 관리자 부품 클래스 `admin-card`(82곳)·`admin-title`(55)·`admin-table`(57)·`admin-dialog`(52), 계정 입력칸 조각 `admin/account-fields`, 회원·관리자 만들기는 `adminApi.saveForm`, 파일 크기 글자 `site-ui/byte-size.js`. 관리자 화면 53장 전후 사진이 시각·무작위 값 말고 같음 |
| R12 | 일부 | `COMMON_CODE.md`·`FEATURES.md`의 긴 줄을 문장·항목마다 하위 줄로 나눔(내용 그대로, COMMON_CODE 한 줄 최대 1,925자 → 661자). FEATURES의 결정 이력은 그 기능의 이유라 그 자리에 둠 |
| R13 | 채택 | 코어 `ReplyPath.segment(번호)` 공개, 2cpu-custom `LegacyReplyPath`가 씀(2cpu-custom PR 52) |
| R02 | 채택(시안 승인) | 게시판 설정 창 위 묶음 태그 5개(기본·목록·글쓰기·첨부 파일·댓글·반응, 한 묶음만 보임), "다른 게시판 설정 복사"는 버튼 하나(누르면 창에서 게시판과 같은 이름의 묶음을 체크로 고르고 적용하면 아래 칸이 바뀜, 저장은 따로), 태그 옆에 권한·포인트·양식·스킨 설정 창을 여는 버튼. DB 칸·API는 그대로(설정 값은 이미 `BoardVoting`·`BoardAttachments`·`BoardEditor`·`BoardPopular` 같은 묶음 값) |
