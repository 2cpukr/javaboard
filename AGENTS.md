# AGENTS.md — javaboard 작업 규칙

이 저장소에서 일하는 사람과 AI 코딩 도구(Claude Code, Codex 등)가 늘 지킬 규칙입니다. 매 작업에 읽히므로 원칙과 검사 방법만 둡니다. 자세한 내용은 필요할 때 그 부분만 읽습니다:
- 기능별 규칙(클래스·주소·테이블): `docs/FEATURES.md`에서 그 기능 절만(목차 참고).
- 공통 코드: `docs/COMMON_CODE.md`에서 작업하는 영역만(검색해서 찾음).
- 문서를 고치거나 작업 기록을 쓸 때: `docs/DOCS_GUIDE.md`.

## 0. 코어와 사이트 저장소
- 이 저장소는 모든 사이트가 함께 쓰는 **코어**입니다. 사이트 운영자는 코어를 받은 그대로 두고 업데이트(보안 패치 등)만 받습니다. 코어를 고친 사이트는 javaboard와 결별(fork)하는 것이라 업데이트를 받기 어려워집니다.
- 한 사이트만을 위한 화면·설정·새 기능(예: 쇼핑몰, 사이트 전용 관리자 메뉴)은 코어가 아니라 그 사이트의 **사이트 저장소**(`custom/`과 `src/main/java/com/javaboard/sites/<사이트>`, 예: 2cpukr/2cpu-custom)에서 만듭니다(`DEVELOPMENT.md` "4"·"7"). 사이트 저장소에서 작업하라는 요청을 받으면 이 저장소의 파일을 고치지 않습니다.
- 코어에는 모든 사이트에 쓸모 있는 기능·수정과, 사이트 저장소가 코어를 고치지 않고 붙을 수 있는 확장 지점(인터페이스 빈, 이벤트, `@AdminMenu` 등)만 더합니다. 사이트 저장소에 필요한 확장 지점이 없으면 그 사이트에서 코어를 고치지 말고 코어에 확장 지점을 먼저 더합니다.

## 1. 역할과 협의
- 개발 원칙: 운영에 필요한 최소한의 정보만 수집하고, 사용자의 개인정보와 사생활을 존중하는 방향으로 개발합니다. 새 칸·기록·로그·통계를 더할 때는 꼭 필요한지, 얼마나 보관하는지, 누가 볼 수 있는지 먼저 따집니다.
- 화면 모양(UX: 색, 크기, 배치, 부품 모양)을 바꿀 때는 코드를 반영하기 전에 시안(바뀐 화면 사진, 가능하면 전후 비교)을 먼저 보여 주고 승인을 받습니다. 여러 테마·화면에 걸치면 대표 화면을 테마별로 보여 줍니다.
- 설계, 스키마, 도메인 정책, 작업 범위는 협의한 뒤 반영합니다. 먼저 협의할 것: 엔티티·패키지 이동, 스키마 변경, 공개 API(URL·JSON 형식) 변경, 서버 IPv4 전용 해제.
- 한 번에 너무 넓게 바꾸지 않습니다(예: 전체 CRUD + 컨트롤러 + 보안 설정을 한 번에). 요청한 단위(Repository, 서비스, 화면 하나 등)에 집중합니다.

## 2. 핵심 제약
1. 패키지: 루트는 `com.javaboard`, 엔티티는 `com.javaboard.domain.*`. 기능별 패키지 기준은 `docs/ARCHITECTURE.md` "패키지 기준".
2. 스키마: 유일한 기준은 Flyway 마이그레이션(`src/main/resources/db/migration`)입니다. 마이그레이션과 엔티티의 컬럼명·제약조건·타입을 임의로 바꾸지 않고, 변경은 협의 후 **새 버전의 마이그레이션**으로만 합니다. 적용된 마이그레이션은 고치지 않습니다. 스킨이 쓰는 값은 칸을 더하기 전에 글마다 `SkinField`(`articles.extra_*`), 게시판마다 `SkinOption`(`boards.skin_options`)을 씁니다(FEATURES "Skin fields", "Skin settings").
3. DB 이관: MariaDB/MySQL로 옮길 수 있게 `@GeneratedValue(strategy = GenerationType.IDENTITY)`를 유지하고, 방언 종속 문법·트리거 의존 로직을 넣지 않습니다. PostgreSQL에만 있어야 하는 것은 `db/vendor/postgresql`에 둡니다.
4. 감사 필드: `created_at`, `updated_at`은 엔티티의 `@PrePersist`/`@PreUpdate`로 관리합니다.
5. 시각은 서버 시간대와 무관하게(서버는 미국, 서비스는 한국일 수 있음): 저장 시각은 저장 시간대(`config/StorageTimeZone`, `JAVABOARD_STORAGE_TIME_ZONE`), 화면 표시는 서비스 시간대(`DisplayTime`, `site.time_zone`). `Instant.now()`, `LocalDate.now(storageTimeZone.zone())`처럼 시간대를 명시하고, 인자 없는 `LocalDate.now()`·`LocalDateTime.now()`, `ZoneId.systemDefault()`, `new Date()`, `Calendar.getInstance()`, SQL/JPQL `CURRENT_TIMESTAMP`·`CURRENT_DATE`는 쓰지 않습니다(`ServerTimeZoneUsageTest`).
6. 비밀값: 비밀번호·키·토큰·해시는 문서, 작업 기록, 로그, 코드, 커밋, `.env.bak`, 테스트 어디에도 실제 값을 쓰지 않습니다. 실제 값은 `.env`(git 제외)나 서버 환경변수에만 둡니다. `.env`의 값은 읽거나 출력하지 않습니다(이름만 확인).

## 3. 코드 구조와 재사용
새 코드를 쓰기 전에 `docs/COMMON_CODE.md`에서 이미 있는 공통 코드를 찾아 씁니다. 같은 코드를 두 번째로 쓰게 되면 그때 공통으로 분리하고 그 목록에 더합니다.

1. 복사·붙여넣기 금지: 다른 곳의 코드 블록(대략 5줄 이상)을 그대로 옮겨 쓰지 않습니다. 공통 클래스·조각·스크립트로 분리하고 기존 사용처도 함께 바꿉니다(Java, 템플릿, JS, 테스트 모두).
2. 확장은 추가로: 중앙 클래스의 `if`/`switch`나 하드코딩 목록에 항목을 덧붙이지 않습니다. 인터페이스 구현 빈 주입(`List<인터페이스>`), 레지스트리, 마커 애너테이션, 이벤트(`@TransactionalEventListener`)처럼 새 클래스만 더하면 연결되게 만듭니다.
3. 쿼리는 적게, 쓰는 칸만: 목록·위젯·마이페이지처럼 여러 행을 보이는 쿼리는 본문 같은 큰 칸(`content`, `content_doc` 등)을 읽지 않고 요약 엔티티(`ArticleSummary`, `MessageSummary`)나 필요한 칸만 고르는 쿼리를 씁니다(`ListColumnsTest`). 요청마다 도는 쿼리(로그인 확인, 머리말 등)와 다른 행의 이름·존재만 필요한 곳도 엔티티 전체(`select *`와 같음)를 읽지 않습니다(`PageQueriesTest`). 자주 도는 요청은 쿼리 수를 재고 줄입니다(테스트 `support/SqlLog`).
4. 한 클래스에 한 책임: 서비스가 대략 250줄 또는 생성자 의존성 8개를 넘으면 책임별로 나눕니다. 컨트롤러는 요청·응답 변환만 하고, 업무 규칙·검증은 서비스나 공통 규칙에 둡니다.
5. 모듈 경계: 기능 코드는 그 기능 패키지(예: `service/member`, `controller/admin/member`)에 두고, 다른 기능은 공개된 서비스 메서드로만 씁니다. 회원 완전 삭제처럼 여러 모듈 데이터를 다루면 각 모듈이 자기 처리를 제공합니다(`MemberDataCleanerCoverageTest`).
6. 기존 중복: 작업 범위 안이면 함께 정리하고, 범위 밖이면 고치지 말고 결과 요약과 `docs/prompts/README.md` "다음 진행 작업"에 남깁니다.

## 4. 보안과 화면
- 로그인: 회원(`/login`)과 관리자(`/admin/login`)는 로그인 화면과 보안 체인이 따로이고, 각 화면은 다른 쪽 계정을 비밀번호가 틀린 것과 똑같이 거부합니다. 최고 관리자 말고 관리자(ADMIN)는 회원이기도 해서 회원 쪽에서는 회원으로만 로그인합니다(관리자 권한 없음). 관리자 2단계 인증(OTP나 GitHub)을 건너뛰는 경로(HTTP Basic, SNS 등)를 만들지 않습니다(FEATURES "Cross-cutting", "Administrator OTP").
- 관리자 컨트롤러에는 `@AdminMenu`를 붙입니다(없으면 거부, `AdminMenuPermissionTest`). 회원 대상 자원은 ACL로 확인합니다(FEATURES "Permissions (ACL)").
- Content-Security-Policy(`TemplateContentSecurityPolicyTest`): 인라인 `<script>`·`<style>`, `style=""`·`on*=""` 속성, 외부 CDN을 쓰지 않습니다(예외: `/challenge`의 Cloudflare Turnstile). 정적 파일은 꼭 `th:src`·`th:href`로 참조합니다(내용 해시 주소). Tailwind 클래스를 더하거나 바꾸면 `scripts/build-admin-css.sh`로 관리자·사이트 CSS를 다시 만들어 함께 커밋합니다. 관리자 화면에서 `hidden`으로 숨기는 요소에는 display 클래스를 붙이지 않습니다.
- 페이지 언어: 전체 페이지 템플릿은 `<html lang="ko" th:lang="${@siteLanguage.tag()}">`(`TemplateLanguageTest`, 관리자 화면은 `admin/layout.html`이 넣음).
- 서버는 IPv4 전용입니다(`JavaboardApplication.main`의 `java.net.preferIPv4Stack=true`). 협의 없이 바꾸지 않습니다.
- 감사 로그(관리자·회원·게시판·보안 네 테이블): 새 작업은 `AuditAction` 상수와 `AuditActionBadges` 색으로 더합니다(`V11SplitAuditLogsTest`; 사이트 저장소는 `AuditActionSource` 빈, DEVELOPMENT "확장"). 관리자 변경과 회원 자기 작업·글·댓글은 업무와 **같은 트랜잭션**(`MANDATORY`), 인증·인가 실패와 로그인 성공은 **별도 트랜잭션**(`REQUIRES_NEW`, 기록 실패가 로그인을 막지 않게). 비밀번호, 자격 증명, 토큰, 요청 본문, 쿼리 문자열, 설정 값, 개인정보는 기록하지 않습니다.
- 운영은 `SPRING_PROFILES_ACTIVE=prod`(`application-prod.yml`: Secure 쿠키, 내부 프록시의 forwarded 헤더)입니다.

## 5. 명령과 테스트
- 실행: `./gradlew bootRun`(PostgreSQL과 `.env` 필요). `./gradlew bootRunFakeSns`는 가짜 네이버·카카오·구글·애플(127.0.0.1:8089)로 SNS 로그인을 시험합니다(개발 전용, jar에 들어가지 않음).
- 웹편집기 번들: `src/main/editor`를 바꾸면 `scripts/build-editor.sh`(Node 필요)로 `static/site-ui/editor.js`를 만들어 함께 커밋합니다.
- 버전: `build.gradle`의 `version`은 베타 `0.X.NN-beta`입니다(지금 `0.2`). pull request마다 마지막 두 자리를 하나 올립니다(`0.2.00-beta` → `0.2.01-beta`). `99`를 넘으면 가운데 자리를 올리고 `00`부터 다시 셉니다(`0.1.99` 다음은 `0.2.00`). 여러 PR이 함께 열려 번호가 겹치지 않게, 머지 직전에 main의 번호에서 하나 올립니다(충돌하면 main 번호 + 1로 다시). README "현재 상태"의 번호도 함께 바꿉니다.
- 완료 기준: 컴파일과 관련 테스트가 통과하고, 새 동작에는 테스트를 더하며, 기존 테스트가 계속 통과하고, `ddl-auto=validate`로 기동이 유지됩니다(`FlywayMigrationTest`).
- 테스트 범위: 작업 중에는 바뀐 곳의 테스트만 `python3 scripts/test-changed.py`로 돌립니다(바뀐 파일로 그룹을 골라 한 번에 실행, 공통 기반·마이그레이션·모르는 경로는 전체, 규칙 검사는 늘 포함). 그룹을 직접 고를 때는 `./gradlew test -Pgroups=board,quick`(패키지 이름과 `gradle/test-groups.properties`의 종류). **머지 전 판정은 PR마다 도는 전체 테스트 CI**(`.github/workflows/tests.yml`, 문서만 바꾼 PR은 건너뜀)이고, 실패하면 머지하지 않습니다. 같은 CI의 `site` 작업이 사이트 저장소(2cpu-custom, PR과 같은 이름의 브랜치가 있으면 그 브랜치)를 이 변경과 합쳐 빌드·테스트하므로, 그것이 실패해도 머지하지 않습니다. 테스트가 `docs/`·`manual/`·`src/` 밖의 `*.md`를 읽게 되면 그 판단(`tests.yml`의 `changes`)도 함께 고칩니다. 시간은 `python3 scripts/test-report.py`로 봅니다.
- 테스트 환경: H2 메모리 DB(대부분 Hibernate가 만든 스키마, 컨텍스트마다 무작위 DB). HTTP 테스트는 `support/WebIntegrationTest`를 상속하고, 같은 설정의 테스트 클래스는 컨텍스트를 공유하므로 **클래스마다 다른 사용자 이름**을 씁니다. `FlywayMigrationTest`만 실제 마이그레이션을 H2 PostgreSQL 모드에 적용해 엔티티와 대조합니다.
- **`.env`를 불러온 셸에서 테스트를 돌리지 않습니다.** 환경의 `SPRING_DATASOURCE_*`가 테스트 설정을 이겨 실제 DB를 지울 수 있습니다(`support/TestDatabaseGuard`가 막지만 습관으로 지킵니다).
- 실제 PostgreSQL 확인(마이그레이션이나 PostgreSQL에서만 도는 SQL·파티션·동시 쓰기를 바꾸면): `JAVABOARD_PG_TEST_URL`·`_USERNAME`·`_PASSWORD`를 주고 `./gradlew test --tests 'com.javaboard.db.Postgres*'`(임시 스키마를 만들고 지움, PR에서는 `postgres-migrations.yml`이 돌림). H2로는 보이지 않는 동작의 테스트는 `db/PostgresFeaturesTest`에 더합니다.
- 브라우저 테스트(화면·스크립트를 바꾸면): 처음 한 번 `./gradlew playwrightInstall`, 그다음 `python3 scripts/test-changed.py --browser` 또는 `JAVABOARD_BROWSER_TESTS=true ./gradlew test -Pgroups=browser`. 콘솔 오류(스크립트 오류, CSP 위반)도 실패입니다. 화면을 바꾼 PR에서는 CI(`browser-tests.yml`)도 돌립니다.
- 테스트 작성: 페이지 안의 순서는 `.satisfies(inOrder(...))`(`TextOrder`, `containsSubsequence`는 큰 HTML에서 느림), 데이터는 raw SQL 대신 엔티티·리포지토리(칸이 늘어도 깨지지 않게, 마이그레이션 테스트는 예외), 같은 컨텍스트를 나누는 다른 클래스를 위해 바꾼 설정은 되돌립니다. 테스트 비밀번호 해시는 bcrypt 비용 4(`CheapPasswordHashing`)입니다.

## 6. 함께 고칠 문서
기능·설정·설치·관리자 화면을 바꾸면 그 작업에서 문서도 고칩니다. 어떤 변경에 어떤 문서를 고치는지와 쓰는 법은 `docs/DOCS_GUIDE.md`에 있고, 그중 늘 지킬 것은:
- `README.md`는 다른 문서의 요약이라, 하위 문서(`INSTALL.md`, `FAQ.md`, `DEVELOPMENT.md`, `manual/`, `docs/`)를 고치면 README의 그 부분도 맞춥니다.
- 기능은 `docs/FEATURES.md` 그 절, 공통 코드는 `docs/COMMON_CODE.md`, 환경변수는 `.env.bak`(가짜 값만), 관리자에 관한 것은 `manual/`(사진 다시 찍기 포함).

## 7. 작업 기록 (메인테이너)
메인테이너의 작업은 `docs/prompts/YYYY-MM-DD-<작업-영문-케밥>.txt`로 남기고 코드와 함께 커밋합니다(형식은 `docs/DOCS_GUIDE.md` "작업 기록"). 외부 기여자의 Pull Request에는 필수가 아닙니다. 이미 있는 기록(`*.txt`, `HISTORY.md`의 지난 줄)은 고치지 않습니다.
설계 검토(리뷰 PR)의 결정과 결과는 `docs/review/`의 리뷰 문서와 `docs/review/README.md` 목록에 반드시 반영합니다(처리 순서는 `docs/DOCS_GUIDE.md` "설계 검토").

## 참고 문서
README.md(소개·기능), INSTALL.md(설치·운영), FAQ.md(자주 묻는 질문), DEVELOPMENT.md(화면 고치기·확장), manual/(관리자 매뉴얼), docs/FEATURES.md(기능별 정책·구현), docs/COMMON_CODE.md(공통 코드), docs/ARCHITECTURE.md(패키지 구조), docs/DB_DESIGN.md(테이블·DB 이관), docs/DOCS_GUIDE.md(문서·작업 기록 규칙)
