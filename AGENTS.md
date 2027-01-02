# AGENTS.md — javaboard 작업 규칙

사람과 AI 코딩 도구(Claude Code, Codex 등)가 늘 지킬 원칙과 검사만 둡니다. 매 작업에 읽히므로 짧게 두고, 자세한 것은 필요할 때 그 부분만 읽습니다:
- 기능별 규칙(클래스·주소·테이블): `docs/FEATURES.md` 목차에서 그 기능 파일(`docs/features/`) 하나만.
- 공통 코드: `docs/COMMON_CODE.md` 표에서 작업 영역 파일(`docs/common-code/`) 하나만.
- 테스트 명령·CI: `docs/TEST_SCENARIOS.md` "변경 범위별 명령". 문서·작업 기록: `docs/DOCS_GUIDE.md`.

## 0. 코어와 사이트 저장소
- 이 저장소는 모든 사이트가 함께 쓰는 **코어**입니다. 사이트 운영자는 코어를 그대로 두고 업데이트(보안 패치 등)만 받습니다. 코어를 고친 사이트는 javaboard와 결별(fork)하게 됩니다.
- 한 사이트만을 위한 화면·설정·기능(쇼핑몰, 사이트 전용 관리자 메뉴 등)은 그 사이트 저장소(`custom/`, `src/main/java/com/javaboard/sites/<사이트>`, 예: 2cpukr/2cpu-custom)에 만듭니다(`DEVELOPMENT.md` "4"·"7"). 사이트 저장소 작업 요청이면 이 저장소를 고치지 않습니다.
- 코어에는 모든 사이트에 쓸모 있는 기능·수정과 확장 지점(인터페이스 빈, 이벤트, `@AdminMenu` 등)만 더합니다. 사이트에 필요한 확장 지점이 없으면 코어에 확장 지점을 먼저 더합니다.

## 1. 역할과 협의
- 운영에 필요한 최소한의 정보만 수집하고 개인정보·사생활을 존중합니다. 새 칸·기록·로그·통계는 꼭 필요한지, 얼마나 보관하는지, 누가 보는지 먼저 따집니다.
- 화면 모양(UX: 색, 크기, 배치, 부품 모양)을 바꾸면 반영 전에 시안(바뀐 화면 사진, 가능하면 전후 비교)을 보여 주고 승인을 받습니다. 여러 테마·화면에 걸치면 대표 화면을 테마별로.
- 설계·스키마·도메인 정책·작업 범위는 협의한 뒤 반영합니다. 특히 엔티티·패키지 이동, 스키마 변경, 공개 API(URL·JSON) 변경, 서버 IPv4 전용 해제.
- 한 번에 넓게 바꾸지 않고 요청한 단위(Repository, 서비스, 화면 하나 등)에 집중합니다.

## 2. 핵심 제약
1. 패키지: 루트 `com.javaboard`, 엔티티 `com.javaboard.domain.*`(기준은 `docs/ARCHITECTURE.md` "패키지 기준").
2. 스키마: 유일한 기준은 Flyway 마이그레이션(`src/main/resources/db/migration`). 컬럼명·제약조건·타입은 협의 후 **새 버전의 마이그레이션**으로만 바꾸고, 적용된 마이그레이션은 고치지 않습니다. 스킨이 쓰는 값은 칸을 더하기 전에 글마다 `SkinField`(`articles.extra_*`), 게시판마다 `SkinOption`(`boards.skin_options`)을 씁니다.
3. DB 이관: MariaDB/MySQL로 옮길 수 있게 `@GeneratedValue(strategy = GenerationType.IDENTITY)`를 유지하고 방언 종속 문법·트리거 의존 로직을 넣지 않습니다. PostgreSQL 전용은 `db/vendor/postgresql`에.
4. `created_at`·`updated_at`은 엔티티 `@PrePersist`/`@PreUpdate`로 관리합니다.
5. 시각은 서버 시간대와 무관하게: 저장은 저장 시간대(`config/StorageTimeZone`), 표시는 서비스 시간대(`DisplayTime`, `site.time_zone`). `Instant.now()`, `LocalDate.now(storageTimeZone.zone())`처럼 시간대를 명시하고 인자 없는 `LocalDate.now()`·`LocalDateTime.now()`, `ZoneId.systemDefault()`, `new Date()`, `Calendar.getInstance()`, SQL `CURRENT_TIMESTAMP`·`CURRENT_DATE`는 쓰지 않습니다(`ServerTimeZoneUsageTest`).
6. 비밀값(비밀번호·키·토큰·해시)의 실제 값은 문서·작업 기록·로그·코드·커밋·`.env.bak`·테스트 어디에도 쓰지 않고 `.env`(git 제외)나 서버 환경변수에만 둡니다. `.env`의 값은 읽거나 출력하지 않습니다(이름만 확인).

## 3. 코드 구조와 재사용
새 코드를 쓰기 전에 `docs/COMMON_CODE.md`에서 있는 공통 코드를 찾아 씁니다. 같은 코드를 두 번째로 쓰게 되면 공통으로 분리하고 그 목록에 더합니다.
1. 복사·붙여넣기 금지: 다른 곳의 코드 블록(대략 5줄 이상)을 옮겨 쓰지 않고 공통 클래스·조각·스크립트로 분리해 기존 사용처도 바꿉니다(Java, 템플릿, JS, 테스트 모두).
2. 확장은 추가로: 중앙 클래스의 `if`/`switch`나 하드코딩 목록에 항목을 덧붙이지 않고 인터페이스 빈 주입(`List<인터페이스>`), 레지스트리, 마커 애너테이션, 이벤트(`@TransactionalEventListener`)로 새 클래스만 더하면 연결되게 합니다.
3. 쿼리는 적게, 쓰는 칸만: 여러 행을 보이는 쿼리는 큰 칸(`content`, `content_doc` 등)을 읽지 않고 요약 엔티티(`ArticleSummary`, `MessageSummary`)나 필요한 칸만 고릅니다(`ListColumnsTest`). 요청마다 도는 쿼리와 다른 행의 이름·존재만 필요한 곳도 엔티티 전체를 읽지 않습니다(`PageQueriesTest`). 자주 도는 요청은 쿼리 수를 재고 줄입니다(테스트 `support/SqlLog`).
4. 한 클래스에 한 책임: 서비스가 대략 250줄 또는 생성자 의존성 8개를 넘으면 나눕니다. 컨트롤러는 요청·응답 변환만, 업무 규칙·검증은 서비스나 공통 규칙에.
5. 모듈 경계: 기능 코드는 그 기능 패키지(예: `service/member`, `controller/admin/member`)에 두고 다른 기능은 공개된 서비스 메서드로만 씁니다. 여러 모듈 데이터를 다루면(회원 완전 삭제 등) 각 모듈이 자기 처리를 제공합니다(`MemberDataCleanerCoverageTest`).
6. 기존 중복: 작업 범위 안이면 함께 정리하고, 밖이면 고치지 말고 결과 요약과 `docs/prompts/README.md` "다음 진행 작업"에 남깁니다.

## 4. 보안과 화면
- 로그인: 회원(`/login`)과 관리자(`/admin/login`)는 화면과 보안 체인이 따로이고, 다른 쪽 계정은 비밀번호가 틀린 것과 똑같이 거부합니다. 최고 관리자가 아닌 관리자(ADMIN)는 회원 쪽에서는 회원으로만 로그인합니다. 관리자 2단계 인증(OTP·GitHub)을 건너뛰는 경로(HTTP Basic, SNS 등)를 만들지 않습니다.
- 관리자 컨트롤러에는 `@AdminMenu`를 붙입니다(없으면 거부, `AdminMenuPermissionTest`). 회원 대상 자원은 ACL로 확인합니다(FEATURES "Permissions (ACL)").
- CSP(`TemplateContentSecurityPolicyTest`): 인라인 `<script>`·`<style>`, `style=""`·`on*=""` 속성, 외부 CDN 금지(예외: `/challenge`의 Cloudflare Turnstile). 정적 파일은 `th:src`·`th:href`로(내용 해시 주소). Tailwind 클래스를 더하거나 바꾸면 `scripts/build-admin-css.sh`로 CSS를 다시 만들어 함께 커밋합니다. 관리자 화면에서 `hidden`으로 숨기는 요소에는 display 클래스를 붙이지 않습니다.
- 전체 페이지 템플릿은 `<html lang="ko" th:lang="${@siteLanguage.tag()}">`(`TemplateLanguageTest`, 관리자 화면은 `admin/layout.html`이 넣음).
- 서버는 IPv4 전용입니다(`JavaboardApplication.main`). 협의 없이 바꾸지 않습니다.
- 감사 로그(관리자·회원·게시판·보안 네 테이블): 새 작업은 `AuditAction` 상수, `AuditActionBadges` 색, `audit-names/core.txt`의 한국어 이름으로(사이트 저장소는 `AuditActionSource` 빈). 관리자 변경과 회원 자기 작업·글·댓글은 업무와 **같은 트랜잭션**(`MANDATORY`), 인증·인가 실패와 로그인 성공은 **별도 트랜잭션**(`REQUIRES_NEW`). 비밀번호·자격 증명·토큰·요청 본문·쿼리 문자열·설정 값·개인정보는 기록하지 않습니다.
- 운영은 `SPRING_PROFILES_ACTIVE=prod`(`application-prod.yml`).

## 5. 명령과 테스트
- 실행: `./gradlew bootRun`(PostgreSQL과 `.env` 필요), `./gradlew bootRunFakeSns`(가짜 SNS 127.0.0.1:8089, 개발 전용).
- 웹편집기 `src/main/editor`를 바꾸면 `scripts/build-editor.sh`로 `static/site-ui/editor.js`를 만들어 함께 커밋합니다.
- 버전: `build.gradle`의 `version`은 `0.X.NN-beta`. PR마다 머지 직전에 main 번호에서 끝 두 자리를 하나 올리고(`99` 다음은 가운데 자리 +1, `00`부터) README "현재 상태"도 같이 바꿉니다.
- 완료 기준: 컴파일과 관련 테스트 통과, 새 동작엔 테스트 추가, `ddl-auto=validate` 기동 유지(`FlywayMigrationTest`).
- 작업 중에는 바뀐 곳만 `python3 scripts/test-changed.py`(화면·스크립트면 `--browser`도). **머지 판정은 PR의 전체 CI**(기능·성능·화면·보안·데이터 다섯 검사, 2cpu-custom·javaboard-custom과 합친 `site`)이고 하나라도 실패하면 머지하지 않습니다. 테스트가 `docs/`·`manual/`·`src/` 밖의 `*.md`를 읽게 되면 `tests.yml`의 `changes` 판단도 고칩니다.
- **분류마다 개선사항 확인**: 코드를 바꾼 작업은 끝내기 전에 기능·성능·화면·보안·데이터마다 빠진 테스트와 고칠 점을 살펴(`docs/TEST_SCENARIOS.md` "다섯 분류"의 물음, 값을 저장하는 화면이면 그 아래 여섯 물음도), 범위 안의 것은 고치고 나머지는 제안합니다. PR 본문과 결과 요약에 분류마다 한 줄씩 적습니다(없으면 "없음"). 기능이 아닌 새 테스트는 `gradle/test-groups.properties`의 그 분류에 더합니다.
- **`.env`를 불러온 셸에서 테스트하지 않습니다**(환경의 `SPRING_DATASOURCE_*`가 테스트 설정을 이김, `support/TestDatabaseGuard`).
- 테스트 환경: H2 메모리 DB, HTTP 테스트는 `support/WebIntegrationTest` 상속. 같은 설정의 클래스는 컨텍스트를 공유하므로 **클래스마다 다른 사용자 이름·닉네임과 게시판·그룹 코드**를 쓰고, 바꾼 설정은 되돌립니다. H2로 안 보이는 동작은 `db/PostgresFeaturesTest`에.
- 테스트 작성: 코드와 같은 이름의 기능 폴더에(`test-changed.py`가 폴더로 고름, `TestChangedScriptTest`), 페이지 안 순서는 `.satisfies(inOrder(...))`(`TextOrder`), 데이터는 raw SQL 대신 엔티티·리포지토리(마이그레이션 테스트는 예외), 비밀번호 해시는 bcrypt 비용 4(`CheapPasswordHashing`).

## 6. 함께 고칠 문서
기능·설정·설치·관리자 화면을 바꾸면 같은 작업에서 문서도 고칩니다(무엇을 어디에: `docs/DOCS_GUIDE.md`). 늘 지킬 것:
- `README.md`는 하위 문서(`INSTALL.md`, `FAQ.md`, `DEVELOPMENT.md`, `manual/`, `docs/`)의 요약이라 하위 문서를 고치면 README의 그 부분도 맞춥니다.
- 기능은 `docs/features/`의 그 파일, 공통 코드는 `docs/common-code/`의 그 파일, 환경변수는 `.env.bak`(가짜 값만), 관리자에 관한 것은 `manual/`(사진 다시 찍기 포함).
- 문서에 작업 과정 메모("나중에 다시 정리", 질문 번호 등)를 남기지 않습니다.

## 7. 작업 기록 (메인테이너)
메인테이너의 작업은 `docs/prompts/YYYY-MM-DD-<작업-영문-케밥>.txt`로 남기고 코드와 함께 커밋합니다(형식은 `docs/DOCS_GUIDE.md` "작업 기록", 외부 기여자는 필수 아님). 이미 있는 기록(`*.txt`, `HISTORY.md`의 지난 줄)은 고치지 않습니다. 설계 검토(리뷰 PR)의 결정과 결과는 `docs/review/`의 리뷰 문서와 `docs/review/README.md` 목록에 반드시 반영합니다.
