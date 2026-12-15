# AGENTS.md — javaboard 작업 규칙

이 저장소에서 일하는 사람과 AI 코딩 도구(Claude Code, Codex 등)가 늘 지킬 규칙입니다. 매 작업에 읽히므로 원칙과 검사 방법만 두고, 기능별 자세한 내용(클래스·주소·테이블)은 `docs/FEATURES.md`에 둡니다.

## 1. 역할과 협의
- 설계, 스키마, 도메인 정책, 작업 범위는 협의한 뒤 반영합니다.
- 코드 작성·수정, 테스트, 빌드 확인은 이 저장소 기준으로 합니다.
- 한 번에 너무 넓게 바꾸지 않습니다(예: 전체 CRUD + 컨트롤러 + 보안 설정을 한 번에). 요청한 단위(Repository, 서비스, 화면 하나 등)에 집중합니다.
- 먼저 협의할 것: 엔티티·패키지 이동, 스키마 변경, 공개 API(URL·JSON 형식) 변경, 서버 IPv4 전용 해제.

## 2. 핵심 제약
1. 패키지: 루트는 `com.javaboard`, 엔티티는 `com.javaboard.domain.*`. 기능별 패키지 기준은 `docs/ARCHITECTURE.md` "패키지 기준".
2. 스키마: 유일한 기준은 Flyway 마이그레이션(`src/main/resources/db/migration`)입니다. 마이그레이션과 엔티티의 컬럼명·제약조건·타입을 임의로 바꾸지 않고, 변경은 협의 후 **새 버전의 마이그레이션**으로만 합니다. 적용된 마이그레이션은 고치지 않습니다.
   - 스킨이 글마다 값을 저장하면 `articles`의 여분 칸(`extra_1`~`5`, `extra_num_1`·`2`, `extra_date_1`)을 `SkinField`로 먼저 씁니다(FEATURES "Skin fields").
   - 스킨이 게시판마다 값(수수료, 한도 등)을 쓰면 `boards`에 칸을 더하지 말고 `BoardSkin.options()`의 `SkinOption`(`boards.skin_options`)으로 둡니다(FEATURES "Skin settings").
3. DB 이관: MariaDB/MySQL로 옮길 수 있게 `@GeneratedValue(strategy = GenerationType.IDENTITY)`를 유지하고, 방언 종속 문법·트리거 의존 로직을 넣지 않습니다. PostgreSQL에만 있어야 하는 것은 `db/vendor/postgresql`에 둡니다.
4. 감사 필드: `created_at`, `updated_at`은 엔티티의 `@PrePersist`/`@PreUpdate`로 관리합니다.
5. 시각은 서버 시간대와 무관하게: 서버가 서비스 지역과 다른 시간대에 있을 수 있습니다(예: 서버는 미국, 서비스는 한국).
   - 저장 시각은 저장 시간대(`JAVABOARD_STORAGE_TIME_ZONE`, `config/StorageTimeZone`, 기본 `Asia/Seoul`) 기준, 화면 표시는 서비스 시간대(사이트 설정 `site.time_zone`, `DisplayTime` 빈).
   - 시각은 `Instant.now()`, 날짜는 `LocalDate.now(storageTimeZone.zone())`처럼 시간대를 명시합니다.
   - 인자 없는 `LocalDate.now()`·`LocalDateTime.now()`, `ZoneId.systemDefault()`, `new Date()`, `Calendar.getInstance()`, SQL/JPQL `CURRENT_TIMESTAMP`·`CURRENT_DATE`는 쓰지 않습니다(`ServerTimeZoneUsageTest`).
6. 비밀값: 비밀번호·키·토큰·해시는 문서, 작업 기록, 로그, 코드, 커밋, `.env.bak`, 테스트 어디에도 실제 값을 쓰지 않습니다. 실제 값은 `.env`(git 제외)나 서버 환경변수에만 둡니다. `.env`의 값은 읽거나 출력하지 않습니다(이름만 확인).

## 3. 코드 구조와 재사용
새 코드를 쓰기 전에 `docs/COMMON_CODE.md`(Java·템플릿·스크립트·테스트 영역별)에서 이미 있는 공통 코드를 찾아 씁니다. 같은 코드를 두 번째로 쓰게 되면 그때 공통으로 분리하고 그 목록에 더합니다.

1. 복사·붙여넣기 금지: 다른 곳의 코드 블록(대략 5줄 이상)을 그대로 옮겨 쓰지 않습니다. 공통 클래스·조각·스크립트로 분리하고 기존 사용처도 함께 바꿉니다(Java, 템플릿, JS, 테스트 모두).
2. 확장은 추가로: 중앙 클래스의 `if`/`switch`나 하드코딩 목록에 항목을 덧붙이지 않습니다. 인터페이스 구현 빈 주입(`List<인터페이스>`), 레지스트리, 마커 애너테이션, 이벤트(`@TransactionalEventListener`)처럼 새 클래스만 더하면 연결되게 만듭니다.
3. 목록은 보여 주는 칸만 읽습니다: 목록·위젯·마이페이지처럼 여러 행을 보이는 쿼리는 본문 같은 큰 칸(`content`, `content_doc` 등)을 읽지 않습니다. 글·쪽지는 읽기 전용 요약 엔티티(`ArticleSummary`, `MessageSummary`)로 읽고, 다른 표도 필요하면 같은 방식(요약 엔티티나 필요한 칸만 고르는 쿼리)으로 만듭니다(FEATURES "게시판과 그룹", `ListColumnsTest`). 요청마다 도는 쿼리(로그인 확인, 머리말의 포인트 등)와 다른 행의 이름·존재만 필요한 곳도 엔티티 전체(모든 칸, `select *`와 같음)가 아니라 쓰는 칸만 읽습니다(`PageQueriesTest`).
4. 한 클래스에 한 책임: 서비스가 대략 250줄 또는 생성자 의존성 8개를 넘으면 책임별로 나눕니다. 컨트롤러는 요청·응답 변환만 하고, 업무 규칙·검증은 서비스나 공통 규칙에 둡니다.
5. 모듈 경계: 기능 코드는 그 기능 패키지(예: `service/member`, `controller/admin/member`)에 두고, 다른 기능은 공개된 서비스 메서드로만 씁니다. 회원 완전 삭제처럼 여러 모듈 데이터를 다루면 각 모듈이 자기 처리를 제공합니다(`MemberDataCleanerCoverageTest`).
6. 기존 중복: 작업 범위 안이면 함께 정리하고, 범위 밖이면 고치지 말고 결과 요약과 `docs/prompts/README.md` "3. 다음 진행 작업"에 남깁니다.

## 4. 보안과 화면
- 로그인: 회원(`/login`)과 관리자(`/admin/login`)는 로그인 화면과 보안 체인이 따로이고, 각 화면은 다른 쪽 계정을 비밀번호가 틀린 것과 똑같이 거부합니다. 관리자 OTP를 건너뛰는 경로(HTTP Basic, SNS 등)를 만들지 않습니다. 자세한 흐름: FEATURES "Cross-cutting", "Administrator OTP".
- 관리자 컨트롤러에는 `@AdminMenu`를 붙입니다(없으면 거부, `AdminMenuPermissionTest`). 회원 대상 자원은 ACL로 확인합니다(FEATURES "Permissions (ACL)", "Admin menus").
- Content-Security-Policy를 지킵니다(`TemplateContentSecurityPolicyTest`가 템플릿·관리자 스크립트를 검사):
  - 인라인 `<script>`·`<style>`, `style=""`·`on*=""` 속성, 외부 CDN을 쓰지 않습니다(예외: `/challenge`의 Cloudflare Turnstile).
  - 정적 파일은 꼭 Thymeleaf `th:src`·`th:href`로 참조합니다(내용 해시 주소가 붙음).
  - Tailwind 클래스를 더하거나 바꾸면 `scripts/build-admin-css.sh`로 관리자·사이트 CSS를 다시 만들고 함께 커밋합니다. 관리자 화면에서 `hidden`으로 숨기는 요소에는 display 클래스를 붙이지 않습니다.
- 페이지 언어: 전체 페이지 템플릿은 `<html lang="ko" th:lang="${@siteLanguage.tag()}">`(`TemplateLanguageTest`). 관리자 화면은 `admin/layout.html`이 넣습니다.
- 서버는 IPv4 전용입니다(`JavaboardApplication.main`의 `java.net.preferIPv4Stack=true`, 감사 로그 IP를 IPv4로). 협의 없이 바꾸지 않습니다.
- 감사 로그: 목적별 네 테이블(관리자·회원·게시판·보안)이며, 새로 기록할 작업은 `AuditAction` 상수(종류 포함)와 `AuditActionBadges` 색으로 더합니다(`V11SplitAuditLogsTest`).
  - 관리자 변경과 회원 자기 작업·글·댓글은 업무 변경과 **같은 트랜잭션**(`MANDATORY`)에 기록해 함께 롤백되게 합니다.
  - 인증·인가 실패와 로그인 성공은 **별도 트랜잭션**(`REQUIRES_NEW`)에 기록하고, 기록 실패가 로그인을 막지 않게 합니다.
  - 비밀번호, 자격 증명, 토큰, 요청 본문, 쿼리 문자열, 설정 값, 개인정보는 기록하지 않습니다.
- 운영은 `SPRING_PROFILES_ACTIVE=prod`(`application-prod.yml`: Secure 쿠키, 내부 프록시의 forwarded 헤더, Swagger 꺼짐)입니다.

## 5. 명령과 테스트
- 실행: `./gradlew bootRun`(PostgreSQL과 `.env` 필요). `./gradlew bootRunFakeSns`는 가짜 네이버·카카오·구글·애플(127.0.0.1:8089)로 실제 키 없이 SNS 로그인을 시험합니다(개발 전용, 운영 프로필이면 거부, jar에 들어가지 않음).
- 웹편집기 번들: `src/main/editor`를 바꾸면 `scripts/build-editor.sh`(Node 필요)로 `static/site-ui/editor.js`를 만들고 함께 커밋합니다.
- 완료 기준: 컴파일과 관련 테스트가 통과하고, 새 동작에는 테스트를 더하며, 모든 기존 테스트가 계속 통과하고, `ddl-auto=validate`로 기동이 유지됩니다(엔티티와 마이그레이션이 맞음, `FlywayMigrationTest`).
- 테스트 범위: 바뀐 부분만 `./gradlew test --tests ...`로 돌립니다.
  - 바뀐 클래스의 테스트, 바뀐 템플릿을 그리는 웹 테스트
  - 걸릴 수 있는 규칙 검사 테스트(예: `TemplateContentSecurityPolicyTest`, `MemberDataCleanerCoverageTest`, 새 설정이면 `SiteSettingAdminControllerTest`, 새 감사 작업이면 `V11SplitAuditLogsTest`, 환경변수면 `EnvSampleTest`)
  - 바뀐 화면의 브라우저 테스트
  - 전체 테스트(`./gradlew test`)는 보안 설정, 마이그레이션, 공통 기반처럼 영향이 넓을 때만 돌립니다.
- 테스트 환경: H2 메모리 DB(대부분 Hibernate가 만든 스키마, Spring 컨텍스트마다 무작위 DB). HTTP 테스트는 `support/WebIntegrationTest`를 상속하고, 같은 설정의 테스트 클래스는 컨텍스트를 공유하므로 **클래스마다 다른 사용자 이름**을 씁니다. `FlywayMigrationTest`가 실제 마이그레이션을 H2(PostgreSQL 모드)에 적용해 엔티티와 대조합니다. H2의 호환 모드는 PostgreSQL이 아닙니다.
- **`.env`를 불러온 셸에서 테스트를 돌리지 않습니다.** 환경의 `SPRING_DATASOURCE_*`가 테스트 설정을 이겨 `create-drop`이 실제 DB를 지울 수 있습니다(`support/TestDatabaseGuard`가 H2가 아닌 DB를 막지만 습관으로 지킵니다).
- 실제 PostgreSQL 마이그레이션 확인(선택, 마이그레이션을 바꾸면 실행): `JAVABOARD_PG_TEST_URL`·`JAVABOARD_PG_TEST_USERNAME`·`JAVABOARD_PG_TEST_PASSWORD`를 주고 `./gradlew test --tests com.javaboard.db.PostgresFlywayMigrationTest`. 임시 `javaboard_migration_test_*` 스키마를 만들고 지웁니다.
- 브라우저 테스트(선택, 화면·스크립트를 바꾸면 실행): 처음 한 번 `./gradlew playwrightInstall`, 그다음 `JAVABOARD_BROWSER_TESTS=true ./gradlew test --tests '*BrowserTest'`(관리자·게시판·홈·회원·쪽지·SNS 화면). 브라우저 콘솔 오류(스크립트 오류, CSP 위반)도 실패로 봅니다.

## 6. 함께 고칠 문서
- `README.md`는 다른 문서의 요약입니다. `INSTALL.md`, `FAQ.md`, `DEVELOPMENT.md`, `manual/`, `docs/` 같은 하위 문서를 고치면 README의 해당 부분(설치 절의 단계·명령, 주요 기능, 환경변수, 문서 안내 등)도 같은 작업에서 맞춥니다.
- 기능이 바뀌면 `docs/FEATURES.md`의 그 기능 절을, 공통 코드를 새로 분리하면 `docs/COMMON_CODE.md`를 같은 작업에서 고칩니다.
- `INSTALL.md`(설치·운영 매뉴얼): 환경변수, 필요 프로그램·버전, DB 준비, 빌드·실행, 업로드 폴더, 운영 프로필·프록시, 첫 관리자, 백업·복원, 업데이트 절차가 바뀌면 같은 작업에서 고칩니다. README "설치" 절은 INSTALL.md와 같은 순서·명령으로 맞추고 각 단계에서 INSTALL.md의 절을 가리킵니다.
- `manual/`(관리자 매뉴얼, GitHub Pages로 공개): 관리자에 관한 것이 바뀌면 — 관리자 메뉴가 생기거나 없어짐, 화면의 칸·버튼·문구, 관리자가 정하는 설정, 관리자 권한·로그인·OTP, 관리자 작업의 동작과 제약 — 같은 작업에서 매뉴얼의 그 절을 고치고(새 메뉴면 절과 사진을 더함, `AdminManualScreenshots`의 메뉴 목록에도) `scripts/manual-screenshots.sh`로 화면 사진을 다시 찍습니다(테스트 서버의 예시 데이터, 한글 글꼴 필요). 작업 기록의 변경 파일에 `manual/`을 적습니다. 개발 문서(`docs/`)의 클래스·테이블 이름은 넣지 않습니다.
- `FAQ.md`(설치·운영 자주 묻는 질문): 사용자가 설치·운영·동작에 대해 물어 답한 것 중 다른 사람도 궁금해할 만한 것은 같은 작업에서 질문과 짧은 답을 더하고, 자세한 내용은 INSTALL.md 등의 절로 링크합니다. 답이 가리키는 동작·절차가 바뀌면 그 답도 고칩니다.
- `.env.bak`(배포용 샘플 `.env`, 가짜 값만): 환경변수가 생기거나 바뀌거나 없어지면 같은 작업에서 고칩니다(`EnvSampleTest`가 yml 변수를 검사, `@Value`로만 읽는 변수는 직접 추가).
- `DEVELOPMENT.md`(받아서 내 사이트로 고치는 사람의 매뉴얼):
  - 사용자 화면은 `src/main/**`가 아니라 `custom/` 폴더(`JAVABOARD_CUSTOM_DIR`, git 제외)에 같은 경로로 복사해 고칩니다. 템플릿과 `/site-ui/**`는 파일 단위로 덮어쓰고 `custom.css`·`custom.js`는 모든 사이트 화면에 붙습니다(`config/custom/CustomFiles`).
  - 관리자 템플릿, 관리자 화면이 쓰는 조각·사이트 파일은 덮어쓸 수 없습니다(`ProtectedTemplates`가 자동으로 찾음).
  - 사이트 템플릿 구조·화면 값·`custom/` 동작·CSP 규칙·스킨 확장·업데이트 절차가 바뀌면 같은 작업에서 고칩니다. 복사해 쓰는 사람이 옮겨야 할 템플릿 변경(값 이름, 필수 `id`·`data-*`, 보안 수정)은 작업 기록에 적습니다.

## 7. 작업 기록 (메인테이너)
메인테이너의 작업 프롬프트(Gemini에서 쓰고 붙여 넣음)는 누구나 이력을 따라갈 수 있게 남깁니다. 외부 기여자의 Pull Request에는 필수가 아닙니다.
- 파일: `docs/prompts/YYYY-MM-DD-<작업-영문-케밥>.txt`(작업한 날짜).
- 내용: 프롬프트 원문(중간 질문과 답은 괄호로), "사용자 결정:" 목록, `--- 답변, <모델 이름>` 줄, 그리고 한국어 결과 요약: 제안하고 반영한 것, 변경 내용, 재사용한 공통 코드, 새로 분리한 공통 코드, 변경 파일, 테스트(실제로 돌린 테스트와 개수, 예: `PolicyConsentWebTest` 3 PASS — 돌리지 않은 전체 테스트 개수는 쓰지 않음), 남은 일·확인하지 못한 것.
- 작업이 끝나면 쓰고 코드 변경과 함께 커밋합니다. `docs/prompts/README.md`의 "1. 완료된 핵심 작업"(체크 항목 추가), "2. 현재 상태"(Total Quality Gate는 전체 테스트를 돌렸을 때만 갱신), "3. 다음 진행 작업"(남은 일·미확인)도 같은 커밋에서 고칩니다.
- 이미 있는 `docs/prompts/*.txt`는 고치지 않습니다(지난 작업 기록). 그 폴더에서 고치는 파일은 `README.md`뿐입니다.

## 참고 문서
- README.md(소개·기능), INSTALL.md(설치·운영), FAQ.md(자주 묻는 질문), DEVELOPMENT.md(화면 고치기·확장), LICENSE(Apache-2.0)
- docs/FEATURES.md(기능별 정책·구현), docs/COMMON_CODE.md(공통 코드), docs/ARCHITECTURE.md(패키지 구조), docs/DB_DESIGN.md(테이블·DB 이관)
