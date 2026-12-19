# javaboard 기능 상세

기능마다 **어떻게 동작해야 하는지(정책)**와 **어떻게 만들어져 있는지(테이블·주소·클래스)**를 한곳에 적은 문서입니다. 매 작업에 읽히지 않도록 `AGENTS.md`에서 뺀 내용이며, 기능을 고치기 전에 그 기능 절만 찾아 읽습니다(절 제목 뒤 괄호의 영어 이름은 코드 주석이 가리키는 이름입니다). 기능이 바뀌거나 새로 생기면 같은 작업에서 그 절을 고칩니다.

- 패키지와 모듈 연결: `docs/ARCHITECTURE.md`, 테이블과 마이그레이션 이력: `docs/DB_DESIGN.md`, 재사용할 공통 코드: `docs/COMMON_CODE.md`
- 표기: "감사"는 감사 로그 기록, "메뉴"는 관리자 메뉴 권한 키, "설정"은 사이트 설정(`site_settings`) 키, 속성(`javaboard.*`)은 `application.yml` 값입니다.

## 목차
1. 공통 규칙 — 로그인 화면, 관리자 주소 보호, 정적 파일·CSP, 시각, 언어, 네트워크, 감사 로그, 오류 기록
2. 회원 — 가입·동의·SNS·찾기·메일·이메일 인증·로그인 제한·관리자 OTP·화면·레벨·관리·내 글·스크랩·약관
3. 권한(ACL)과 관리자 메뉴
4. 사이트 기능 — 배너, 팝업, 쪽지, 알림, 금지어, 현재 접속자, 방문자, 검색어 통계, IP·이메일 도메인·봇 차단, Turnstile, User-Agent 통계
5. 게시판 — 권한, 게시판, 검색, 글, 공지, 비밀글, 복사·이동, 인기글, 신고, 투표, 첨부, 웹편집기, 댓글, 스킨
6. 작성 제한
7. 포인트와 출석
8. DB 파티션
9. 사용자 화면 폴더(custom)
10. 사이트 설정
11. 회원 앱 API — 토큰 로그인, 가입·SNS·찾기·탈퇴, 앱 설정(버전·점검), 게시판·글·댓글·첨부, 신고, 알림·푸시, 쪽지

---

## 1. 공통 규칙 (Cross-cutting)

규칙 자체는 `AGENTS.md`에 있고, 여기는 그 뒤의 자세한 내용입니다.

### 로그인 화면 (Sign-in pages)
- 회원과 관리자는 로그인 화면과 보안 체인이 따로입니다(`SecurityConfig`: `/admin/**`는 `adminSecurityFilterChain`, 사이트는 `securityFilterChain`, 둘 다 `SignInForms`가 `AccountKind`로 만듦).
  - 회원: `/login`(사이트 화면, `LoginPageController`, `templates/login.html`, 좁은 레이아웃, SNS 버튼·회원가입 링크) → 홈 `/`, 로그아웃 `POST /logout` → `/login?logout`
  - 관리자: `/admin`·`/admin/`은 `/admin/dashboard`로 넘김(`AdminDashboardController.home`, 로그인 전이면 로그인 화면), `/admin/login`(`AdminLoginPageController`, `templates/admin/login.html`, 아이디·비밀번호만, SNS·가입 없음, `noindex`, 로그인 전에는 관리자 CSS만 열림) → `/admin/dashboard`, 로그아웃 `POST /admin/logout` → `/admin/login?logout`
- 각 화면은 다른 쪽 계정을 비밀번호가 틀린 것과 똑같이 거부합니다. 관리자 계정으로 `/login`, 회원 계정으로 `/admin/login`에 오면 비밀번호가 맞아도 "아이디 또는 비밀번호가 올바르지 않습니다."이고 로그인 실패로 셉니다(시도 제한, `LOGIN_FAILURE` `BAD_CREDENTIALS`). `SignInDetails`가 화면 종류를 싣고 `ThrottledAuthenticationProvider`가 확인합니다.
- 실패는 `<화면>?error=true`(로그인 차단 중이면 `?error=locked`). 로그인하지 않고 관리자 화면에 가면 `/admin/login`, 마이페이지면 `/login`. 회원 화면에는 관리자 로그인 주소를 링크하지 않습니다.
- OTP를 쓰는 관리자(또는 `security.admin_otp_required`가 켜져 있으면 모든 관리자)는 비밀번호 다음 `/admin/login/otp`에서 멈춥니다(아래 "관리자 OTP").
- 비밀번호 보기: 사이트 설정 `login.password_reveal`(그룹 "로그인", `security/PasswordRevealSetting` 빈 `passwordReveal`, 기본 켬)이 켜져 있으면 사이트·관리자·관리자 로그인 화면이 `site-ui/password-reveal.js`를 불러 모든 `input[type=password]` 오른쪽에 눈 버튼(`button.password-reveal-button`, `aria-pressed`, "비밀번호 보기/숨기기")을 넣습니다. 폼을 보내거나 되돌리면 다시 가림, `data-no-reveal`을 붙인 칸은 제외. 끄면 스크립트를 불러오지 않습니다. 앱은 `GET /api/v1/app`의 `passwordReveal`을 따릅니다.
- 로그인 후 이동: 관리자는 대시보드, 회원은 홈. 회원은 관리자 화면에 들어갈 수 없고 관리자는 마이페이지를 쓰지 않습니다.

### 관리자 주소 보호 (Admin access)
- `security/admin`. 서버 설정(환경변수, 기동 때 한 번 읽음, 틀린 값이면 기동 실패)이라 관리자 화면에서 바꿀 수 없습니다(`AdminAccess`).
  - `JAVABOARD_ADMIN_PATH`(`javaboard.security.admin.path`, 영문·숫자·`-`·`_` 8~64자, `admin`·`api` 불가): 관리자 영역이 `/<값>/admin/**`, `/<값>/api/admin/**`에서만 열리고, 원래 `/admin/**`·`/api/admin/**`는 404.
  - `JAVABOARD_ADMIN_ALLOWED_IPS`(`...allowed-ips`, IPv4 주소·대역 쉼표 구분, `IpRange` 재사용): 목록 밖 `getRemoteAddr()`는 관리자 영역에서 404. 비우면 모든 주소.
- 관리자 API는 공개하지 않습니다(사용자 결정 2026-12-15): `/api/admin/**`는 관리자 화면 스크립트 전용으로 폼 로그인(+OTP) 세션과 CSRF 토큰만 받고, `/admin/**`·`/api/**` 체인에 HTTP Basic이 없으며 401에 `WWW-Authenticate`도 보내지 않습니다. Swagger·OpenAPI 문서(springdoc)도 없습니다(애너테이션 `swagger-annotations`만 설명으로 남김). 테스트는 `WebIntegrationTest.request(path, 아이디, 비밀번호)`가 그 경로들에서 로그인 폼으로 세션을 얻어 붙입니다(사이트 화면은 Basic 그대로).
- `AdminGateFilter`(Spring Security와 `IpBlockFilter`보다 앞, `DEFAULT_FILTER_ORDER - 20`): 디코딩·정규화된 경로(`getServletPath`+`getPathInfo`)로 판단해 `/%61dmin`, `/x/../admin`으로 돌아가지 못합니다. 비밀 경로로 온 요청은 `AdminPathRequest`가 `/admin/...`으로 보이게 해서 보안 체인·컨트롤러·로그인 후 되돌아가기가 원래 주소 그대로 동작합니다. 404는 `sendError`(사이트 오류 화면, 관리자 영역이 있다는 표시 없음).
- 주소 쓰기: 템플릿 링크 `@{/admin/...}`는 `AdminLinkBuilder`(Thymeleaf 링크 빌더; Spring Security가 `encodeURL`을 끄고 내용 해시 주소 변환이 그 뒤를 부르지 않기 때문), 리다이렉트·`Location` 헤더는 `AdminLinks`(응답 래퍼)가 비밀 경로를 붙입니다. 관리자 스크립트의 상대 주소 `../api/admin/...`은 그대로 비밀 경로 아래로 갑니다. 사이트 헤더의 "관리자 포털" 링크도 비밀 경로(관리자에게만 보임). 감사 로그·보안 체인은 원래 주소(`/admin/...`)를 봅니다.

### 정적 파일, CSP, 운영 프로필
- 로그인하지 않은 방문자의 공개 화면(홈, 게시판 목록·글, 사이트 검색, 약관 등 `/policies/*`)은 ETag(화면 MD5)와 `Cache-Control: private, no-cache`를 붙이고, `If-None-Match`가 같으면 304로 본문 없이 답합니다(`config/VisitorPageEtags`, 보안 필터 안쪽에서 돌아 로그인 여부를 알고, 보안 헤더가 쓰이기 전에 캐시 헤더를 정함). 화면은 늘 새로 만들므로(조회수·권한 그대로) 줄어드는 것은 전송량뿐입니다. 회원 화면은 `no-store` 그대로. 그래서 화면에 요청마다 바뀌는 값을 넣지 않습니다: 바닥글의 현재 시각은 서버가 아니라 `site-ui/common.js`가 서비스 시간대(`data-zone`)로 채웁니다. 압축은 `server.compression`(1KB 넘는 HTML·CSS·JS·JSON·SVG·XML·텍스트 gzip), brotli는 nginx에서(INSTALL 8.4).
- 정적 파일은 내용 해시 주소(`admin-<md5>.css`)로 1년 캐시: 사이트 파일(`/site-ui/**`)은 `public, immutable`(CDN도 보관, 새로 고침에도 다시 묻지 않음), 관리자 파일은 `private`. 화면과 API 응답은 `no-store`. 글의 사진(첨부 미리보기·썸네일 `/files/{id}/image`, 편집기 그림)은 `private, max-age` 30일(브라우저만, 볼 권한은 요청마다 확인하므로 CDN 안 됨, `FileResponses.shown`), 원본·다운로드는 기록하므로 `no-store`. 그래서 꼭 Thymeleaf `th:src`/`th:href`로 참조합니다. 주소 변환(`ResourceUrlEncodingFilter`)은 마지막 부분에 확장자가 있는 링크에만 합니다(`config/StaticAssetLinks`, Spring Boot 필터 대신): 글·게시판 링크마다 jar의 모든 정적 폴더에서 같은 이름의 파일을 찾고 없는 결과는 기억하지 않아, 부하 테스트에서 서버 CPU의 3분의 2를 썼습니다(바꾼 뒤 같은 부하에서 초당 46 → 77요청). `GET /admin/*-ui/**`는 로그인만 확인(요청마다 관리자 확인 없음), `GET /site-ui/**`는 누구나.
- 엄격한 CSP(`script-src 'self'; style-src 'self'`, 편집기 동영상용 `frame-src 'self' https://www.youtube-nocookie.com`): 인라인 `<script>`·`<style>`, `style=""`·`on*=""`, 외부 CDN 없음. 예외는 `/challenge`(Turnstile)만 `https://challenges.cloudflare.com` 허용(`PageContentSecurityPolicy.allowTurnstile`), 애드센스 배너가 게시 중일 때 사이트 화면(아래 "배너"). `TemplateContentSecurityPolicyTest`가 템플릿과 관리자 스크립트를 검사합니다.
- CSS: 관리자는 Tailwind 클래스를 `static/admin/common-ui/admin.css`로(소스: 관리자 템플릿·스크립트·`*Badges.java`), 사이트는 `static/site-ui/site.css`로(소스: 관리자 외 템플릿·`static/site-ui` 스크립트, `tailwind.site.config.js`) 빌드합니다. 사이트 CSS는 `hidden` 속성이 display 클래스를 이기게 하지만, 관리자 화면에서 숨기는 요소에는 display 클래스를 붙이지 않습니다. 클래스를 더하거나 바꾸면 `scripts/build-admin-css.sh`(둘 다 빌드)로 만들고 CSS를 함께 커밋합니다.
- 운영: `SPRING_PROFILES_ACTIVE=prod`(`application-prod.yml`): Secure 세션 쿠키, 내부 프록시의 forwarded 헤더.
- 입력 폼(로그인 화면 제외)의 필수 항목은 라벨 옆 작은 빨간 `*`(화면 낭독기에는 "필수")와 폼 위 "* 표시는 필수 입력 항목입니다."로 표시합니다. 선택 항목은 표시 없음. 도움말은 입력칸 바로 아래, 오류는 그 아래.
- 아직 없는 기능은 링크 없이 "준비 중"으로 표시합니다(깨진 링크를 두지 않음).

### 시각 (Time zone)
- 화면에 보이는 시각(`yyyy-MM-dd HH:mm:ss`)은 서버가 아니라 서비스 시간대(설정 `site.time_zone`, 기본 `Asia/Seoul`, 저장 때 올바른 ID — `Asia/Seoul`, `UTC`, `+09:00` 등 — 만 허용, 60초 캐시이고 저장하면 바로 반영) 기준이며 `DisplayTime` 빈으로 형식을 만듭니다.
- DB 시각은 저장 시간대(`JAVABOARD_STORAGE_TIME_ZONE`, 속성 `javaboard.storage.time-zone`, 기본 `Asia/Seoul`, 잘못된 ID면 기동 실패)의 벽시계 시각입니다. `StorageTimeZone`이 Hibernate `hibernate.jdbc.time_zone`을 정하고 `Instant`를 일반 `TIMESTAMP`로 넣습니다. 행이 있는 DB에서 바꾸려면 기존 시각을 먼저 변환해야 합니다.
- 서버 시간대로 시각을 기록하지 않습니다(서버가 미국, 서비스가 한국일 수 있음). 시각은 `Instant.now()`, 날짜는 `LocalDate.now(storageTimeZone.zone())`. 인자 없는 `LocalDate.now()`·`LocalDateTime.now()`, `ZoneId.systemDefault()`, `new Date()`, `Calendar.getInstance()`, SQL `CURRENT_TIMESTAMP`·`CURRENT_DATE`는 쓰지 않습니다(`ServerTimeZoneUsageTest`가 `src/main/java`를 검사).
- 푸터에는 서비스 시간대와 그 시간대의 현재 시각(브라우저가 채움, 매초 갱신)·저작권 연도만 보입니다. 서버 이름·버전은 보이지 않습니다.

### 페이지 언어와 네트워크
- 전체 페이지 템플릿은 설정 `site.language`(기본 `ko`, BCP 47 태그만 표준 표기로 저장, 60초 캐시이고 저장하면 바로 반영)를 `<html lang="ko" th:lang="${@siteLanguage.tag()}">`로 넣습니다(`TemplateLanguageTest`). 관리자 화면은 `admin/layout.html`이 넣습니다.
- 서버는 IPv4 전용입니다(`JavaboardApplication.main`이 기동 전에 `java.net.preferIPv4Stack=true`), 감사 로그 IP가 IPv4로 남습니다. 협의 없이 바꾸지 않습니다.
- 접속 IP는 서버가 받은 주소(`getRemoteAddr`) 그대로입니다. 운영 프로필은 내부망 프록시가 보낸 `X-Forwarded-For`만 믿어 실제 접속 주소를 씁니다(`forward-headers-strategy: native`).

### 감사 로그 (Audit Logging)
- 목적별 네 테이블(V11)이고, `AuditAction.kind()`(`AuditLogKind`)로 고릅니다. `AuditRecorder`는 다른 메서드로 넘어온 작업을 거부합니다.
  - `admin_audit_logs`: 관리자 변경(`recordAdminAction`)
  - `member_audit_logs`: 회원 본인 계정 작업(가입·정보 수정·탈퇴·아이디 변경·SNS 연결, `recordMemberAction`)
  - `board_audit_logs`: 글·댓글(`board_id` 포함, `recordBoardAction`)
  - `security_audit_logs`: 로그인 성공과 거부된 요청(`path`, `success`)
- 감사 로그 목록은 행만 읽고 계정은 쪽 전체의 아이디만 한 쿼리로 읽습니다(`AuditLogReader.named`, `UserRepository.findUsernames`; 회원 행 전체를 함께 읽지 않음).
- 관리자 화면 쿼리(`AdminPageQueriesTest`): 사이트 설정 화면은 설정을 한 번에 읽어 그룹별로 나누고(그룹마다 한 번 읽지 않음), 약관·방침 문서는 본문·사용 여부를 한 쿼리로, 포인트·인기글·신고·검색 통계·게시판 감사 로그의 게시판 이름은 메모리의 게시판 목록(`BoardDirectory.all`, `labels`)에서, 인기글·신고 목록은 글 본문을 읽지 않고(`ArticleSummary`, 남아 있는지는 id만 `findExistingIds`·`findLiveIds`), 대시보드의 24시간 로그인 성공·실패 수는 한 쿼리(`countBySuccessSince`)로 읽습니다.
- 엔티티는 `AuditLogEntry`/`AuditOrigin`을 공유하고, 테이블마다 읽기 클래스(`AuditLogReader` 하위, 전체 건수 30초 캐시 `javaboard.admin.audit-total-cache-ttl` — 페이지 번호와 대시보드 수는 최대 30초 늦을 수 있고 행 자체는 늘 최신)와 관리자 화면·메뉴가 있습니다(`/admin/audit-logs`, `/admin/member-audit-logs`, `/admin/board-audit-logs`, `/admin/security-logs`; 템플릿 하나 `AuditLogScreen`, 메뉴마다 컨트롤러).
- 감사 로그 화면 필터(`AuditLogFilter`, `?q=&from=&to=&outcome=`): 단어마다 아이디·IP·작업 이름·(관리자·보안 로그) 주소 중 하나에 들어 있는 행(`TextMatch.everyWord`), 서비스 시간대의 날짜(양 끝 포함, 한쪽만도 됨, 앞뒤가 바뀌면 바로잡음), 보안 로그는 성공만·실패만, `action`(작업 이름 하나와 같음; 선택 칸은 `AuditLogScreen.actions()` = 그 표 종류의 `AuditAction`, 배지는 `filter.withAction` 링크), `hours`(지금부터 최근 N시간, 1~720, 폼에 숨은 칸과 "최근 N시간" 표시). 거른 화면은 건수를 매번 셉니다(캐시 없음). 게시판 감사 로그는 작업 아래에 `그룹 › 게시판 · ARTICLE #12`를 보여 줍니다(`BoardAdminService.labels()`, 페이지마다 한 번, 지운 게시판은 `게시판 #3`).
- 줄마다 "더보기"(`<details class="audit-more">`, `admin/audit-logs-ui/audit-logs.js`): 펼칠 때 `GET /api/admin/<메뉴>/{id}/details`(각 감사 로그 컨트롤러, 그 메뉴의 READ)로 `AuditLogReader.details` — `[{label, value}]`, 관리자 감사 로그는 HTTP 방식·대상, 그다음 User-Agent·상세(비면 `—`). 목록 HTML에는 넣지 않습니다. 내용은 그 행 다음의 숨은 행 `tr.audit-more-row`(작업 구분~실행 일시를 합친 칸)에 보여 원래 행 너비·높이가 바뀌지 않고(내용은 `w-0 min-w-full` 상자 안이라 긴 User-Agent는 줄바꿈되고 표의 열 폭 계산에 들어가지 않음), 펼치면 "접기". Referer·쿼리 문자열은 저장하지 않습니다(사용자 결정).
- 작업 이름·주소·대상 종류는 `AuditAction` 상수이고, 새 작업마다 상수(종류 포함)와 `AuditActionBadges` 색을 더합니다. 역할 이름과 `@PreAuthorize` 식은 `AdminRoles`, 회원 상태 값은 `MemberStatus`.
- 관리자 변경, 회원 본인 작업(`MEMBER_REGISTER`, `MEMBER_UPDATE`, `MEMBER_WITHDRAW`, `MEMBER_USERNAME_CHANGE`, `MEMBER_SOCIAL_REGISTER`/`LINK`/`UNLINK` 상세 `provider=<id>`), 글·댓글(`ARTICLE_*`, `COMMENT_*`)은 업무와 같은 트랜잭션(`MANDATORY`)에 기록해 함께 롤백됩니다.
- 인증·인가 실패와 로그인 성공(`LOGIN_SUCCESS` 회원, `ADMIN_LOGIN_SUCCESS` 관리자, `SOCIAL_LOGIN_SUCCESS` SNS — 계정·IP·User-Agent)은 별도 트랜잭션(`REQUIRES_NEW`)이고, 기록 실패가 로그인을 막지 않습니다. HTTP Basic 요청은 기록하지 않습니다.
- 로그인 실패(`LOGIN_FAILURE`)는 시도한 아이디의 계정이 있으면 그 계정(`user_id`)을 함께 남깁니다(폼은 입력한 아이디를 `UserRepository.findIdByUsername`으로 찾음 — 저장할 때만 조회, 앱·본인 확인·SNS 연결 확인·OTP는 아는 계정). 없는 아이디와 다른 실패는 계정 없음. 회원은 마이페이지 "최근 로그인 기록"에서 봅니다.
- 보안 실패(`LOGIN_FAILURE`, `ACCESS_DENIED`)는 IP마다 1분에 30건까지만 저장하고, 넘으면 애플리케이션 로그에 한 번 경고합니다(`javaboard.security.audit.max-failures-per-ip-per-minute`).
- 비밀번호, 자격 증명, 토큰, 요청 본문, 쿼리 문자열, 설정 값, 개인정보는 기록하지 않습니다.
- 보관 기간(`service/partition/LogRetention`, 그룹 "로그 보관", 개월): 설정 `log.admin_retention_months`(`admin_audit_logs`, 기본 36, 12~120 — 접속기록 법정 하한 1년), `log.access_retention_months`(`security_audit_logs`, 기본 12, 3~120 — 마이페이지 최근 로그인 90일보다 짧지 않게), `log.audit_retention_months`(`member_audit_logs`·`board_audit_logs`, 기본 12, 1~120), `log.search_retention_months`(`search_logs`, 기본 12, 1~120), `log.download_retention_months`(`attachment_downloads`, 기본 12, 1~120). 예전 일 단위 설정 `search.log_retention_days`·`attachment.download_log_retention_days`와 6시간마다 행 단위 삭제는 없앴습니다(남은 설정 행은 쓰이지 않음). 매월 15일 04:30(저장 시간대, `javaboard.log.retention-cron`)에 달 전체가 기간보다 오래된 월 파티션만(`month < 이번 달 - N개월`) 파티션마다 별도 트랜잭션으로 `MonthlyPartitions.drop`(DETACH 뒤 DROP). 행 단위 DELETE는 하지 않습니다(성능, 사용자 결정). `PartitionDropGuard` 거부는 남기고, 지운 파티션·실패는 애플리케이션 로그에 남깁니다(관리자 행위가 아니라 감사 로그에는 없음). 파티션이 없는 DB(H2·MariaDB)는 지우지 않습니다.
- 구성: 감사 로그(`domain/audit`, `repository/audit`, `service/audit`, `controller/admin/audit`): 목적별 4개 테이블(관리자·회원·게시판·보안, `AuditLogKind`)마다 엔티티(공통 `AuditLogEntry`)·리포지토리(공통 `AuditLogRepository`)·조회(`AuditLogReader` 하위 클래스)·관리자 화면 컨트롤러(`@AdminMenu` 메뉴별, 공통 `AuditLogScreen` + `admin/audit-logs.html`). 기록은 `AuditRecorder` 하나가 작업 상수의 `kind()`를 확인하고 해당 테이블에 씀

### 오류 기록 (Error records)
- V47 `error_logs`·`not_found_logs`, PostgreSQL은 V48(`db/vendor/postgresql`)이 둘 다 월별 파티션으로(`error_logs`는 `created_at`, `not_found_logs`는 `month_start`). 지난 달은 "DB 파티션"에서 통째로 지웁니다(자동 삭제·보관 기간 설정 없음). H2·MariaDB에는 파티션이 없습니다.
- 서버 오류(500): `RestExceptionHandler`(범위 없는 `@RestControllerAdvice`라 화면·API 모두)가 잡은 예외와, 컨트롤러 밖(필터, 화면 템플릿을 쓰는 중)에서 난 예외(`UncaughtErrorFilter`, 모든 요청의 첫 필터)를 `ServerErrorLog`가 기록합니다. 애플리케이션 로그에는 `서버 오류 500: <메서드> <경로> user=<회원 id> ip=<주소>`와 스택 트레이스, DB에는 메서드·경로(쿼리 문자열 없음, 300자)·회원·IP·User-Agent·예외 종류·메시지(1,000자)·스택 트레이스(20,000자).
  - 한 요청은 한 번만, 1분에 `javaboard.error-log.max-per-minute`(60)건까지만 DB에 둡니다(넘으면 애플리케이션 로그만). 브라우저가 응답 중에 떠난 것(`DisconnectedClientHelper`)은 오류가 아닙니다.
  - 저장은 별도 트랜잭션(`ServerErrorWriter`, `REQUIRES_NEW`)이고 실패해도 응답은 그대로입니다. 완전 삭제된 회원은 `user_id`만 비웁니다(`ServerErrorMemberCleaner`).
- 401·403은 보안 로그(`security_audit_logs`)에 이미 있어 다시 남기지 않습니다(사용자 결정). 400·409 같은 입력 오류는 남기지 않습니다.
- 없는 주소(404): 컨트롤러도 파일도 없는 주소만 셉니다. 없는 글·게시판처럼 주소는 있는데 내용이 없는 404는 세지 않습니다.
  - 로그인한 사람은 `NoResourceFoundException`에서(`RestExceptionHandler.handleNoResourceFoundException`), 로그인하지 않은 사람은 `security/UnknownAddresses` 필터(세 보안 체인의 인가 필터 바로 앞)에서 셉니다.
  - `UnknownAddresses`: 체인이 이미 거부한 요청이고 그 주소에 컨트롤러 매핑이 없으면 "먼저 로그인"(로그인 화면·401) 대신 404를 줍니다(사용자 결정; 전에는 비회원의 없는 주소가 모두 로그인 화면으로 가서 크롤러가 드러나지 않았음). 거부된 요청에만 작동해 아무것도 열지 않고, 있는 화면은 지금처럼 로그인으로 보냅니다. 파일은 찾아보지 않아 거부된 파일 요청은 있든 없든 404입니다.
  - `NotFoundCounter`가 IP·달(저장 시간대)마다 횟수·마지막 경로·User-Agent·처음·마지막 시각을 메모리에 모았다가 `javaboard.not-found.flush-interval`(60초)마다와 정상 종료 때 `UpdateOrInsert`로 더합니다(IP·달마다 한 행, `uq_not_found_logs_ip_month`). 두 번 쓰기 사이 IP가 10,000개를 넘으면 새 IP는 세지 않습니다. 화면 수는 최대 1분 늦습니다.
- 관리자 "오류 기록"(`/admin/error-logs`, 메뉴 `error-logs`, 그룹 감사 기록): "서버 오류 (500)"(최신순, 목록은 스택 트레이스를 빼고 요약 칸만 읽고(`ServerErrorRepository.findSummaries`), 스택 트레이스는 펼칠 때 `GET /api/admin/error-logs/{id}/stack-trace`(`ErrorLogApiController`, 없는 기록 404)로 한 건만 읽음)와 "없는 주소 (404)"(`?view=not-found&month=yyyy-MM`, 횟수 많은 순, 지금 IP 차단에 걸리면 "차단됨"), 401·403은 보안 로그 링크.
  - "차단"은 그 IP 하나를 IP 차단에 등록합니다(`POST /api/admin/ip-blocks`, 사유 "없는 주소(404) 반복", 기한 없음; IP 차단 메뉴의 관리 권한이 필요하고 감사 `IP_BLOCK_CREATE`). 자동 차단은 없습니다(사용자 결정).
- 구성: `domain|repository|dto/errorlog`, `service/errorlog`(`ServerErrorLog`, `ServerErrorWriter`, `NotFoundCounter`, `RequestOrigin`, `ErrorLogQueryService`, `ServerErrorMemberCleaner`), `security/UnknownAddresses`, `security/UncaughtErrorFilter`, 관리자 `controller/admin/errorlog`(화면 `ErrorLogPageAdminController`, API `ErrorLogApiController`), `admin/error-logs.html`, `admin/error-logs-ui/error-logs.js`.

---

## 2. 회원

### 계정과 가입 (Sign-up)
- `users`가 계정 상태(`status`: `ACTIVE` 정상, `BLOCKED` 관리자 차단·로그인 불가, `WITHDRAWN` 탈퇴), 탈퇴 일시, 로그인 실패·잠금, OTP 칸을 가집니다. 프로필·이메일 인증·동의·SNS 연동은 `user_profiles`, `email_verifications`, `user_consents`, `user_oauth_accounts`로 나뉩니다.
- `/register`: 아이디·비밀번호(확인 포함)·닉네임·이메일 필수. 아이디·이메일은 소문자로, 비밀번호는 BCrypt. 비밀번호 규칙은 공백 없이 8~72자, 영문·숫자·특수문자 각 1자 이상(관리자·회원 공통). 가입하면 `ACTIVE`이고 로그인 화면으로 갑니다.
- 중복: 아이디·이메일·닉네임은 탈퇴 회원 것도 다시 못 씁니다. 아이디나 이메일이 쓰이고 있으면 어느 쪽인지 밝히지 않고 폼 위에 "이미 등록된 회원 정보(아이디 또는 이메일)가 포함되어 있거나, 입력 정보가 유효하지 않습니다."(409, `AccountService.requireNewSignup`, `SIGNUP_TAKEN`; 둘 다 찾아보고 비밀번호도 해시한 뒤 거부해 응답 시간이 가입과 같음). 닉네임은 글에 공개되므로 닉네임 칸에 "이미 사용 중인 닉네임". 관리자의 회원 등록과 정보 수정은 칸별로 안내합니다.
- 제출 제한: 같은 IP의 가입 제출은 설정 `member.signup_limits`(그룹 회원, 한 줄에 "기간 개수" `RateRule`, 기본 `1분 3`·`1시간 10`, 비우면 없음, `security/SignupLimit`)까지. 틀린 제출도 세고 서버 메모리에 서버마다 셉니다. 테스트는 제한 없이 시작합니다(`javaboard.member.default-signup-limits=false`).
- 가입 회원그룹: 관리자가 코드 `INDIVIDUAL` 그룹을 만들어 두고 활성일 때만 넣습니다. 없거나 비활성이면 그룹 없이 가입(가입이 그룹을 만들지 않음).
- 감사: `MEMBER_REGISTER`(비밀번호는 남기지 않음).

### 가입 동의와 약관 문서 (Sign-up consent, Policy pages)
- 문서(`PolicyDocuments`, 동의 방식 `PolicyConsent`): 이용약관 `terms`(REQUIRED), 개인정보처리방침 `privacy`·이메일무단수집거부 `email_refusal`(NONE, 공개 문서; `email_refusal`은 새 사이트가 흔히 쓰는 거부 문구로 시작 — `PolicyDocument.initialText`), 개인정보 수집·이용 동의 `collection`(REQUIRED), 마케팅 정보 수신 동의 `marketing`·개인정보 제3자 제공 동의 `third_party`(OPTIONAL, 설정 `policy.<id>.enabled`가 켜져 있을 때만 — 기본 끔, 화면의 "사용" 체크 `PUT /api/admin/policies/{id}/enabled`, 다른 문서는 400), 상담 문의 개인정보 수집·이용 동의 `inquiry`(FORM: 상담 문의 폼에서 동의, 가입 때 아님).
- 본문은 설정 `policy.<id>`의 일반 텍스트(30,000자 이하, 현재 본문만, 이전 버전·시행일은 보관하지 않음). `/admin/policies`에서 고치고(`PUT /api/admin/policies/{id}`, 둘 다 `SITE_SETTING_UPDATE`), `/policies/{id}`에서 누구나 봅니다(줄바꿈 그대로, HTML은 글자로, 최종 수정 날짜 `yyyy-MM-dd`, 비어 있으면 "아직 등록되지 않았습니다"). 처음 쓸 본문의 견본은 `docs/policies/`(문서마다 파일 하나, 코드가 읽지 않음). 푸터의 약관 링크는 코드에 고정하지 않고 관리자 설정 `footer.links`의 줄입니다(처음 값 `FooterExtras.DEFAULT_LINKS`: 이용약관, `**개인정보처리방침**`, 이메일무단수집거부; 예전 사이트는 V66 Java 마이그레이션이 이 줄들을 기존 링크 앞에 넣음, 이미 "무단수집" 링크가 있으면 그 줄은 뺌). 푸터 링크는 `service/footer`의 `FooterLinkSource` 빈들이 내고(`SiteFooter`, 템플릿 `@siteFooter.links()`, `order` 순), 새 링크는 빈 하나를 더하면 붙습니다(예: 포인트 정책). 관리자가 사이트 설정 "사이트" 그룹에서 바닥글을 채울 수도 있습니다(`FooterExtras`, 설정마다 한 줄에 하나): `footer.links`(바닥글 링크 전부 `이름 | 링크`, 링크는 `/`로 시작하거나 http(s) 주소; `**이름**`은 굵게(`FooterLink.emphasized`), 빈 줄은 다음 줄로(`FooterLink.newRow`, 빈 줄 여러 개는 하나로); 포인트 정책 링크는 그 뒤), `footer.top`(링크 위 맨 윗줄 항목, `이름 | 링크`면 링크·아니면 글자, 예: 처음 오시는 분을 위한 안내 글, 공지 게시판, 제휴 문의), `footer.text`(아래 글자 줄, 예: 회사 정보). 메모리에 두고 다시 읽으므로 화면마다 쿼리가 늘지 않습니다.
- `/register`와 `/register/social`은 이용약관·수집·이용 동의가 필수입니다(`PolicyConsentForm`: `agreeTerms`/`agreeCollection` `@AssertTrue`, 필드 이름 `agree<Id>`; 체크하지 않으면 그 항목 옆에 오류, 계정을 만들지 않음). 개인정보처리방침은 동의 대상이 아니라 "회원 정보는 개인정보처리방침에 따라 처리됩니다."와 "보기"로 안내만 합니다. 사용 중인 선택 항목은 골라도 안 골라도 가입됩니다(`optionalConsents`).
- 화면: 조각 `fragments/form :: policyConsent`(항목 `consentItem`/`optionalConsent`, "보기"는 같은 본문을 대화상자로 — `policyView`가 `fragments/policy :: document`를 보여 주고 닫기·Esc·바깥 누르기로 닫음, 스크립트가 없으면 `/policies/{id}`로 이동; 선택 항목까지 체크하는 "전체 동의"는 서버로 보내지 않는 도우미, `site-ui/consent.js`).
- 저장(`MemberConsentService.recordSignup`): 이용약관은 `users.terms_agreed_at`(`User.agreeToTerms`), 수집·이용과 체크한 선택 항목은 `user_consents` 행(`consent_type` = 문서 id, 동의 여부·시각). `users.privacy_agreed_at`은 더 이상 쓰지 않습니다(이전 가입 회원 기록으로만 남음). 관리자가 등록한 회원은 비어 있습니다.
- 회원은 `/my/profile/edit` "선택 동의"에서 비밀번호 없이 사용 중인 선택 항목을 바꿉니다(`POST /my/consents`; 철회하면 `agreed=false`, 시각 비움; 사용 중지된 항목은 그대로). 바뀐 것만 `MEMBER_CONSENT_UPDATE`(예: `marketing=agreed, third_party=withdrawn`).
- 약관이 바뀌어도 기존 회원에게 다시 동의를 받지 않습니다(아직 없음).

### SNS 로그인 (SNS sign-in)
- 네이버·카카오·구글·애플(Spring Security OAuth2 Client). SNS마다 `security/social`의 `SocialProvider` 빈 하나, 키는 `JAVABOARD_OAUTH_*`. 키가 있고 설정 `social.<id>.enabled`(`SocialLoginSettings`, 기본 켬)가 켜진 SNS만 로그인·가입 화면에 버튼이 나옵니다(사이드바 로그인 카드에는 "로그인" 버튼만). 꺼진 SNS로는 로그인·가입·연동을 시작할 수 없고(이미 연동된 것은 해제만), 그 SNS로만 로그인하던 회원은 다시 켤 때까지 로그인할 수 없습니다.
- 돌아오면(`SocialLoginHandler`): ① 연동된 계정이면 폼 로그인처럼 로그인(`SessionSignIn`, `SOCIAL_LOGIN_SUCCESS`, 마지막 로그인 갱신) ② 같은 이메일의 계정이 있으면 `/login/social/link`에서 그 계정 비밀번호를 확인한 뒤 연동(이메일만 같다고 자동 연동하지 않음, 폼 로그인과 같은 시도 제한·`LOGIN_FAILURE`) ③ 처음이면 늘 `/register/social`에서 SNS가 준 닉네임·이메일(없거나 쓰이고 있으면 빈칸)을 확인하고 약관에 동의해야 가입. 대기 중인 SNS 정보는 세션에 10분.
- SNS 가입 회원: `ACTIVE`, 가입 그룹 소속, 비밀번호 없음(`users.password_hash` NULL), 아이디는 `<SNS>_` + 영문 소문자·숫자 8자로 자동 생성하고 한 번 바꿀 수 있음(`username_generated`, `MEMBER_USERNAME_CHANGE`). 비밀번호가 없으면 아이디 로그인이 안 되고, 마이페이지에서 비밀번호를 정하면 됩니다.
- 본인 재확인(`service/member/reauth/ReauthService`): 비밀번호 없는 계정이 이메일을 바꾸거나 비밀번호를 처음 정하거나 탈퇴할 때(닉네임만은 필요 없음) 탈취된 로그인만으로는 안 되게 다시 확인합니다. ① 연동된(켜진) SNS로 다시 로그인 — 웹 `POST /my/reauth/sns/{provider}`(`SocialSession.requestReauth` → `SocialLoginHandler`가 그 회원에게 연동된 SNS 계정인지 보고 회원 로그인으로 되돌림, 아니면 `?reauthError=mismatch`) ② SNS를 쓸 수 없으면 **인증된 이메일**로 8자 확인 코드(`EmailTokens.issueCode`, `email_verifications` 목적 `REAUTH`, 10분·한 번·1분에 한 통, 대소문자·하이픈 무시) — 웹 `POST /my/reauth/email`, `/my/reauth/email/confirm` ③ 둘 다 없으면 "관리자에게 문의" 안내. 확인은 웹에서는 그 브라우저 세션에 10분(`security/ReauthSession`), 앱에서는 한 번 쓰는 티켓(`app_sign_in_codes` 종류 `reauth`, 10분). 서비스는 `ReauthProof`로 확인 여부만 묻습니다(`MemberSelfService.updateProfile`·`withdraw`, 없으면 400 `ReauthService.REQUIRED`). 예전의 "아이디 다시 입력" 확인은 없앴습니다.
- 관리자 계정은 SNS로 로그인·연동할 수 없고, 차단·탈퇴 회원도 안 됩니다(`/login?error=social-unavailable`). 탈퇴해도 연동 정보는 완전 삭제 전까지 남아 같은 SNS 계정으로 재가입할 수 없습니다. SNS 계정 하나는 회원 하나에만, 회원은 SNS마다 하나만. 액세스 토큰은 저장하지 않습니다.
- 마이페이지 연동: 연동하기는 SNS 로그인을 거쳐 지금 회원에 연결(폼 POST는 SNS로 리다이렉트하지 않고 같은 사이트 화면 `social/continue.html`을 보낸 뒤 `follow-link.js`가 링크를 따라감 — CSP `form-action 'self'`가 리다이렉트 끝 주소까지 막기 때문, `security/social/SocialStart`; 본인 재확인 "네이버로 확인"도 같음), 해제는 다른 로그인 방법(비밀번호나 다른 SNS)이 남을 때만. 감사 `MEMBER_SOCIAL_REGISTER`/`LINK`/`UNLINK`(`provider=<SNS>`).
- 테스트는 `support/FakeSocialServer`, 개발은 `./gradlew bootRunFakeSns`(가짜 네 SNS, 127.0.0.1:8089).
- 구성: SNS 로그인(OAuth2 Client): `com.javaboard.security.social` — SNS마다 `SocialProvider` 구현 빈(`NaverProvider` 등, `ConfiguredSocialProvider` 상속)을 추가하면 `SocialProviders`(ClientRegistrationRepository)가 키가 설정되고 관리자 설정 `social.<id>.enabled`가 켜진 것만 연결(설정 정의·값 읽기는 `SocialLoginSettings`, SNS마다 자동 생성). 돌아온 뒤 처리는 `SocialLoginHandler`, 애플의 cross-site POST 콜백은 `FormPostCallbackBridge`가 GET으로 바꿈. 회원 쪽 처리는 `service.member`의 `MemberSocialService`(가입·연동·해제), `SocialLinkConfirmService`(같은 이메일 계정 비밀번호 확인 연동), `SocialAccountQueryService`(마이페이지 목록)

### 아이디·비밀번호 찾기 (Account recovery)
- 새 테이블 없음: `email_verifications` 행(목적 `FIND_USERNAME`/`PASSWORD_RESET`). `service/member/recovery`, `AccountRecoveryController`, 템플릿 `find-id.html`, `find-password.html`, `reset-password.html`, `fragments/recovery`.
- 메일(SMTP, 아래 "메일 설정")이 준비되고 **가입 이메일 인증**(`member.email_verification`)이 켜져야 열립니다(`AccountRecoveryService.available`). 그 전에는 화면이 404이고 사이드바에 "아이디·비밀번호 찾기 (준비 중)". 열리면 사이드바와 로그인 화면이 `/find-id`를 링크합니다.
- 찾기 메일은 **인증한 이메일**(`user_profiles.email_verified`)로만 보내고, 재설정 링크도 쓸 때 그 주소가 아직 프로필 주소이고 인증 상태인지 다시 봅니다(`AccountRecoveryService.recoversWith`). 잘못 쓴 주소·남의 주소로 계정을 가져가지 못하게 하려는 것입니다. 미인증이면 화면은 똑같이 "보냈다"이고 메일만 안 갑니다.
- `/find-id`(이메일)는 아이디를, `/find-password`(같은 계정의 아이디+이메일)는 재설정 링크를 그 이메일로 보냅니다. 활동 중인 회원에게만(관리자·차단·탈퇴 제외), 화면은 무엇을 넣어도 "보냈다"이고 메일은 백그라운드로 보내 응답 시간도 같습니다. 계정마다 종류별로 1분에 한 통.
- 링크 `/reset-password?token=`(무작위 32바이트, SHA-256만 저장, `Referrer-Policy: no-referrer`, `noindex`): 1시간(`AccountRecoveryService.RESET_LINK_LIFETIME`) 동안 한 번, 가장 최근 것만, 그 계정이 아직 같은 이메일의 회원일 때만.
- 새 비밀번호(`PasswordResetService`)를 정하면 다른 세션이 끊기고 로그인 잠금이 풀리며 `MEMBER_PASSWORD_RESET`을 기록하고 `/login?reset`으로 갑니다. Turnstile 위치 `FIND_ACCOUNT`가 두 화면을 확인합니다.

### 메일 설정 (Mail settings)
- `/admin/mail`(메뉴 `mail`, 그룹 사이트, SMTP 주소가 서버의 접속 대상을 정하므로 슈퍼 관리자만; `controller/admin/mail`, `MailAdminService`, `admin/mail.html`, `admin/mail-ui/mail.js`).
- 설정(`MailSettings`, 그룹 메일): `mail.host`, `mail.port`(0 = 환경변수), `mail.username`, `mail.security`(STARTTLS·SSL·NONE), `mail.from`, `mail.site_url`. 비운 값은 환경변수(`JAVABOARD_MAIL_*`, `JAVABOARD_SITE_URL`, 화면에 자리 표시로 보임). 비밀번호는 환경변수(`JAVABOARD_MAIL_PASSWORD`)에만 두고 화면은 있는지만 보여 줍니다. 주소·올바른 보낸 사람·사이트 주소가 있으면 메일이 켜집니다. 링크는 요청의 Host가 아니라 사이트 주소로 만듭니다.
- API: `PUT /api/admin/mail/server`(칸별 오류), `POST /api/admin/mail/test`(서버 응답을 기다려 실패면 400에 서버 문구, 10초에 한 번, 감사 `MAIL_TEST`), `PUT /api/admin/mail/verification`. 설정 저장은 `SITE_SETTING_UPDATE`.
- `service/mail`의 `MailService.send`는 메일을 DB 보낼 함(V59 `outbox_jobs`, `service/outbox/OutboxQueue`)에 호출한 트랜잭션 안에서 넣고, 커밋 뒤 백그라운드 스레드 하나가 `MailOutboxHandler`로 보냅니다(롤백되면 보내지 않음, 요청은 기다리지 않음). 실패하면 1·2·4·8분 뒤 다시, 5번 실패하면 버림. 서버가 꺼졌다 켜져도 예약 작업(`javaboard.outbox.interval` 30초)이 남은 것을 보냅니다. 보낼 동안 메일 주소·본문(인증 코드·재설정 링크 포함)이 표에 있고 보내면 바로 지웁니다. 관리자 테스트 메일(`sendNow`)만 바로 보내고 기다립니다. 실제 전송은 `MailTransport` 빈(`SmtpMailTransport`, 서버마다 보내는 객체 하나를 재사용; 테스트는 `support/RecordingMail`).
- 하루 전체 한도 `mail.daily_limit`(기본 500, 0 = 없음)는 인증·찾기 메일을 함께 셉니다(`EmailTokens`, `email_verifications`로 세고 행은 만료 뒤 하루 보관).

### 가입 이메일 인증 (Email verification)
- `service/member/verification`, 새 테이블 없음: `email_verifications` 행, 목적 `SIGNUP`(레벨 2로 올림) 또는 `EMAIL`(인증만).
- 설정 `member.email_verification`(기본 끔, 켜려면 메일 필요), 링크 유효 `member.email_verification_hours`(1~168, 기본 24), 메일 양식 `mail.verification_subject`/`mail.verification_body`(일반 텍스트, 자리 표시는 {사이트이름}, {인증링크}(필수), {유효시간}만; 회원이 입력한 것은 메일에 넣지 않아 가입으로 스팸을 보낼 수 없음).
- 켜져 있고 메일이 되면: 새 회원(폼·SNS, `MemberRegisteredEvent`)은 레벨 2에서 1로 내려가고 `SIGNUP` 링크를 받습니다. 내 정보에서 이메일을 바꾼 회원(`MemberEmailChangedEvent`)도 레벨 2면 1로 내려가고, 다른 레벨이면 인증만 하는 `EMAIL` 링크를 받습니다(관리자가 레벨 1로 둔 회원은 스스로 올릴 수 없음). 가입 뒤 `/login?registered&verify`가 메일을 열라고 안내합니다.
- `GET /verify-email?token=`(누구나, `noindex`, `no-referrer`)은 "인증하기" 버튼만 보여 주고, `POST /verify-email`이 인증합니다(`user_profiles.email_verified`/`email_verified_at`, `SIGNUP` 링크의 레벨 1 회원을 2로, `MEMBER_EMAIL_VERIFY`, 올렸으면 `level=2`). 메일 검사기가 링크를 열어도 인증되지 않습니다.
- 링크: 무작위 32바이트, SHA-256 저장, 한 번, 가장 최근 것만, 이메일이 아직 그 회원 것이고 활동 중일 때만.
- 내 정보에 "이메일 인증 전입니다."와 "인증 메일 다시 보내기"(`POST /my/email-verification`, 1분에 한 번, 회원마다 하루 5통 — 새 이메일의 메일은 바로 가지만 셈). 인증하지 않은 회원을 지우지 않습니다.

### 로그인 시도 제한과 세션 (Sign-in attempt limits)
- 폼 로그인, HTTP Basic, SNS 연동 비밀번호 확인에 똑같이 적용합니다(`LoginAttemptLimiter`). 설정 `login.*`(`LoginLimitSettings`, 일반 설정 화면, 바로 적용, `SITE_SETTING_UPDATE`; 새 DB는 `javaboard.security.login.default-*`에서 시작, 테스트는 높임). "실패를 세는 시간" `login.failure_window_minutes`(기본 15분) 안에서 세 가지로 셉니다.
  - IP+아이디(`login.max_failures_per_account_ip`, 기본 5회): 그 IP에서 그 아이디만 막음 — 공격자가 남의 계정을 잠가도 본인은 다른 곳에서 로그인 가능(메모리)
  - IP(`login.max_failures_per_ip`, 기본 20회): 그 IP의 모든 로그인(메모리)
  - 계정(`login.max_failures_per_account`, 기본 30회, 여러 IP의 분산 공격): `users.failed_login_count`/`login_failed_since`(V19)/`locked_until`(`AccountLockService`, DB라 재시작·여러 서버에서도 유지)
- 차단 시간 `login.lock_minutes`(기본 15분), 24시간 안에 같은 대상이 다시 막히면 두 배씩 최대 24시간(`LoginLimits`). 막힌 동안은 맞는 비밀번호도 `SignInLockedException`으로 거부하고 `LOGIN_FAILURE`(`ACCOUNT_LOCKED`). 화면은 "로그인 오류가 과도하게 발생하여 N분 동안 로그인이 차단되었습니다. 잠시 후 다시 시도하세요."(`?error=locked&minutes=N`, `LockPeriod`, `fragments/form :: loginLocked`). 성공하면 그 IP+아이디와 계정의 실패 수를 지웁니다.
- 성공한 로그인(주로 HTTP Basic)은 5분 동안 기억해 같은 아이디·비밀번호면 BCrypt를 건너뜁니다. 비밀번호는 저장하지 않고(HMAC 키), 쓸 때마다 계정이 `ACTIVE`이고 비밀번호가 그대로인지 확인합니다(`javaboard.security.login.success-cache-ttl`).
- 세션: 로그인 때 비밀번호 해시의 SHA-256 지문을 세션에 두고 요청마다 DB와 비교해, 비밀번호가 바뀌면 그 계정의 다른 세션은 다음 요청에서 끊깁니다(본인이 바꾼 화면의 세션만 유지). 지문을 저장하지 못하면 로그인 실패로, 지문 없는 세션은 끊습니다. 계정이 `ACTIVE`가 아니게 되어도(차단·탈퇴) 다음 요청에서 끊깁니다(관리자·회원 공통).
- 마지막 로그인(`users.last_login_at`/`last_login_ip`)은 폼·SNS 로그인 성공 때만 바뀝니다(HTTP Basic은 아님, 기록 실패가 로그인을 막지 않음, `updated_at`은 그대로). 전체 이력은 감사 로그가 맡습니다.
- 구성: 로그인 실패 차단(`security/LoginAttemptLimiter`): 비밀번호 확인 앞의 `ThrottledAuthenticationProvider`와 SNS 연동 비밀번호 확인(`SocialLinkConfirmService`)이 같이 씀. 기준은 사이트 설정 `login.*`(`LoginLimitSettings` → `LoginLimits`, 차단 시간 두 배 계산 포함), IP·아이디별과 IP별은 메모리(`FailureLock`, `WindowedCounter`), 계정별은 DB(`service/member/AccountLockService`, V19 `users.login_failed_since`). 차단되면 `SignInLockedException` → 로그인 화면 `?error=locked&minutes=N` → `LockPeriod.message`

### 관리자 OTP (Administrator OTP)
- `security/otp`. 관리자 로그인 2단계: 비밀번호 다음에 인증 앱의 6자리 코드(TOTP: RFC 6238, SHA-1, 30초, 앞뒤 한 단계 허용; `TotpCodes`, 라이브러리 `dev.samstevens.totp`) 또는 복구 코드. 설치할 때는 꺼져 있습니다. 테이블: V1 `users.totp_enabled`/`totp_secret_enc`, V46 `users.totp_last_step`, `user_recovery_codes`.
- 누구에게(`OtpPolicy.asksFor`): 설정 `security.admin_otp_required`(그룹 로그인, 기본 끔)가 켜져 있으면 모든 관리자, 꺼져 있어도 OTP를 등록한 관리자. 켜려면 서버에 키가 있고 켜는 관리자 본인 OTP가 등록되어 있어야 합니다(아니면 400, `SiteSettingService`의 `SiteSettingChangeCheck`; 혼자 켜서 모두 잠기는 일 방지).
- 비밀값은 AES-256-GCM으로 사용자 id에 묶어 암호화해 DB에(`OtpSecretCipher`, `v1:`+Base64), 키는 환경변수에만(`JAVABOARD_OTP_ENCRYPTION_KEY`, 32바이트 Base64; 형식이 틀리면 기동 실패, 없으면 OTP를 켤 수 없음). 복구 코드 10개(`ABCDE-FGH23`, `RecoveryCodes`)는 한 번만 보여 주고, 키에서 만든 두 번째 키의 HMAC-SHA-256만 저장합니다.
- 로그인: 비밀번호가 맞으면(`OtpSignIn.gate`, `SignInForms` 안) 통과한 로그인을 세션에 5분 두고 브라우저는 로그아웃 상태로 둡니다. `/admin/login/otp`가 앱 코드나 복구 코드를 받습니다(`OtpCredentials.verify`, 사용자 행 잠금). 코드의 단계는 `totp_last_step`보다 뒤여야 해서 같은 코드는 한 번만, 복구 코드는 쓰면 없어집니다. 복호화되지 않는 비밀값(다른 키)은 틀린 코드로 보고 경고를 남깁니다. 맞으면 새 세션 id로 로그인하고 마지막 로그인과 `ADMIN_LOGIN_SUCCESS`(상세 `otp=code`/`recovery`/`setup`)를 기록합니다.
- 틀린 코드는 로그인 실패(`LoginAttemptLimiter`, 차단 적용, `LOGIN_FAILURE` 사유 `OTP_INVALID`)이고, 5번 틀리면 비밀번호부터 다시(`/admin/login?error=true`, `OtpSignInAttempts`).
- 등록해야 하는데 안 한 관리자는 `/admin/login/otp-setup`(QR을 `data:` 이미지로, 비밀값을 글자로; `OtpEnrollment`가 새 비밀값을 암호화해 세션에) 다음 복구 코드 화면으로. OTP를 써야 하는 계정은 HTTP Basic이 비밀번호가 틀린 것처럼 거부합니다(`ThrottledAuthenticationProvider`). HTTP Basic 자체도 기본으로 꺼져 있습니다(위 "관리자 주소 보호").
- 본인 화면 `/admin/otp`(헤더 링크 "OTP", 메뉴 `dashboard`, `AdminOtpController`; OTP를 등록하지 않은 관리자에게는 헤더 링크가 빨간 가운뎃줄 "OTP" + "미설정"으로 보임 — `AdminLayoutAdvice.adminOtpEnabled`, 값은 요청마다 도는 세션 계정 쿼리(`SessionAccount`·`CheckedAccount.otpEnabled`)가 함께 읽어 추가 쿼리 없음): 등록, 남은 복구 코드, 필수가 아닐 때 현재 코드로 해제(필수면 409). 새 코드는 `/admin/otp/codes`에서 한 번만 보입니다.
- 잃어버리면 슈퍼 관리자가 관리자 관리에서 "OTP 초기화"(`DELETE /api/admin/users/{id}/otp`, 목록에 OTP 배지). 아무도 들어갈 수 없으면 서버 비상 설정 `JAVABOARD_OTP_DISABLED=true`(모든 OTP 확인 건너뜀, 기동 때 로그, 해결 뒤 지움).
- 감사 `ADMIN_OTP_ENABLE`, `ADMIN_OTP_DISABLE`, `ADMIN_OTP_RESET`. 화면: `admin/sign-in.html`(로그인 화면과 같은 카드), `admin/otp-login.html`, `admin/otp-setup.html`, `admin/otp.html`, `admin/otp-codes.html`, 조각 `admin/sign-in-parts.html`.
- 아직 없음: 게시판 관리자(회원)의 2단계와 그 설정.

### 사이트 화면 (Site pages)
- 홈 `GET /`, `GET/POST /register`, 게시판 읽기 `GET /boards/**`는 누구나. `/my/**`는 로그인한 회원만(관리자 아님, `MemberAuthorizationManager`).
- 사이트 화면 컨트롤러에는 `@SitePage`를 붙입니다(`SiteLayoutAdvice`가 로그인 카드 `siteMember`, 서비스 시간대, 저작권 연도를 넣음). 레이아웃은 `layouts/default.html`(헤더·본문·오른쪽 사이드바·푸터) 또는 `layouts/narrow.html`(폼, 사이드바 없음), 조각은 `templates/fragments/`(`head`, `header`, `sidebar`, `footer`, `form`).
- 메뉴바·첫 화면 배치(관리자 사이트 설정, 쿼리 없음): `SiteMenu`(`site.menu`, 빈 `siteMenu`) — 줄 순서대로 게시판 코드, `이름 | 링크`(경로 또는 http(s)), `# 그룹` 줄 아래 묶음. 보는 사람이 읽을 수 있는 게시판만, 적지 않은 게시판은 메뉴바에서 빠지고, 비우면 그룹별 모든 게시판(기본). 메뉴바를 쓰면 출석체크 아이콘은 숨김(항목으로 넣음). `HomeLayout`(`home.left`·`home.right`, 빈 `homeLayout`) — 첫 화면 두 칸에 `recent`(맨 위 최근 글)나 게시판 위젯을 줄 순서대로, 이미 만든 홈 위젯에서 고르므로 쿼리가 늘지 않음, 둘 다 비우면 기본 첫 화면.
- 사이드바(모바일은 맨 위): 비로그인이면 로그인 카드(로그인·회원가입; 헤더에는 로그인·가입 링크 없음), 로그인하면 사이드바에 프로필 카드(헤더에는 계정 링크 없음 — 카드와 겹쳐 2026-12-16에 뺌; 사이드바가 없는 좁은 화면에서는 로고로 홈에 가서 카드를 씀)(닉네임·아이디·활성 회원그룹, 마이페이지 또는 관리자 포털, 로그아웃). 프로필이 없는 계정은 닉네임 대신 아이디.
- 서버 폼은 폼 DTO와 Bean Validation, `BusinessException`의 칸 오류는 `FormErrors`로 보여 줍니다. 입력 글(제목·본문·댓글)에는 `@PlainText`(`dto/common`: NUL 같은 제어 문자 거부 — PostgreSQL이 저장하지 못함; `multiline`은 줄바꿈·탭 허용).

### 내 정보와 탈퇴
- 마이페이지(`/my/profile`, `my/home.html`): 사이드바가 있는 기본 틀(`layouts/default`)에 머리 카드(아이디·가입일, 포인트·알림 링크)와 내 활동 탭(`fragments/my :: tabs` — 마이페이지·내 글·내 댓글·스크랩, `my/activity.html`과 공유, 휴대폰에서도 한 줄이고 좁으면 옆으로 밀림), 넓은 화면에서 2단(계정 요약·최근 로그인 기록) 카드. 계정 요약(아이디·닉네임·이메일·로그인 방법), 이메일 인증 안내와 **회원 정보 수정**(`/my/profile/edit`)·**회원 탈퇴**(`/my/withdraw`) 버튼. 수정·탈퇴 화면은 들어가기 전에 본인 확인을 한 번 더 합니다(`MyReauthPage`, 확인 전에는 `my/confirm.html`): 비밀번호가 있으면 비밀번호(`POST /my/reauth/password`, `PasswordReauth`; 로그인과 같은 실패 횟수 잠금 `LoginAttemptLimiter`, 틀리면 보안 로그 로그인 실패), 없으면 아래 "본인 재확인"의 SNS·메일 코드. 확인은 그 세션에 10분(`ReauthSession`), 확인 뒤 어느 화면으로 돌아갈지는 `target`(`ReauthTarget`: `edit`·`withdraw`). 계정을 바꾸는 `/my` POST(정보·아이디·프로필·선택 동의·아이콘·SNS 연동·탈퇴)는 `@ReauthRequired`가 붙어 `ReauthRequiredInterceptor`가 확인이 없거나 지났으면 그 화면의 `?reauthExpired`로 돌려보냅니다. 새 POST를 더하면 이 애너테이션을 붙입니다. 앱 API는 그대로(토큰·`reauthTicket`).
- 최근 로그인 기록(마이페이지 `#sign-in-history`, `service/member/signin/SignInHistory`): 보안 로그에서 내 계정의 로그인 성공(아이디·관리자·SNS·앱)과 실패(비밀번호·OTP 틀림, 막힘; 로그인 화면·앱·본인 확인·SNS 연결 확인)를 최근 90일 중 10개, 시각·결과·방법·IP·브라우저(`UserAgentSummary`가 User-Agent를 "Chrome · Windows"처럼 줄임). 쿼리 1번: V62 `idx_security_audit_logs_user (user_id, created_at)`, 보이는 칸만(`SignInRecord`), 90일 조건으로 오래된 월 파티션 제외. 아래 "전체 보기"(`#sign-ins-all`) → `/my/sign-ins?page=`(`MySignInsController`, `my/sign-ins.html`): 90일 전체를 새것부터 20개씩(`SignInHistory.page`, `PAGE_SIZE`), 첫 쪽이 20개 미만이면 세지 않음(아니면 count 1번 더). 행 모양은 `fragments/my :: signIn(entry)`로 공유. 앱 `GET /api/v1/me/sign-ins?page=`(`AppSignInPage`: `rows[time, success, method, result, ipAddress, browser]`, `total`, `page`, `totalPages`).
- 회원정보 수정(`/my/profile/edit`, `my/profile.html`): 닉네임·이메일·비밀번호. 어떤 변경이든 현재 비밀번호(없는 계정은 아이디) 확인. 새 비밀번호를 비우면 그대로. 이메일을 바꾸면 미인증으로. 바뀐 것이 없으면 감사 없음, 있으면 `MEMBER_UPDATE`.
- 닉네임 변경 대기(Nickname change wait): 설정 `member.nickname_change_wait`(그룹 회원, "30일"·"12시간" 같은 기간 `DurationText`, "0" = 없음이 기본). 마지막 닉네임 변경(`user_profiles.nickname_changed_at`, 본인이나 관리자)부터 그 기간이 지나야 본인이 다시 바꿀 수 있습니다(`NicknameChangeLimit`, `MemberSelfService.updateProfile`). 가입 뒤 첫 변경은 바로 가능, 막히면 닉네임 칸에 가능해지는 시각을 보이고, 닉네임을 그대로 두면 다른 변경은 저장됩니다. 관리자의 수정은 제한하지 않습니다.
- 탈퇴(`/my/withdraw`, `my/withdraw.html`): 비밀번호(없으면 본인 재확인) 확인 뒤 `WITHDRAWN`·`withdrawn_at`(소프트 삭제), 로그아웃하고 세션 삭제, 다른 세션도 다음 요청에서 끊김(`MEMBER_WITHDRAW`). 이후 로그인 불가, 관리자 화면에서는 탈퇴 회원 목록에 보입니다.

### 회원 공개 ID와 회원 메뉴 (Member public ids)
- V52 `users.public_id`(VARCHAR(22), 유일 `uk_users_public_id`): 16바이트 무작위 값의 URL-safe Base64(`domain/member/MemberPublicId`). 새 계정은 저장할 때(`User.@PrePersist`), 그 전 계정은 기동 때 500개씩(`MemberPublicIdInitializer`) 채웁니다.
- 사이트 화면과 앱 API는 다른 회원을 공개 ID로만 가리킵니다. 로그인 아이디와 숫자 id(`users.id`)는 화면·링크·`data-*`에 넣지 않습니다(자기 아이디는 내 정보·사이드바에만). 값을 바꿔 넣어 회원을 훑을 수 없습니다.
- 찾기: `MemberDisplayNames.byPublicId`(형식이 틀리거나 없거나 탈퇴한 회원은 없음 → 404). 글쓴이 이름(`MemberDisplayNames.Author.key`)에 함께 실려 `ArticleView`·`ArticleRow`·`CommentView`의 `authorKey`가 됩니다(방문자 이름·탈퇴 회원·프로필 없는 관리자는 `null`).
- 회원 메뉴: 글 보기의 글쓴이, 댓글 글쓴이, 목록(기본·갤러리 스킨)의 글쓴이 이름(`fragments/member :: name(name, key, messaging, boardCode, nameClass, profile, icon)`, `role="button"` span)을 누르면 `site-ui/common.js`가 메뉴 하나를 띄웁니다: "쪽지 보내기"(로그인한 회원이 남의 이름을 볼 때, 쪽지 창으로), "작성글 보기"(그 게시판), "프로필 보기"(공개 프로필이 있을 때, 아래 "회원 프로필"). 링크는 `MemberMenuController`의 `GET /members/{publicId}/message`(→ `/messages/write?to=<닉네임>`)와 `GET /members/{publicId}/posts?board=<code>`(→ 게시판 글쓴이 검색 `field=AUTHOR&q=<닉네임>`). 닉네임은 화면에 이미 보이는 값입니다.
- 앱 API: 글·목록·댓글 응답의 `authorKey`가 공개 ID입니다. 작성글 보기는 `GET /api/v1/boards/{code}/articles?author=<공개 ID>`(그 게시판 글쓴이 검색, `field`·`q` 대신), 쪽지 보내기는 `GET /api/v1/messages/compose?toKey=<공개 ID>`(받는 사람 닉네임을 채움), 쪽지 차단 풀기는 `DELETE /api/v1/messages/blocks/{공개 ID}`. 없거나 탈퇴했거나 형식이 틀린 값(숫자 id, 아이디 포함)은 404(`MemberDisplayNames.nicknameByPublicId`). 앱 응답에 다른 회원의 아이디·숫자 id는 없습니다(`AppMemberKeyTest`).

### 회원 프로필 (Member bio)
- 관리자 설정 `member.bio_enabled`(`MemberBioSwitch`, 기본 끔)를 켜고, 회원이 "프로필 공개"를 체크해야 보입니다. 꺼져 있으면 마이페이지 칸 없음, `POST /my/bio`·`GET /members/{id}/profile` 404, `Author.profile`은 늘 false(쿼리 결과를 무시, 추가 쿼리 없음), 저장된 프로필은 그대로 둠.
- V60 `member_bios`(`user_id` PK·FK, `content` TEXT, `is_public`, 시각)와 `user_profiles.bio_shown`(공개이고 글자가 있을 때만 true). 쓰기는 `MemberBioService.save`만(`markBioShown`으로 함께 맞춤), 감사 `MEMBER_BIO_UPDATE`(내용은 기록 안 함). 회원 완전 삭제 때 `MemberAccountDataCleaner`가 지움, 탈퇴 회원은 이름이 "탈퇴한 회원"이 되어 보이지 않음.
- 마이페이지 `POST /my/bio`(`BioForm`: 글자만, `@PlainText`·`@NoBannedWords`, 길이 `MemberBioLimit` 설정 `member.bio_max_length` 기본 200자 10~5,000, 빈 글 허용).
- 쿼리: 글쓴이 이름 쿼리(`UserProfileRepository.findNicknames`)가 `bio_shown`도 함께 읽어 `MemberDisplayNames.Author.profile`이 됩니다. 프로필이 없거나 비공개면 추가 쿼리 0개. 글 보기는 글쓴이가 보여 줄 때만 내용 1번(`MemberBioService.under` → `ArticleView.authorBio`, 글 아래 `#author-bio`, 비어 있으면 안 보임). 댓글·글쓴이 이름은 `authorProfile`만(내용 안 읽음). 목록은 프로필 메뉴를 넣지 않음.
- 회원 메뉴 "프로필 보기"(`fragments/member :: name(..., profile)`의 `data-member-profile`) → `site-ui/common.js`가 그때 `GET /members/{publicId}/profile`(JSON `{nickname, parts:[{text, href}]}`)을 읽어 `<dialog>`로 보임. 비공개·빈 프로필은 빈 `parts`(오류 아님), 없는 회원은 404(창은 빈 채로). 주소는 `dto/common/LinkedText`(http·https만, 뒤 문장부호 제외)가 조각으로 나누고, 화면은 글자로만 넣음(`rel="nofollow ugc noopener noreferrer"`).
- 앱 API: 글 보기의 `article.authorProfile`·`authorBio`, 댓글의 `authorProfile`이 더해짐(앱용 프로필 쓰기·읽기 주소는 아직 없음).

### 닉네임 아이콘 (Member icon)
- 관리자 설정 `member.icon_enabled`(`MemberIconSettings`, 기본 끔)를 켜면 회원이 마이페이지 `#icon`에서 아이콘을 올리고 지울 수 있고, 글쓴이 이름(글 보기·댓글·목록·갤러리) 자리에 닉네임 대신 아이콘이 보입니다(`alt`·`title`은 닉네임, 누르면 회원 메뉴 그대로). 꺼지면 칸이 없고 `POST /my/icon`은 404, 이름은 닉네임(파일은 남김).
- 크기 설정: `member.icon_height`(표시 높이 기본 20px, 12~64), `member.icon_max_width`(최대 너비 기본 80px, 20~320), `member.icon_max_kb`(파일 한도 기본 50KB, 5~1,000). PNG·GIF·WebP만(내용으로 판단, `ImageType`), 한 변 4,000px 넘으면 거부.
- 저장(`MemberIconService.upload`): 2배(높이 40, 너비 160 안)로 비율대로 줄여 투명 배경 높이 꼭 2배의 PNG로 다시 그림(움직이는 GIF는 첫 장면만, 그림 안 숨은 내용 제거). 크기 설정은 그 뒤에 올리는 아이콘부터 적용. 파일은 `LevelIconStore`(공개 `/level-icons/<무작위>.png`, 1년 immutable 캐시)에, 이름은 V61 `user_profiles.icon_file`. 예전 파일은 커밋 뒤 지움, 감사 `MEMBER_ICON_UPDATE`, 회원 완전 삭제 때 `MemberAccountDataCleaner`가 파일도 지움.
- 표시: `fragments/member :: label(name, icon)`이 `<img srcset="주소 2x">`만 씀(src 없음 → 브라우저가 절반 크기로 그림; Tailwind가 `img{height:auto}`라 height 속성은 안 먹음). 쿼리: 글쓴이 이름 쿼리(`findNicknames`)가 `icon_file`도 같이 읽어 `Author.icon` → `ArticleRow`·`ArticleView`·`CommentView`의 `authorIcon`(없거나 꺼지면 `null`). 추가 쿼리 0개.
- 앱 API: 글·댓글 JSON에 `authorIcon`, `/api/v1/me/profile`의 `profile.iconUrl`. 앱에서 바꾸기는 `AppIconController`(`MemberIconService` 그대로): `GET /api/v1/me/icon`(`iconUrl`, `height`, `maxWidth`, `maxKb`), `POST /api/v1/me/icon`(multipart 칸 `file`, 거부는 400 problem detail), `DELETE /api/v1/me/icon`, 응답은 모두 같은 모양. 꺼지면 세 주소 모두 404(앱은 아이콘 칸을 숨김).

### 회원 레벨 (Member levels)
- V32 `member_levels`, `users.member_level`; `domain/member/MemberLevel`, `service/member/level`, 관리자 `/admin/member-levels`(메뉴 `member-levels` "회원 레벨", 그룹 회원).
- 레벨은 1부터 최고 레벨까지(기본 10, 2~100; 표가 비어 있으면 `MemberLevelInitializer`가 1 "비회원", 나머지 "레벨 n"으로 채움). 레벨 1 = 비회원, 새 회원(가입·SNS·관리자 등록)은 레벨 2(엔티티 기본값, 설정 없음), 관리자 계정은 항상 최고 레벨로 보입니다(사이트 ACL에서는 회원으로 보지 않음). 다른 회원의 레벨은 관리자가 정합니다.
- 레벨 1 회원은 로그인은 되지만 비회원과 같습니다: `MemberAclService.subjectsOf`가 회원 id를 넘기지 않아 레벨 2+·개인·그룹 규칙이 적용되지 않고, `MemberLevelGuard.requireMember`(403 "이용이 제한된 회원입니다.")가 쪽지(`PostingLimits.requireMessageWaited`), 추천, 투표, 신고를 막습니다. 글·댓글 작성 제한(새 회원 기간 등)은 레벨과 무관하고, 레벨별 작성 제한은 없습니다. 회원그룹도 레벨과 무관합니다.
- 표시: `MemberLevels`(빈 `memberLevels`, `javaboard.member.settings-cache-ttl` 캐시, `MemberLevelsChangedEvent`로 비움)가 레벨, 최고 레벨, 닉네임 옆 표시(`fragments/level :: mark(level)`: 아이콘, 없으면 이름)를 줍니다. 게시판 목록, 홈 최근 글, 글 보기, 댓글, 사이드바 카드, 관리자 회원 목록에 보이고 설정 `member.show_level`(그룹 회원, 기본 켬)로 끕니다. `MemberDisplayNames.authors`가 닉네임 조회에서 이름과 레벨을 함께 돌려줍니다.
- 관리자 화면: 이름(1~30자)과 아이콘(`POST /api/admin/member-levels/icons`, `LevelIconStore` = `service/storage/PublicImageStore`: 내용으로 PNG·JPEG·GIF·WebP 확인, SVG 불가, `javaboard.member-level.max-icon-size` 200KB 이하, 폴더 `javaboard.member-level.icon-dir`/`JAVABOARD_LEVEL_ICON_DIR`, `/level-icons/{name}`에서 누구나 1년 캐시, `UserAgentFilter`가 세지 않음), `PUT /{level}`, 최고 레벨(`PUT /highest`). 최고 레벨을 낮출 때 그보다 높은 쓰임이 있으면 409로 거부하고 아무것도 옮기지 않습니다(`MemberLevelUsage` 빈들: 탈퇴 포함 회원 `MembersAboveLevel`, LEVEL 규칙 `AclLevelRules`). 높이면 "레벨 n"을 더합니다.
- 회원 관리: 레벨 표시, `?level=` 필터, 정보 대화상자에서 한 명의 레벨(`PATCH /api/admin/members/{id}/level`, 1..최고, 관리자·탈퇴 회원 불가), "레벨 n 이상인 회원을 m으로" 일괄 변경(`POST /api/admin/members/levels`, `MemberLevelChangeService`).
- 감사 `LEVEL_HIGHEST_UPDATE`, `LEVEL_UPDATE`, `MEMBER_LEVEL_UPDATE`(from/to), `MEMBER_LEVEL_BULK_UPDATE`(from/to/count).
- 아직 없음: 조건에 따른 자동 레벨 변경.

### 회원그룹과 회원 관리 (Member management)
- 회원은 `user_groups`/`user_group_members`로 여러 그룹에 속하거나 그룹이 없을 수 있습니다. 그룹은 관리자가 등록·수정·삭제하며 기본·고정 그룹은 없습니다. 코드는 등록 뒤 바꿀 수 없고 이름·설명·활성만 바꿉니다. 비활성 그룹은 새로 줄 수 없지만 기존 소속은 남습니다. 소속 회원이 있으면(탈퇴 회원 포함) 지울 수 없고, 지우면 그 그룹을 대상으로 한 ACL 규칙도 지웁니다(`MemberGroupDeletedEvent`).
- 관리자 계정(`admin_users`에 있는 사용자, 역할 `admin_role`·활성 `is_active`)은 회원 관리가 아니라 관리자 관리에서 다룹니다. 관리자는 `ACTIVE`↔`BLOCKED`만 바꿉니다.
- `/admin/members`(메뉴 `members`): 가입 규칙대로 회원을 등록하고(같은 칸 애너테이션 `@UsernameField`/`@NicknameField`/`@EmailField`, `MemberAccountRules`: 아이디·이메일·닉네임 중복, 닉네임 금지어), "정보 수정"에서 아이디 말고 모두 바꿉니다(`PUT /api/admin/members/{id}`, `MemberInfoAdminService`: 닉네임, 이메일, 새 비밀번호; 이메일을 바꾸면 미인증, 비밀번호를 바꾸면 그 회원의 다른 세션이 끊김; 감사 `MEMBER_INFO_UPDATE`는 바뀐 칸 이름만). 그룹·차단·삭제는 각자 버튼이 있습니다. 회원·탈퇴 회원 목록은 최근 가입 순입니다.
- 회원·탈퇴 회원 목록(`MemberQueryService`)은 키셋 페이징입니다: "다음"은 본 쪽의 마지막 id 아래(`older`), "이전"은 첫 id 위(`newer`)를 id 순으로 읽고(`MemberListFilter` Specification + `limit`, OFFSET 없음), 첫 쪽은 가장 새 것, 마지막 쪽은 가장 오래된 것부터 읽어 뒤집습니다. 가운데 쪽 번호를 골랐을 때만 위치(OFFSET, `Slice`)로 읽습니다. 링크는 `KeyedPage`와 `AdminListPage.show(model, name, keyed)`가 `pageKeys`로 `admin/pagination`에 줍니다(다른 목록은 그대로). 전체 수는 따로 세어 감사 로그와 같은 `javaboard.admin.audit-total-cache-ttl`(30초) 동안 서버 메모리에 둡니다(레벨 거르기별로). 첫 쪽이 꽉 차지 않으면 세지 않습니다. 회원이 많으면 `count`가 화면에서 가장 느린 부분입니다.
- 삭제는 두 단계: ① 회원 관리에서 삭제 = 탈퇴 처리(`MEMBER_DELETE`; 로그인 불가, 데이터는 남아 같은 아이디·이메일·닉네임으로 재가입 불가) ② 완전 삭제(`MEMBER_PURGE`, 완전 삭제 전인 `WITHDRAWN`만): 탈퇴 회원 메뉴에서 관리자가 바로 하거나(모든 관리자 ADMIN·SUPER_ADMIN), 탈퇴 뒤 `member.purge_after_days`(기본 30, 0~3650, 0 = 끔, 그룹 "회원", `MemberAutoPurge`)가 지나면 서버가 매일 `javaboard.member.purge-cron`(기본 04:20, 저장 시간대)에 100명씩, 한 명마다 따로 트랜잭션으로(`MemberPurgeService.purgeWithdrawnBefore`, 감사는 관리자 없이 `system=true, auto=true` — `AuditRecorder.recordSystemAction`). 개인정보처리방침 견본의 "탈퇴 후 30일 안에 파기"와 맞춥니다(사용자 결정).
  - 완전 삭제는 개인정보를 모두 지우고 `users` 행은 빈 옛 회원으로 남깁니다(V67 `purged_at`, `User.forget`, 사용자 결정 "빈 회원 행만 남기기"): 아이디는 `삭제된 회원$` + 무작위 영숫자 4자(겹치면 다시, 모자라면 5자부터, `FormerMemberAlias` — 아이디 칸의 UNIQUE가 유일함을 지킴, 가입 아이디는 공백·`$`를 못 써 겹칠 수 없음), 비밀번호·OTP·로그인 실패·마지막 로그인 시각·IP·포인트·약관 동의 시각을 비우고, 프로필은 닉네임·공개 ID·AI 제외 설정만 남기고 이름·이메일·전화·소개·아이콘을 비웁니다(`MemberAccountDataCleaner`, OTP 복구 코드·그룹 소속·이메일 인증·동의·SNS 연동·프로필 소개 행은 지움). 나머지는 모듈마다 정리 빈이 지우거나 연결을 끊습니다(`MemberDataCleaner`, `MemberDataCleanerCoverageTest`, DB의 ON DELETE에 기대지 않음).
  - 글·댓글은 옛 회원을 그대로 가리켜 닉네임이 남고(`ArticleMemberCleaner`는 아무것도 안 함), 그 닉네임은 다른 사람이 쓸 수 없습니다. 감사 로그 네 표도 연결을 남기고 상세의 `username=옛아이디`를 가명으로 바꿔(`AuditLogMemberCleaner`) 한 사람의 흔적이 같은 가명으로 이어집니다. 화면의 아이디 칸도 가명입니다.
  - 탈퇴 회원 목록과 자동 삭제는 `purged_at`이 NULL인 행만(`MemberListFilter`, `UserRepository.findPurgeDue`). 되돌릴 수 없고 이후 같은 아이디·이메일은 다시 쓸 수 있습니다(닉네임은 안 됨).

### 내 글·내 댓글 (My posts)
- `/my/articles`, `/my/comments`(회원만; `MyBoardActivityController`, `service/board/MyBoardActivityService`, `my/activity.html`, 마이페이지와 같은 탭 `fragments/my :: tabs`): 본인이 쓴 글과 지우지 않은 댓글을 최신순 20개씩. 지금 READ할 수 있는 열린 게시판 것만(사이트 검색과 같음, 권한이 없어진 게시판은 빠짐), 게시판별 탭과 개수(`?board=`, `fragments/board :: boardTabs`, 사이트 검색과 공유). 댓글은 본문과 글 제목을 보이고 `?comment=<id>#comment-<id>`로 링크합니다(그 댓글의 페이지). `author_id` 인덱스(V9, V10, 게시판 파티션마다 유지)를 씁니다.

### 스크랩 (Scraps)
- V38 `article_scraps`, `boards.use_scrap`(게시판 대화상자 "스크랩 가능", 기본 끔). 켜진 게시판의 글에 "스크랩"/"스크랩 취소"(`#scrap`, `aria-pressed`)가 비회원(먼저 로그인)과 회원에게 보이고 관리자 계정에는 보이지 않습니다.
- `POST /boards/{code}/{id}/scrap`(READ 필요, 회원·글마다 한 번, 두 번 눌러도 무시), `POST /boards/{code}/{id}/scrap/delete`(`ArticleScrapController`, `ArticleScrapService`).
- `/my/scraps`(내 활동 탭): 내 글과 같은 목록(`MyBoardActivityService.list`, 최근 스크랩 순, 게시판 탭, 읽을 수 있는 열린 게시판만)과 삭제(`POST /my/scraps/{id}/delete`, 본인 것만, 같은 탭·검색·쪽으로 돌아감). 제목 검색 `?q=`(띄어 쓴 낱말이 모두 든 제목, 대소문자 무시, `%`·`_`는 글자, 50자까지; `MyBoardActivity.Filter`가 게시판 탭·쪽 링크·삭제 뒤에도 검색어 유지, 탭의 수도 검색 결과 기준). 조회는 `repository/board/ArticleScrapSearch`: 그 회원의 스크랩 행만(`idx_article_scraps_user`) 글과 id·게시판(파티션 키)으로 이어 제목을 비교하고, 검색어가 없으면 탭 수는 스크랩 행만 셉니다. 앱 `GET /api/v1/me/scraps?q=`(응답 `q`).
- 게시판에서 끄면 새 스크랩만 막고 있던 것은 남아 지울 수 있습니다. 글이 지워지거나 이동하면 스크랩도 지우고(`ArticleDeletingEvent`), 완전 삭제된 회원의 것도 지웁니다(`ArticleScrapMemberCleaner`). 감사 없음.

---

## 3. 권한(ACL)과 관리자 메뉴 (Permissions (ACL), Admin menus)

### 규칙과 판정 (ACL)
- 새 테이블 없이 V1 `acl_policies`를 씁니다. 한 행 = 한 규칙: 대상(`resource_type`+`resource_key`, 예: `BOARD`+`12`, `ADMIN_MENU`+`members`) × 주체(`subject_type`+`subject_key`) × 작업(`action`, `AclPermission`: `LIST`, `READ`, `WRITE`, `REPLY`, `COMMENT`, `DELETE`, `DOWNLOAD`, `MANAGE`)에 대한 허용·거부(`effect`, `AclEffect`)와 우선순위(`priority`, 작을수록 먼저, 기본 100). 주체 종류(`AclSubjectType`): `USER`(회원 id), `GROUP`(그룹 코드), `LEVEL`(키 n = 레벨 n 이상, 1 = 비회원 포함 모두), `ADMIN`(관리자 id, 메뉴 권한).
- 판정: 요청자에게 해당하는 규칙 중 우선순위가 가장 작은 것들로 정하고, 같은 우선순위면 `DENY`가 이깁니다. 해당 규칙이 없으면 거부. 대상에 규칙이 하나도 없으면 상위 대상(`AclResourceType.parentOf`, 예: 게시판 → 게시판 그룹, 최대 8단계)을 따르고, 하나라도 있으면 그 대상 규칙만으로 모든 작업을 판정합니다(규칙 없는 작업은 거부 — 체크하지 않은 칸이 상위 권한으로 열리지 않게).
- 관리자 화면은 기본 우선순위의 `ALLOW`만 보여 주고 바꿉니다(`AclPolicy.isDefaultAllow`, 저장은 그 대상의 기본 허용 규칙 전체를 바꾸는 `AclPolicyRepository.replaceDefaultAllow`, 빈 목록이면 상위를 따름; 없어진 주체의 규칙은 `deleteBySubject`). `DENY`·다른 우선순위 규칙과 표에 행이 없는 주체(없어진 그룹 코드 등)의 규칙은 저장해도 남고, 겹치는 체크를 이기며 `hiddenRules` 개수로 보입니다.
- 같은 대상·작업·주체에는 규칙 하나(`uq_acl_rule`). 주체 기준 조회·삭제는 `idx_acl_subject`(V6). `subject_type`·`action`·`effect`에는 CHECK 제약(V7)이 있어 새 상수를 더하면 제약을 넓히는 마이그레이션이 필요합니다(`V7AclValueChecksTest`). V1 설계의 `ROLE` 주체와 `EXECUTE` 작업은 쓰지 않아 뺐습니다.

### 회원 대상 권한
- 규칙은 서버 메모리에 대상마다 둡니다(`AclRuleStore`, `javaboard.acl.rules-cache-ttl` 기본 60초, 0이면 매번 읽음; 규칙 없는 대상도 둠). 부하 테스트에서 요청마다 규칙 쿼리가 4~5번이었습니다. 규칙을 바꾸는 일(`replaceDefaultAllow`, `deleteBySubject`, `deleteByResource`)은 모두 이 클래스를 거쳐 바로 그리고 트랜잭션이 끝날 때 다시 모두 잊습니다(`AclRuleWritesTest`가 다른 곳의 저장소 쓰기를 막음, `AclRuleStoreTest`). 서버가 여러 대면 다른 서버는 그 시간 안에 반영하고, DB를 직접 고친 규칙도 그 시간 뒤에 보입니다. 테스트 설정은 규칙을 표에 바로 넣으므로 0초.
- 대상 종류마다 `service/acl`의 `AclResourceType` 빈 하나(상위를 찾는 데 쿼리가 들면 `parentsOf`를 재정의). 확인은 `MemberAclService.hasPermission`, 목록 화면은 `allowedKeys`(상속 단계마다 규칙 쿼리 하나, 행마다 확인하지 않음) 또는 `@PreAuthorize("hasPermission(#id, 'BOARD', 'READ')")`(`AclPermissionEvaluator`; 모르는 종류·권한 이름은 실패, `ADMIN_MENU`라는 종류나 선언되지 않은 `adminMenu()`는 기동 실패).
- 로그인한 회원의 등급은 세션 확인(`SessionAccountGuard`)이 비밀번호 지문과 함께 한 쿼리로 읽은 값(`security/CheckedAccount`, 그 요청에만)을 쓰고, 활성 그룹은 `service/member/ActiveGroups`가 요청마다 한 번 읽어 머리말 카드(`MemberCardService`)와 함께 씁니다. 앱 토큰 요청은 토큰 확인(`AppSessionService.find`)이 같은 한 쿼리(`UserRepository.findActiveSessionAccount`)로 비밀번호 지문·관리자 여부·등급을 읽고 그 값으로 principal(`DatabaseUserPrincipal.activeMember`)과 `CheckedAccount`를 만듭니다(회원 행 전체를 네 번 읽던 것). 그 밖의 요청(HTTP Basic 등)은 전처럼 읽습니다.
- 주체는 `AclSubjectSource` 빈들(`service/acl/subject`, `@Order` = 표의 행 순서): 누구나 `LEVEL` 1(`LevelSubjectSource`), 레벨 2 이상인 `ACTIVE` 회원(관리자 세션·레벨 1 회원 제외)은 `LEVEL` 1..자기 레벨, `USER`(id), `GROUP`(활성 그룹 코드)도. 차단·탈퇴 회원과 비활성 그룹은 해당하지 않습니다. 새 주체 종류는 `AclSubjectType` 상수와 빈 하나입니다.
- 판정 규칙과 주체 값(`AclDecision`, `AclSubject`)은 `security/acl`에 있어 두 ACL(회원·관리자 메뉴)이 패키지 순환 없이 공유합니다. 그룹이 지워지거나(`MemberGroupDeletedEvent`) 회원이 완전 삭제되면 `AclSubjectCleaner`가 그 규칙을 지웁니다.
- 관리자 화면은 대상의 권한 표를 `AclRuleService`로 고칩니다(`GET/PUT /api/admin/acl/{type}/{key}`, 그 종류의 관리자 메뉴 READ/MANAGE — 대상이 있는지는 메뉴 권한 확인 뒤에만 알려 줌, 권한이 없으면 대상이 없어도 403; 감사 `ACL_UPDATE` 대상 `종류:키`, 상세 `added=GROUP:VIP:WRITE, removed=-`, 한쪽 최대 50개).

### 권한 관리 화면 (Permission overview)
- `/admin/acl`(메뉴 `acl`, `AclPageController`, `AclOverviewService`, `admin/acl-overview.html`, `acl-ui/acl-overview.js`), 보기 전용. 종류가 스스로 목록에 올리는(`AclResourceType.entries()`, `label()`) 회원 대상 중 관리자가 그 메뉴를 READ할 수 있는 것을 상위부터(게시판 그룹 다음 그 게시판들) 보여 주고, 권한마다 누가 가졌는지(가장 낮은 레벨 "n 이름 이상", 그룹, 회원; DENY·다른 우선순위는 "예외 n")를 자기 규칙 또는 흐리게 "<상위> 따름"으로(맨 위에 없으면 "규칙 없음") 보입니다.
- 주체를 고르면(`subject=LEVEL:n` / `GROUP:code` — 그 그룹의 레벨 2 회원으로 계산, 또는 `member=<아이디>` — 그 회원이 로그인했을 때처럼, `MemberAclService.subjectsOfMember`; 차단·레벨 1이면 비회원과 같음) 칸마다 허용·거부와 결정한 규칙(`AclDecision.deciding`, "거부: …", "규칙 없음")을 보입니다.
- 행의 "권한" 버튼은 같은 권한 표(`adminAcl.attach`)를 열어 메뉴 확인과 `ACL_UPDATE` 감사가 그대로 적용됩니다.

### 관리자 메뉴 권한 (Admin menus)
- 관리자 컨트롤러에는 모두 `@AdminMenu`(`security/menu`)를 붙입니다. `AdminMenuInterceptor`가 GET/HEAD는 READ, 나머지는 MANAGE를 확인하고, 애너테이션이 없으면 거부합니다(`AdminMenuPermissionTest`).
- 관리자마다 메뉴별로 없음·보기·관리(`ADMIN_MENU` 규칙, 주체 `ADMIN`+`admin_users.id`; 관리는 READ+MANAGE 두 규칙으로 저장하고 요청마다 그 작업의 권한만 확인, 거부 규칙이 있으면 거부). 보기는 화면과 조회(GET), 관리는 변경(POST·PUT·DELETE)까지. 권한이 없는 메뉴는 사이드바에서 숨기고 주소로 오면 403(접근 거부 감사).
- 보기만 있는 메뉴의 화면: `AdminMenuInterceptor`가 GET 때 `READ_ONLY` 요청 속성을 두고 `AdminLayoutAdvice`가 `adminReadOnly`로 넘기면, `admin/layout.html`이 `body`에 `admin-read-only` 클래스를 붙이고 `admin/common-ui/read-only.js`를 넣습니다. 변경을 시작하는 버튼·링크에는 `data-manage`를 붙이고(관리자 CSS가 숨김), `read-only.js`는 `action` 없는 폼(저장하는 폼, 필터 폼은 `action`이 있음)의 칸을 잠그고 제출 버튼을 숨깁니다. 권한 표 대화상자(`acl.js`)는 표를 보여 주되 칸을 잠그고 저장·따르기를 숨기며, 권한 현황(`/admin/acl`)은 행마다 그 종류 메뉴의 관리 권한(`AclOverview.Row.manageable`, `data-read-only`)으로 정합니다. 숨김은 화면 편의이고 변경 요청은 그대로 403입니다. 새 관리자 화면의 변경 버튼에도 `data-manage`를 붙입니다.
- 관리자 메뉴 권한 대화상자는 고를 수 없는 규칙(거부, 다른 우선순위) 수(`AdminMenuPermissionsView.hiddenRules`)를 위에 보여 줍니다.
- 슈퍼 관리자는 늘 전체, `everyAdmin` 메뉴(대시보드)는 모든 관리자에게 열림(대시보드의 설정·감사 카드와 최근 감사 로그는 각 메뉴의 보기 권한이 있을 때만). `superAdminOnly` 메뉴는 따로 줄 수 없고 다른 관리자는 거부됩니다. 새 관리자(ADMIN)는 권한 없이 시작합니다(V5가 그때의 ADMIN에게 모든 메뉴를 줌). 관리자를 지우면 그 규칙도 지웁니다(`AdminPermissionService.revokeAll`).
- 관리자 관리의 "메뉴 권한" 대화상자(슈퍼 관리자만): 사이드바 그룹대로 메뉴마다·그룹마다 없음·보기·관리, `PUT /api/admin/users/{id}/menu-permissions`(`ADMIN_PERMISSION_UPDATE`; 모르는 메뉴 키는 조용히 거부하지 않고 실패).
- 정해진 값 중 고르는 칸(사용자 결정 2026-12-19): 선택지가 둘이거나 몇 개로 정해진 값은 글자 칸·선택 상자 대신 라디오 버튼(`fragments/form :: adminRadio`, 여러 개 고르면 체크 상자)으로 받습니다. 사이트 설정은 BOOLEAN·`SiteSettingDefinition.choice`가 라디오, 게시판(비밀글, 목록 범위, 이미지 표시 위치, 본문 입력 방식, 댓글 삭제 표시, 글쓰기 안내문 위치), 팝업(여는 방식, 보일 곳, 보일 사람), 배너(보일 기기), 메일 연결 보안도 라디오입니다. 게시판·그룹·레벨·스킨처럼 데이터에 따라 늘어나는 목록은 선택 상자 그대로.
- 화면 폭(사용자 결정 2026-12-15): 모든 관리자 화면의 내용은 메뉴 옆에서 왼쪽 정렬로 시작해(가운데로 모으지 않음) 창을 넓히면 최대 1400px(`admin-page`)까지, 입력 폼만 있는 화면(메일·약관·금지어·메뉴 관리·팝업 편집·OTP)은 최대 900px(`admin-page-form`)까지 늘어납니다. 표는 늘 그 폭에 꽉 찹니다(`AdminPageWidthTest`). 창이 좁아져도 메뉴 옆 화면(md 이상)은 내용 960px 아래로 줄지 않고 가로 스크롤됩니다(`body.admin-body` 최소 1264px = 메뉴 240 + 여백 64 + 960, 머리글도 같은 폭; 휴대폰 배치에는 최소 폭 없음).
- 사이드바는 데이터로 그립니다(V28). 메뉴의 이름, 아이콘(`icon`, Heroicons 경로), 처음 그룹(`group`, 비우면 그룹 위), 처음 순서(`order`)는 `@AdminMenu`에 한 번 선언하고, 위치는 메뉴 키마다 `admin_menu_positions`, 그룹은 `admin_menu_groups`에 둡니다. 새 메뉴는 애너테이션만 있으면 됩니다: 기동 때 `AdminMenuInitializer`가 자리가 없는 메뉴를 처음 그룹(형제 메뉴가 있는 그룹, 없으면 그 이름의 그룹, 없으면 만듦)의 끝에 둡니다.
- 메뉴 관리(`/admin/menus`, `superAdminOnly`, `/api/admin/menus`, `GroupedLayoutApi`): 그룹 추가·이름 변경·▲▼·삭제(메뉴는 그룹 위로), 메뉴 ▲▼·다른 그룹으로. 감사 `ADMIN_MENU_PLACE`, `ADMIN_MENU_GROUP_*`. `AdminSidebar`가 배치를 메모리에 두고(변경이 커밋되면, 그리고 적어도 30초마다 다시 읽음) 관리자마다 읽을 수 있는 메뉴만(`visible()`), 메뉴가 남은 그룹 제목만 보입니다.
- 관리자의 메뉴 규칙과 회원의 ACL 주체는 요청마다 한 번 읽습니다(`security/RequestMemo`). 그래서 권한 확인이 사이드바 항목이나 행마다 쿼리를 늘리면 안 됩니다(`AclQueryCountTest`). 일하는 ADMIN이 필요한 테스트는 `WebIntegrationTest.grantAllAdminMenus`.

---

## 4. 사이트 기능

### 배너 (Banners)
- V12 `banner_groups`/`banners`/`banner_daily_stats`, `domain|service|controller/admin/banner`, 사이트 `controller/banner`.
- 배너 그룹(`/admin/banner-groups`, 메뉴 `banner-groups`): 코드(등록 뒤 변경 불가, 게시판 코드와 같은 규칙)·이름·표시 위치(`BannerSlot`: HOME_TOP 홈 상단, SIDEBAR_BOTTOM 사이드바 하단, BOARD_TOP 게시판 상단, HEADER_SMALL·HEADER_LARGE 머리글 작은·큰 배너 — 기본 머리글에는 없고 사이트 저장소의 `fragments/header.html`이 놓음)·순서·활성. 같은 위치에 여러 그룹을 두면 순서대로 보이고, 배너가 있는 그룹은 지울 수 없습니다. 새 위치는 상수와 템플릿의 `fragments/banner :: slot('NAME')`입니다.
- 배너(`/admin/banners`, 메뉴 `banners`):
  - 이미지(IMAGE): 업로드(`POST /api/admin/banners/images`, `BannerImageStore`가 내용으로 PNG·JPEG·GIF·WebP 확인 — SVG·HTML 거부, 2MB 이하, 서버가 무작위 이름, 폴더 `javaboard.banner.upload-dir`/`JAVABOARD_BANNER_UPLOAD_DIR`, `/site-images/{name}`에서 1년 공개 캐시·`nosniff`; 예전 `/banner-images/`도 응답), 대체 텍스트, 선택 링크(http/https 전체 주소만, 새 창 여부)
  - 애드센스(ADSENSE): 게시자 ID(`ca-pub-숫자`)와 광고 단위 ID(숫자)만 받고 광고 태그는 사이트가 씁니다(붙여넣은 HTML·스크립트를 저장하거나 실행하지 않음)
  - 게시 기간(서비스 시간대, 시작을 비우면 바로·종료를 비우면 계속, 종료 시각부터 안 보임), 기기(모두·PC·모바일, User-Agent로), 순서, 활성. 상태: 게시 중·예정·종료·꺼짐. 이미지를 바꾸거나 배너를 지우면 이전 파일을 지우고, 지우면 통계도 지웁니다.
- 보이기: `SiteBanners`(빈 `siteBanners`, 게시 중 목록을 `javaboard.banner.cache-ttl` 캐시, `BannersChangedEvent`로 비움)가 위치를 그리며 노출을 셉니다. `GET /go/{id}`(예전 `/banners/{id}/click`도 응답)가 클릭을 세고 링크로 보냅니다. 광고 차단기: 사이트 배너의 주소·class·data 속성에는 필터 목록이 숨기는 낱말(banner, ad, sponsor 등)을 쓰지 않습니다 — 주소 `/go/`·`/site-images/`, 조각 `fragments/banner`의 `site-slot`·`slot-item`·`data-item`, 스크립트 `site-ui/slots.js`(`BannerSiteTest`가 검사). 2026-12-16 EasyList·AdGuard 기본·uBlock 필터·List-KR(한국) 일반 규칙으로 실제 화면을 확인했고 숨겨지는 것 없음. 애드센스는 구글 주소라 차단을 피할 수 없습니다. 새 위치·조각을 더할 때도 이 이름 규칙을 지킵니다.
- 통계(`/admin/banner-stats`, 메뉴 `banner-stats`): 배너별·날짜별(저장 시간대) 노출·클릭·클릭률, 조회 기간 최대 366일. 클릭은 같은 IP·배너·날에 한 번, 검색 로봇·User-Agent 없는 요청은 세지 않음. `BannerCounter`가 메모리에 모았다가 설정 `banner.stats_flush_seconds`(5~3600, 기본 60, 배너 화면에서 정함)마다와 정상 종료 때 `BannerStatsWriter`로 씁니다(갱신 후 없으면 삽입, 방언 upsert 없음). 그래서 화면 수는 최대 한 주기 늦고, 서버가 갑자기 멈추면 아직 쓰지 않은 수는 빠집니다.
- CSP: 애드센스 배너가 게시 중일 때만 `@SitePage` 화면에 `PageContentSecurityPolicy.AD_PAGE_POLICY`(구글 광고 주소, 인라인 스타일; `BannerPageAdvice`). 관리자 화면·API는 늘 엄격합니다.
- 감사: `BANNER_GROUP_*`, `BANNER_*`(상세 `type=`), 주기 변경 `SITE_SETTING_UPDATE`, 같은 트랜잭션.
- 구성: 배너(`domain/banner`, `repository/banner`, `service/banner`, `controller/admin/banner`, 공개 `controller/banner`): 관리는 `BannerGroupAdminService`·`BannerAdminService`, 이미지 저장·검사는 `BannerImageStore`(디스크 `javaboard.banner.upload-dir`, 내용으로 형식 확인), 화면 표시는 `SiteBanners`(빈 이름 `siteBanners`, 살아 있는 배너 목록 캐시 + `BannersChangedEvent`로 비움, 템플릿 `fragments/banner :: slot('위치')`), 노출·클릭 집계는 `BannerCounter`(메모리에 모았다가 관리자가 정한 주기 `banner.stats_flush_seconds`마다 `BannerStatsWriter`가 DB 방언 없는 갱신→없으면 추가 방식으로 씀, `config/SchedulingConfig`), 통계 조회 `BannerStatsQueryService`, 설정 `BannerSettings`. 애드센스가 보이는 동안만 공개 화면이 구글 광고 주소를 허용하는 CSP를 받음(`config/PageContentSecurityPolicy` + `controller/site/BannerPageAdvice`)

### 팝업 공지 (Popup notices)
- V41 `popups`/`popup_images`/`popup_daily_stats`, `domain|service|controller/admin/popup`, 사이트 `controller/popup`. 관리자 "팝업 공지"(`/admin/popups`, 메뉴 `popups`; 폼은 `/admin/popups/new`, `/admin/popups/{id}/edit`, 저장은 `POST|PUT|DELETE /api/admin/popups`)와 "팝업 통계"(`/admin/popup-stats`, 메뉴 `popup-stats`), 둘 다 그룹 사이트.
- 팝업마다: 이름, 여는 방식(WINDOW 새 창 `/popups/{id}` 또는 LAYER; 새 창이 막히거나 휴대폰 ≤640px이면 레이어), 보일 곳(HOME `/`만, ALL `layouts/default`·`narrow`의 모든 화면), 보일 사람(ALL·VISITOR·MEMBER — 관리자 계정도 회원), 게시 기간(서비스 시간대, 비우면 바로·계속), 크기 100~2000px, 위치 위·왼쪽 0~5000px(비우면 가운데; 위치 없는 레이어 여러 개는 30px씩 비켜 열림; 레이어는 화면 안으로 맞추고 창은 화면 좌표), 배경 이미지(`POST /api/admin/popups/backgrounds`), 링크(http/https, `LinkUrls`; `GET /popups/{id}/click`이 세고 이동; 새 창 여부), 다시 보지 않기 일수 `hideDays` 0~365(0 없음, 1 "오늘 하루 보지 않기", N "N일 동안 보지 않기"), 순서, 활성.
- 본문: TEXT 또는 RICH(게시판과 같은 웹편집기 `fragments/editor :: box`, `EditorFeatures.form`, 10,000자 이하). 편집기 이미지는 `/admin/popup-images`에 올리고(`PopupImageService`, `popup_images`; 연결되지 않은 것은 하루 뒤, 팝업이 더 쓰지 않거나 지워지면 지움), `PopupBody`가 `RichDocuments`로 문서를 검사해 그 팝업의 이미지(`/popup-images/{name}`)만 그립니다. 배경·편집기 이미지는 배너 이미지 폴더에 둡니다(`PopupImageStore`, 새 설정 없음).
- 보이기: `SitePopups`(빈 `sitePopups`, `javaboard.popup.cache-ttl`, `PopupsChangedEvent`로 비움)가 `fragments/popup :: popups`에 게시 중인 팝업을 닫힌 `<dialog>`와 data 속성으로 줍니다. `site-ui/popup.js`가 localStorage에 숨김이 없으면 열고(`javaboard.popup.hidden.<id>-<수정 ms>` — 고치면 다시 보임; 방문자 기기 시각으로 마지막 날 자정까지), CSSOM으로 배치하며(style 속성 없음), `POST /popups/{id}/seen`·`/hidden`을 `sendBeacon`으로 보냅니다(세기만 하므로 CSRF 토큰 없음). 레이어는 모달이 아니어서 화면과 다른 팝업을 쓸 수 있고, 닫기·Esc와 닫기 버튼 포커스가 있습니다.
- 통계: 팝업별·날짜별 노출·클릭·클릭률·다시 보지 않기 수. 노출은 실제로 열렸을 때만, 클릭·숨김은 같은 IP·팝업·날에 한 번, 로봇과 미리보기(`/admin/popups/{id}/preview`)는 세지 않음. `PopupCounter`(배너와 같은 `service/common/DailyCounter`)가 `javaboard.popup.stats-flush-seconds`(60)마다 씁니다.
- 지우면 통계·이미지도 지웁니다. 감사 `POPUP_CREATE`/`UPDATE`/`DELETE`(상세 `type=`), 같은 트랜잭션.
- 구성: 팝업 공지(`domain/popup`, `repository/popup`, `service/popup`, `controller/admin/popup`, 공개 `controller/popup`): 관리는 `PopupAdminService`(본문 검사·HTML은 `PopupBody`가 `RichDocuments`로), 편집기 이미지는 `PopupImageService`(`popup_images`), 이미지 파일은 `PopupImageStore`(배너 이미지 폴더 공유), 화면 표시·보고는 `SitePopups`(빈 이름 `sitePopups`, 템플릿 `fragments/popup :: popups`를 두 사이트 레이아웃이 넣음, 여닫기·위치·다시 보지 않기는 `site-ui/popup.js`), 집계 `PopupCounter`(공용 `service/common/DailyCounter`), 통계 조회 `PopupStatsQueryService`

### 쪽지 (Messages)
- V13 `messages`/`message_blocks`, `domain|repository|dto|service|controller/message`. 로그인한 회원만(`/messages/**`, 비로그인은 로그인 화면, 관리자 세션은 403), 모든 POST는 CSRF 토큰.
- 회원끼리 1대1. 여러 명(최대 10명, `MessageForm.MAX_RECIPIENTS`)에게 보내면 받는 사람마다 한 행이고 서로 보이지 않습니다. 답장은 보낸 사람 한 명에게.
- 받는 사람은 정확한 닉네임으로만(`MemberLookup.activeByNickname`, `site-ui/messages.js`가 `GET /messages/recipients/check`로 하나씩 확인해 이름표로). 글쓴이 이름의 회원 메뉴 "쪽지 보내기"(위 "회원 공개 ID와 회원 메뉴")는 받는 사람을 채워 엽니다.
- 받을 수 없음: 없는 닉네임, `ACTIVE`가 아닌 회원, 관리자, 어느 한쪽이 차단한 사이. 모두 같은 "쪽지를 받을 수 없는 회원입니다: 닉네임"(차단·상태를 알 수 없게)이고, 하나라도 안 되면 아무에게도 보내지 않습니다.
- 나에게 쪽지: 자기 닉네임으로 보내 메모처럼 씁니다. 입력 검사·금지어·하루 한도·감사가 같고, 두 쪽지함에 모두 보이며, 차단 버튼이 없고, 어느 쪽에서 지워도 함께 지워지며, 알림은 없습니다.
- 차단(`MessageBlockService`, `/messages/blocks`, 받은 쪽지의 "차단"): 닉네임으로, 상대에게 알리지 않고 양쪽 모두 보낼 수 없습니다. 차단 목록과 풀기(`POST /messages/blocks/{공개ID}/delete`, 앱 `DELETE /api/v1/messages/blocks/{공개ID}`, 목록의 `key`)는 회원 공개 ID로만 가리킵니다. 풀면 다시 주고받고, 이미 받은 쪽지는 그대로.
- 하루 한도 `message.daily_send_limit`(`MessageSettings`, 기본 100, 1~10000, 최근 24시간, 받는 사람마다 1통). 쪽지함 목록 수 `message.page_size`(`MessageSettings.pageSize`, 기본 10, 5~50, 일반 설정 화면).
- 내용: 제목(한 줄 200자)·본문(일반 텍스트, 사이트 설정 `message.max_length` 기본 5,000자(100~50,000, 그룹 쪽지, `MessageContentLimit`), 줄바꿈 허용, 입력창 아래 글자 수), `@PlainText`, 화면은 이스케이프.
- 읽음: `read_at` NULL = 안 읽음. 받은 사람이 열면 시각을 기록하고 보낸 쪽지함에 보입니다. 안 읽은 수는 헤더·사이드바 ✉ 뱃지(`MessageBadgeAdvice`의 `unreadMessages`, 99 넘으면 "99+").
- 쪽지함 목록은 본문을 읽지 않습니다(`domain/message/MessageSummary`, 내용 검색은 `MatchingIds`로 `Message`에서 맞는 id만). 본문은 쪽지를 열 때만 읽습니다.
- 검색: 쪽지함마다 제목·내용·둘 다(`field`, `q`; `MessageSearch`, 부분 일치, 대소문자 무시, 50자), 자기 쪽지함에 남은 것만.
- 삭제: 각자 자기 사본만, 둘 다 지우면 행 삭제(`Message.keptByNobody`). 남의 쪽지 403, 지운 쪽지 404(`MessageErrorAdvice`, `messages/message`).
- 화면: 쪽지 창 레이아웃 `layouts/popup.html`(탭: 받은·보낸·보내기·차단 목록). `a[data-popup]` 링크(헤더·사이드바 카드의 `fragments/message :: link`)를 `site-ui/common.js`가 팝업으로(좁은 화면이나 팝업 차단 때는 `rel="opener"` 새 탭) 열고, 창 높이를 화면에 맞추며(새 탭은 그대로), 창이 `body[data-unread-count]`로 원래 화면의 `[data-unread-badge]`를 갱신합니다.
- 탈퇴·완전 삭제: 보낸 사람이 탈퇴하면 "탈퇴한 회원"으로 보이고 답장·차단 불가. 완전 삭제 때 받은 쪽지·차단 기록은 지우고 보낸 쪽지는 받은 사람에게 남깁니다(이미 지웠으면 삭제, `MessageMemberCleaner`).
- 감사(`recordMemberAction`): `MESSAGE_SEND`(`count=`), `MESSAGE_BLOCK`/`MESSAGE_UNBLOCK`(`blocked=<id>`). 제목·내용·닉네임은 기록하지 않습니다.
- 구성: 쪽지(`domain/message`, `repository/message`, `dto/message`, `service/message`, `controller/message`): 보내기·삭제 `MessageService`(받는 사람 닉네임 확인은 `MemberLookup.activeByNickname`, 하루 발송 한도 `MessageSettings`), 쪽지함·읽기·안 읽은 수 `MessageQueryService`, 차단 `MessageBlockService`, 완전 삭제 정리 `MessageMemberCleaner`. 화면은 사이트 레이아웃이 아닌 쪽지 창 레이아웃 `layouts/popup.html`(탭은 `fragments/message :: tabs`), 헤더·사이드바의 ✉ 링크와 안 읽은 수 뱃지는 `fragments/message :: link`·`badge`(`MessageBadgeAdvice`가 `unreadMessages` 제공), 글쓴이 옆 "쪽지"는 `fragments/message :: sendTo`. `a[data-popup]` 새 창 열기·쪽지 창에서 원래 화면 뱃지 갱신·`form[data-confirm]`은 모든 공개 화면 공통 `site-ui/common.js`, 받는 사람 고르기는 `site-ui/messages.js`

### 알림 (Notifications)
- V18 `notifications`/`notification_channel_settings`, `domain|repository|dto|service|controller/notification`. 다른 모듈의 이벤트(`MessageSentEvent`, `CommentWrittenEvent`, `ArticleRepliedEvent`)를 `NotificationEventListener`가 같은 트랜잭션에서 받아 만듭니다. 자기 행동은 알리지 않습니다.
- 종류(`NotificationType`): MESSAGE(받는 사람), COMMENT(글쓴이), COMMENT_REPLY(답한 댓글의 쓴이; 글쓴이는 같은 사람이 아니면 COMMENT도 받음, 같으면 하나만), ARTICLE_REPLY(답한 글의 쓴이). 새 종류는 상수와 `ck_notifications_type`을 넓히는 마이그레이션.
- 알림은 받지 않을 수 없고(늘 기록), 회원이 지우거나 보관 기간(`notification.retention_days`, 기본 90일, 1~3650, `NotificationRetention`이 6시간마다 — `javaboard.notification.cleanup-interval`; 읽지 않은 것도 지우고 그만큼 안 읽은 수를 줄임)이 지나기 전까지 남습니다. `target_id`, `link`, `summary`(`domain/common/Summary`)를 그때 값으로 두고 대상에 FK가 없어 대상이 지워져도 남습니다.
- `/notifications`(회원만, `NotificationController`): 최신순 20개, "전체 / 안 읽음" 탭(`?filter=unread`, `NotificationFilter`; 페이지·삭제 뒤에도 유지, 안 읽음 탭에도 전체 수는 그대로), `GET /notifications/{id}/open`이 읽음 처리 후 이동(쪽지는 쪽지 창; 남의 것·없는 것은 `?missing`), "모두 읽음", 하나 삭제, "전체 삭제". 댓글·답글 알림은 어느 글인지 글 제목도 보입니다(댓글·대댓글은 그 댓글이 달린 글, 게시글 답글은 답한 내 글; 화면을 그릴 때 지금 제목을 찾고, 글이 없어졌으면 빼고 보임). 쪽지함에서 쪽지를 열어도 그 알림은 읽음(`MessageOpenedEvent`).
- 안 읽은 수: `NotificationAdvice`의 `unreadNotifications`(사이드바 카드·마이페이지, `fragments/notification :: link`). 세지 않고 회원 행의 카운터를 읽습니다(아래 "안 읽은 수 카운터").

### 안 읽은 수 카운터 (Unread counts)
- V53 `users.unread_notifications`·`unread_messages`(INT, 기본 0)·`unread_synced_at`. 화면마다 COUNT 두 번 대신 회원 행의 두 숫자를 한 번 읽습니다(`service/member/unread/UnreadCounters.current`, 요청마다 한 번 — 두 Advice가 나눠 씀; 앱 `unread-count`도 같음).
- 바꾸기: 같은 트랜잭션에서 회원 행 한 줄 UPDATE(`UnreadCounters.add`, 0 아래로 내려가지 않음). 알림: 만들 때 +1, 열기·종류별 읽음(쪽지를 열면 그 쪽지 알림)·모두 읽음·하나 삭제는 읽지 않았던 만큼 −, 전체 삭제는 0(`NotificationService`). 쪽지: 받는 사람마다 +1(나에게 쪽지 포함), 받은 사람이 처음 열 때 −1, 받은 쪽지함에서 안 읽은 것을 지우면 그만큼 −(`MessageService`, `MessageQueryService`).
- `User`의 세 칸은 `updatable = false`라 계정을 저장해도 옛 숫자를 덮어쓰지 않습니다. 바꾸는 것은 `UserRepository`의 직접 UPDATE뿐입니다.
- 다시 맞추기(`UnreadCounters.sync`, 자기 트랜잭션): 실제 개수는 각 모듈의 `UnreadSource` 구현(`MessageUnreadSource`, `NotificationUnreadSource`)이 셉니다. 로그인할 때(`MemberSignedInEvent`, 커밋 뒤) 마지막으로 맞춘 지 `member.unread_sync_hours`(기본 24, 1~720, `UnreadSettings`)가 지났으면, 알림함·쪽지함 목록을 열 때(웹·앱) 늘, `unread_synced_at`이 비었으면(V53 직후) 첫 화면에서 한 번. 오류나 동시 처리로 틀어진 숫자는 여기서 바로잡힙니다.
- 인덱스: `idx_notifications_unread (user_id, read_at)`(V18), `idx_messages_unread (receiver_id, receiver_deleted, read_at)`·`idx_notifications_created_at`(V53).
- 로그인 알림: 세션마다 한 번, 첫 전체 GET 화면(`/messages/**`·`/notifications` 제외)에 안 읽은 알림이 있고 회원이 LOGIN_ALERT 방법을 켜 두었으면(`NotificationChannelService`, 행 없음 = 켬) `loginAlert` 대화상자(`fragments/notification :: loginAlert`, 기본·좁은 레이아웃, `site-ui/common.js`). 회원이 끌 수 있는 것은 알려 주는 방법(로그인 알림, 앱 푸시)뿐입니다(`NotificationChannel`).
- 앱 푸시: 방법 `APP_PUSH`(V51, 기본 켬, 알림 설정 화면에도 보임)를 켠 회원의 앱 기기로 `AppPushService`가 보냅니다("회원 앱 API"). 아직 없음: 웹 푸시(`NotificationCreatedEvent`에 붙는 방법으로 추가).
- 완전 삭제된 회원의 알림은 지우고, 그 회원이 일으킨 알림은 "탈퇴한 회원"으로 남깁니다(`NotificationMemberCleaner`). 감사 없음.
- 구성: 알림(`domain/notification`, `repository/notification`, `dto/notification`, `service/notification`, `controller/notification`): 게시판·쪽지 모듈은 이벤트(`MessageSentEvent`, `MessageOpenedEvent`, `CommentWrittenEvent`, `ArticleRepliedEvent`)만 발행하며, `NotificationEventListener`가 같은 트랜잭션에서 알림을 만듦. 알림이 가리키는 글 제목은 그 모듈이 `NotificationPosts` 빈으로 알려 줌(게시판: `CommentNotificationPosts`, `ReplyNotificationPosts`; 종류마다 한 페이지 한 쿼리, `List<NotificationPosts>` 주입이라 새 종류는 빈만 더함). 목록 `NotificationQueryService`, 변경 `NotificationService`, 알려 주는 방법 `NotificationChannelService`(새 방법은 `NotificationChannel` 상수 + 마이그레이션, 푸시 발송은 `NotificationCreatedEvent`를 받는 빈으로 추가), 화면 값 `NotificationAdvice`, 조각 `fragments/notification.html`

### 금지어 (Banned words)
- `service/wordfilter`, 관리자 `/admin/word-filter`(메뉴 `word-filter`, `GET/PUT /api/admin/word-filter`), 테이블 없이 사이트 설정의 목록 4개(`WordFilterList`; 한 줄 하나 또는 쉼표, 단어 50자·목록 1,000개, 같은 단어는 합침):
  - `word_filter.content`: 글 제목·본문, 댓글, 쪽지 제목·본문, 출석 덕담(`@NoBannedWords`). 닉네임에는 적용하지 않음
  - `word_filter.nickname`: 닉네임에만(기본 admin, administrator, webmaster, sysop, 관리자, 운영자, 운영진, 운영팀). 글·쪽지에서는 쓸 수 있음
  - `word_filter.search`: 게시판·사이트 검색어에만. 글쓰기에는 적용하지 않고, 다른 두 목록은 검색어에 적용하지 않음
  - `word_filter.allowed`: 예외(예: "시발점", "badminton"), 모든 목록에 적용
- 판정: 단어가 들어 있기만 하면 걸립니다("병신" → "개병신"). 문자·숫자만 소문자 NFKC로 비교해 띄어쓰기·특수문자·대소문자·전각을 무시하고("병 신", "병.신", "ＡＤＭＩＮ"; `WordFilterText.normalize`), 허용어 부분은 먼저 지웁니다(`WordMatcher`).
- 걸리면 저장하지 않고 칸 옆에 어느 단어인지 알리며 폼에 글이 남습니다. 이미 저장된 글은 고치지 않습니다(수정 때 다시 검사).
- 닉네임은 `WordFilter.requireAllowedNickname`(닉네임 목록만)으로 가입·SNS 가입·닉네임 변경 때만 검사합니다. 이미 쓰던 닉네임이 나중에 금지어가 되어도 다른 변경은 됩니다. SNS 닉네임이 금지어면 미리 채우지 않습니다. 관리자가 만드는 계정은 검사하지 않습니다.
- 검색: 게시판 목록·사이트 검색은 `service/search/SearchQueries`(`WordFilter.findInSearch`, 검색 목록만)를 거칩니다. 걸린 검색어는 검색하지도 기록하지도 않고, 게시판은 전체 목록·사이트 검색은 결과 없음과 `fragments/search :: refused` "검색할 수 없는 단어가 들어 있습니다: <단어>"(모델 `searchRefusal`). 쪽지함 검색과 관리자 공지 목록은 검사하지 않습니다.
- 저장은 `SiteSettingService`(`SITE_SETTING_UPDATE`, 단어는 기록하지 않음). `WordFilter`가 목록을 캐시하고(`javaboard.word-filter.cache-ttl`) `SiteSettingChangedEvent`에 비웁니다.
- 구성: 금지어(`service/wordfilter`, `dto/wordfilter`, `controller/admin/wordfilter`, 테이블 없음 — 사이트 설정 4개): 목록 정의 `WordFilterList`, 비교 규칙 `WordFilterText`(글자·숫자만 남기고 소문자), 찾기 `WordMatcher`(허용어를 먼저 지우고 포함 여부), 캐시와 검사 `WordFilter`, 글 필드 검사 애너테이션 `@NoBannedWords`(검사기는 Spring이 `WordFilter`를 넣어 만듦), 관리자 저장 `WordFilterAdminService`(`SiteSettingService`로 저장·감사). 게시판·전체 검색어는 `service/search/SearchQueries`가 검색 금지어로 검사하고 기록

### 현재 접속자 (Current visitors)
- V14 `current_visitors`, `service/presence`, 사이드바 "현재 접속자 N명"(합계만, 누가·회원 수는 보이지 않음). 관리자 대시보드 맨 위에 "현재 접속 회원"(회원 수와 전체 접속자, `CurrentVisitors.currentMembers`)과 "지금 MCP 사용 중"(`McpActiveCallers`, MCP 메뉴 권한이 있을 때).
- `@SitePage` 요청마다(`CurrentVisitorsAdvice`, 모델 `currentVisitors`) 회원(id)이나 비회원(IP+User-Agent)마다 한 번, SHA-256 키와 마지막 시각만 저장합니다(IP·회원 id 없음). 로봇(`service/visitor/VisitorAgent`, 배너와 공유)·User-Agent 없는 요청과 관리자 화면·API는 세지 않습니다.
- 설정 `presence.window_minutes`(기본 5, 1~60, 일반 설정 화면) 안에 본 방문자 수입니다. `CurrentVisitors`는 같은 방문자를 그 시간의 1/3(최대 1분)마다 한 번만 쓰고, 수는 `javaboard.presence.count-cache`(5초)마다 읽고, 지난 방문자는 `cleanup-interval`마다 지우며, 저장소가 실패해도 화면은 열립니다.
- 저장소 `PresenceStore`(`javaboard.presence.store` = `JAVABOARD_PRESENCE_STORE`): `db`(`DatabasePresenceStore`, 갱신 후 삽입, 자기 트랜잭션) 또는 `redis`(`RedisPresenceStore`, sorted set 하나와 회원만 담는 `javaboard:presence:members`, `SPRING_DATA_REDIS_*`; 그 밖에는 Redis에 붙지 않음). 회원 키는 해시 첫 글자를 `m`으로 바꿔 저장(손님 키는 16진수라 겹치지 않음)하고, 전체·회원 수는 쿼리 하나로 함께 읽음(`countWithMembersSince`).
- 구성: 현재 접속자(`domain/presence`, `repository/presence`, `service/presence`, 공개 `controller/site/CurrentVisitorsAdvice`): 집계 `CurrentVisitors`(허용시간 설정·쓰기 간격·수 캐시·만료 정리), 저장소 교체 지점 `PresenceStore` — `DatabasePresenceStore`(기본, `current_visitors`)·`RedisPresenceStore`(`javaboard.presence.store=redis`). 로봇 판단 `service/visitor/VisitorAgent`(배너와 공용), 방문자 키 `service/visitor/VisitorIdentity`(일별 방문자와 공용)

### 일별 방문자 (Daily visitors)
- 목적은 외부 분석 도구 없이 하루·한 달에 대략 몇 명이 오는지입니다. V1 `visit_logs`/`daily_visit_stats`, `service/analytics`, 관리자 `/admin/visit-stats`(메뉴 `visit-stats`).
- `@SitePage` 요청마다(`VisitStatsAdvice`) 하루(저장 시간대 날짜)에 한 사람을 한 번 셉니다(`DailyVisitors`, 현재 접속자와 같은 키 `service/visitor/VisitorIdentity`; 로봇·헤드리스 브라우저·관리자 화면 제외). 같은 날 로그인 전후는 따로 셀 수 있는 대략적인 수이고, 월 방문자는 날마다의 수를 더한 값입니다.
- `visit_logs`에는 키와 회원 연결만(IP·주소·리퍼러·User-Agent 없음, 날짜·키마다 유일해 여러 서버도 한 번). `visit_logs` 행은 바로 쓰고(`VisitRecorder`, 자기 트랜잭션, 이미 있으면 센 사람 — 저장소의 `saveAndFlush`로 써야 중복이 `DataIntegrityViolationException`으로 와서 다시 시도하지 않음), 그날 `daily_visit_stats` 행의 합계(회원은 `logged_in_visitors`)는 `DailyVisitors`가 메모리에 날짜별로 모았다가 `javaboard.visit.flush-interval`(10초)마다와 정상 종료 때 날짜마다 한 번 `UpdateOrInsert`로 더합니다(새 방문자가 몰려도 같은 행을 계속 고치지 않음; 실패하면 다음에 다시; 갑자기 멈추면 쓰기 전 수는 사라짐; 테스트는 `scheduled-flush`를 끄고 `flush()`). 사이드바 오늘·이번 달 수에는 이 서버의 아직 쓰지 않은 수를 더합니다(관리자 통계 화면은 최대 10초 늦음). 서버마다 오늘 센 키를 메모리에 두어(최대 20만) 다음 화면은 쓰지 않습니다. 실패해도 화면은 열립니다.
- `visit_logs`는 31일 지나면 `javaboard.visit.cleanup-interval`(6시간)마다 지우고, 날짜별 합계는 계속 둡니다.
- 화면: 오늘, 어제, 이번 달, 전체, 가장 많은 날, 한 달의 날짜별(`?month=yyyy-MM`), 한 해의 월별. 설정 `visit.show_in_sidebar`(기본 끔, 화면에서 `PUT /api/admin/visit-stats/sidebar`, `SITE_SETTING_UPDATE`)를 켜면 사이드바 현재 접속자 아래 "오늘 방문자 N명 · 이번 달 방문자 N명"(`siteVisits`, `javaboard.visit.count-cache` 10초).
- 구성: 일별 방문자(`domain/analytics`, `repository/analytics`, `service/analytics`, 관리자 `controller/admin/analytics`, 공개 `controller/site/VisitStatsAdvice`): 집계·사이드바 표시 설정 `DailyVisitors`(오늘 센 방문자 메모리 기억, 오래된 `visit_logs` 정리), 기록 `VisitRecorder`(별도 트랜잭션, `visit_logs`만), 관리자 화면 조회 `VisitStatsQueryService`

### 검색어 통계 (Search statistics)
- V15 `search_logs`/`daily_search_stats`, `domain|repository|service/search`, 관리자 `/admin/search-stats`(메뉴 `search-stats`). 공개 화면 표시는 하지 않습니다(협의).
- 기록: 게시판 목록 검색(`BoardSearchLogs.record`, `BoardReadController.list`)과 사이트 전체 검색(게시판 "사이트 전체"), 첫 페이지만, 로봇 제외, 읽을 수 있는 게시판만. 쪽지함 검색은 기록하지 않습니다.
- 검색 화면은 기록을 기다리지 않습니다: 기록은 메모리 큐(`javaboard.search.queue-size`, 10,000개, 넘치면 버리고 다음 쓰기 때 버린 수를 경고 로그로)에 넣고, 검색어 집계는 사람·날·게시판마다 한 번만 메모리에 더해 두었다가 `javaboard.search.flush-interval`(5초)마다와 정상 종료 때 200개씩 한 트랜잭션으로 씁니다(`search_logs`는 `saveAll`, `daily_search_stats`는 `UpdateOrInsert.applyAll`). 실패한 묶음은 다음에 다시. 갑자기 멈추면 쓰기 전 기록은 사라집니다(테스트는 `scheduled-flush`를 끄고 `flush()`).
- `search_logs`: 검색마다 게시판 id, `search_field`, 입력한 검색어(앞뒤 공백 제거, 50자), `is_member`, `result_count`(V42, 그 전은 NULL; `SearchQueries.recordBoard`/`recordSite`가 검색 뒤에), `created_at`. 회원 id·IP·브라우저 없음, FK 없음(지운 게시판의 통계도 남음). 설정 `log.search_retention_months`(기본 12, 1~120)가 지난 달을 매월 15일에 월 파티션째 지웁니다(`LogRetention`, "감사 로그" 절; 행 단위 DELETE 없음, 파티션이 없는 DB는 지우지 않음).
- `daily_search_stats`: 날짜·게시판·검색어(`SearchKeywords.statKey`: 소문자, 공백 하나)마다 검색한 사람 수. 같은 사람(`VisitorIdentity`, `SeenToday`로 메모리에서만 구분 — 여러 서버·재시작이면 조금 더 셈)은 하루 한 번. 글쓴이 검색은 기록만 하고 넣지 않습니다. 계속 보관.
- `search_field`에는 `ArticleSearch.Field` 목록의 CHECK 제약이 있어 새 검색 대상은 제약을 넓히는 마이그레이션이 필요합니다(`FlywayMigrationTest`).
- 화면: 기간(`DateRange`, 기본 최근 7일, 최대 366일)·게시판별 인기 검색어 상위 50, 결과 없는 검색어 상위 20(`SearchLogRepository.withoutResults`, 소문자, 횟수순), 최근 검색 50건(결과 수 포함). 기록이 실패해도 게시판은 열립니다.
- 구성: 검색어 통계(`domain/search`, `repository/search`, `service/search`, 관리자 `controller/admin/search`): 게시판 검색 기록·집계 `BoardSearchLogs`(검색어 검사·기록 창구 `SearchQueries`를 거쳐 게시판 목록·사이트 검색 컨트롤러가 결과 건수와 함께 호출, 보관 기간 설정·오래된 기록 정리), 집계 키 `SearchKeywords`, 관리자 화면 조회 `SearchStatsQueryService`. 통계 공통: 기간 `dto/common/DateRange`, 집계 행 쓰기 `repository/common/UpdateOrInsert`(배너 통계와 공용), 오늘 센 키 기억 `service/visitor/SeenToday`(일별 방문자와 공용)

### IP 차단 (IP blocks)
- V1 `access_blocks`(`block_type` `IP`, 마지막 날 `expires_at`), `service/block`, 관리자 `/admin/ip-blocks`(메뉴 `ip-blocks`, `POST/PUT/DELETE /api/admin/ip-blocks[/{id}]`).
- IPv4 주소·대역(`IpRange`: `a.b.c.d` 또는 `/n`, n은 8~32; `/24`는 앞 세 자리가 같은 256개). 대역의 첫 주소로 저장하고(`192.168.1.1/24` → `192.168.1.0/24`) 같은 대역은 한 번(409). 사유(관리용 메모, 막힌 사람에게는 안 보임)와 마지막 날(서비스 시간대, 그날 끝까지, 없으면 계속; 지나면 "만료"로 남고 막지 않음)은 선택.
- `security/IpBlockFilter`(Spring Security 앞)가 막힌 `getRemoteAddr()`에 403과 짧은 `no-store` 화면 "접근이 차단되었습니다"를 줍니다. 관리자 영역(`/admin/**`, `/api/admin/**`)은 막지 않아 잘못 등록해도 관리자가 풀 수 있고, 목록은 지금 관리자 IP가 포함된 항목에 "내 IP 포함"을 표시합니다.
- `BlockedAddresses`가 규칙을 캐시하고(`javaboard.ip-block.cache-ttl` 30초, 저장한 서버는 `AccessBlocksChangedEvent`로 바로), 읽지 못하면 아무도 막지 않습니다. IPv6 클라이언트는 막지 않습니다(서버가 IPv4 전용).
- 감사 `IP_BLOCK_CREATE`/`UPDATE`/`DELETE`(대상 id), 막힌 요청 하나하나는 기록하지 않습니다.
- 구성: IP 차단(`domain/security/AccessBlock`, `repository/security/AccessBlockRepository`, `service/block`, 관리자 `controller/admin/block`, 필터 `security/IpBlockFilter`): 주소·대역 `IpRange`, 차단 판단·캐시 `BlockedAddresses`, 관리자 등록·수정·삭제 `IpBlockAdminService`. 이메일 도메인 차단도 같은 테이블·패키지: 도메인 `EmailDomain`, 판단·캐시 `BlockedEmailDomains`(회원 입력은 `MemberAccountRules.createOwn`·`changeOwn`·`requireOwnEmail`로 검사), 관리자 `EmailDomainBlockAdminService`. 두 차단의 저장·감사·캐시 갱신은 `AccessBlockStore`, 규칙 캐시는 `CachedBlocks`. 필터는 Spring Security보다 먼저 돌고 관리자 영역(`/admin/**`, `/api/admin/**`, `security/AdminArea`)은 건너뜀

### 이메일 도메인 차단 (Email domain blocks)
- V1 `access_blocks`(종류 `EMAIL_DOMAIN`), `service/block`, 관리자 `/admin/email-domain-blocks`(메뉴 `email-domain-blocks`, `POST/PUT/DELETE /api/admin/email-domain-blocks[/{id}]`).
- 도메인(`EmailDomain`): 소문자 ASCII, 한글 도메인은 퓨니코드로 저장하고 화면은 한글, 앞의 `@`·`*.`·`.`은 뺌, 점이 없으면 최상위 도메인 전체(`xyz`). 그 도메인과 하위 도메인을 막습니다(`test.com`은 `mail.test.com`도, `mytest.com`은 아님).
- 등록은 한 번에 여러 개(줄·공백·쉼표, 최대 500개; 이미 있는 것은 건너뛰고 알림, 도메인이 아닌 값이 하나라도 있으면 전체 거부), 수정은 하나씩. 사유·마지막 날·캐시(`javaboard.email-domain-block.cache-ttl` 30초)·읽지 못하면 막지 않음은 IP 차단과 같습니다. 공유 코드: `AccessBlockStore`(저장·감사·갱신, `Kind`별), `CachedBlocks`.
- 회원이 직접 넣는 이메일만 막습니다(`BlockedEmailDomains`, 400 `email` 칸 "이 이메일 도메인은 사용할 수 없습니다."): 가입(`MemberAccountRules.createOwn`), SNS 가입(`requireOwnEmail`, 막힌 SNS 이메일은 미리 채우지 않음), 내 정보의 새 이메일(`changeOwn`, 그대로 둔 이메일은 허용). 이미 가입한 회원과 관리자의 회원 관리는 막지 않습니다.
- 일회용 메일 도메인 목록은 내장하지 않고 관리자가 등록합니다(협의).
- 감사 `EMAIL_DOMAIN_BLOCK_CREATE`(도메인마다)/`UPDATE`/`DELETE`, 거부된 입력은 기록하지 않습니다.

### 봇 차단 (Bot block)
- 규칙 테이블 없음, `service/block`, 관리자 `/admin/bot-block`(메뉴 `bot-block`, `GET/PUT /api/admin/bot-block`). 설정 `bot_block.user_agents`(한 줄 하나, 3~100자, 최대 200개, 대소문자만 다른 줄은 합침; `UserAgentRules`), `bot_block.block_empty`(User-Agent 없는 요청도 차단, 기본 끔), `seo.robots_txt`(`RobotsTxt`, 10,000자 이하, `GET /robots.txt`를 누구나 — `controller/site/RobotsTxtController`; 기본은 모든 로봇에 `/admin/`·`/api/`·`/my/`·`/messages/`·`/notifications/` 금지).
- `security/UserAgentFilter`(`IpBlockFilter` 바로 뒤)가 User-Agent에 규칙이 들어 있으면(대소문자 무시) 또는 없는데 `block_empty`가 켜져 있으면 403·빈 본문·`no-store`. 관리자 영역(`security/AdminArea`, `IpBlockFilter`와 공유)과 `/robots.txt`는 막지 않습니다.
- 기본 규칙은 비어 있습니다(검색 엔진을 막으면 검색 결과에서 빠질 수 있어 관리자가 고름; 브라우저 테스트는 HeadlessChrome을 씀).
- 추천 목록(`RecommendedBotRules`: GPTBot·CCBot·Bytespider 같은 AI 수집 봇과 AhrefsBot·SemrushBot 같은 SEO 분석 봇, 검색 엔진 제외)은 화면의 "추천 목록 넣기" 버튼이 입력 칸에 없는 줄만 더할 뿐이고, 저장해야 적용됩니다(기본 차단 아님).
- 규칙별 차단 수와 마지막 시각은 서버 메모리에만(`BlockedAgentCounts`, 서버마다, 재시작하면 0). 저장은 `BotBlockAdminService`가 `SiteSettingService`로 바뀐 값만(`SITE_SETTING_UPDATE`, 값은 기록하지 않음), 규칙 캐시 `javaboard.bot-block.cache-ttl`(30초, 저장하면 비움). 설정을 읽지 못하면 아무도 막지 않습니다.
- 구성: 봇 차단·User-Agent 통계(`service/block`, `service/analytics`, `domain/analytics/UserAgentDailyStat`, 관리자 `controller/admin/block`·`controller/admin/analytics`, 필터 `security/UserAgentFilter`, 공개 `controller/site/RobotsTxtController`): 차단 규칙(사이트 설정 목록) `UserAgentRules`, 규칙별 차단 횟수(메모리) `BlockedAgentCounts`, robots.txt `RobotsTxt`, 관리자 저장 `BotBlockAdminService`, User-Agent별 요청 집계(메모리 → 1분마다 묶음으로 `UpdateOrInsert.applyAll`) `UserAgentCounter`, 관리자 통계 조회 `UserAgentStatsQueryService`. 필터는 IP 차단 다음에 돌고 관리자 영역은 건너뜀. 통계 화면의 달 선택은 `dto/common/StatsMonth`(방문자 통계와 공용), 한 줄에 하나인 설정 목록 읽기는 `service/settings/SettingLines`(신고 항목과 공용), 해시 키는 `domain/common/Sha256`

### Cloudflare Turnstile (사람 확인)
- 테이블 없음, `security/turnstile`, 설정 `turnstile.*`(그룹 봇 차단), 봇 차단 화면의 Turnstile 폼(`TurnstileAdminService`, `GET/PUT /api/admin/bot-block/turnstile`, `bot-block-ui/turnstile.js`; 요청의 `failOpenPlaces`·`failOpenMinutes`는 보내지 않으면 저장된 값 유지).
- 사용이 켜져 있고 사이트 키·비밀 키가 둘 다 있으며 서버에 `JAVABOARD_TURNSTILE_DISABLED=true`(비상 끄기 — 잘못된 키로 관리자도 못 들어갈 때)가 없을 때만 동작합니다.
- 확인할 곳(`TurnstilePlace`): SITE(모든 `@SitePage` 화면의 GET; 예외 User-Agent 목록 — 기본 Googlebot·bingbot·Yeti·Daumoa·DuckDuckBot — 은 통과), REGISTER(`/register`, `/register/social`), LOGIN(`/login`), FIND_ACCOUNT(`/find-id`, `/find-password`), ADMIN_LOGIN(`/admin/login`), WRITE(글쓰기·답글 화면과 저장, 새 댓글, `/messages/write`, 출석 덕담).
- 통과 기록이 없는 IP+브라우저는 `GET /challenge?next=<경로>`로 갑니다(화면과 폼 POST는 `TurnstileInterceptor` — POST는 Referer 화면으로 돌아감, 로그인 POST는 폼 로그인 필터 앞의 `TurnstileGate.loginFilter`). WRITE가 켜져 있으면 글 보기의 댓글 폼 대신 "댓글 쓰기"(확인 화면) 링크가 보입니다. `next`는 이 사이트의 경로여야 합니다.
- `/challenge`(`ChallengeController`, 독립 템플릿 `challenge.html`, `site-ui/challenge.js`가 위젯이 통과하면 제출)는 CSP가 `https://challenges.cloudflare.com`(script·frame)을 허용하는 유일한 화면입니다. `POST /challenge`가 Cloudflare `siteverify`에 묻습니다(`TurnstileVerifier`, `javaboard.turnstile.verify-url`, 연결 3초·응답 5초).
- 통과 → 쿠키 `JB_HUMAN`(`TurnstilePass`: 만료 + 비밀 키로 만든 HMAC-SHA256(만료, IP+User-Agent의 SHA-256); HttpOnly, SameSite=Lax, HTTPS면 Secure; 서버에 저장하지 않고 IP 원문도 쿠키에 없음; `turnstile.pass_hours` 1~720, 기본 24). IP·브라우저가 바뀌거나 비밀 키를 바꾸면 다시 확인. 실패 → 다시 묻고 `TURNSTILE_FAILURE`. Cloudflare가 응답하지 않거나 비밀 키를 거부 → 아래 장애 규칙, `TURNSTILE_UNAVAILABLE`(둘 다 보안 로그).
- Cloudflare 장애 때(`TurnstileGate.pass`): 장애 때 통과시킬 곳(`turnstile.fail_open_places`, 기본 SITE·LOGIN·FIND_ACCOUNT·WRITE)은 짧은 통과 쿠키(`TurnstilePass.issueLimited`, 값 `만료.L.서명` — 표시도 서명에 들어감, `turnstile.fail_open_minutes` 1~180분, 기본 10)를 주고 감사 내용 `turnstile=unavailable,limited`. 나머지 곳(기본 REGISTER·ADMIN_LOGIN)은 엄격(strict): 진짜 통과(`Level.FULL`)만 받고, 확인 화면 주소에 `strict=1`(폼의 숨은 `strict`)이 붙어 장애 때 쿠키 없이 "잠시 후 다시 시도"(`challenge-unavailable`)를 보이며 `turnstile=unavailable,blocked`. 짧은 통과로는 엄격한 곳에 들어갈 수 없어(`TurnstileGate.passed(request, strict)`, 요청이 속한 곳 중 하나라도 엄격하면 엄격) 같은 쿠키를 다른 곳에 돌려쓰지 못합니다. 앱 API(`/api/v1/auth/register` 등)에는 Turnstile이 없습니다.
- 비밀 키는 `SECRET` 설정이라 응답·설정 화면에 `********`로 보이고, 가림 값이나 빈 값을 저장하면 그대로 유지되며, 감사에는 키 이름만 남습니다.

### User-Agent 통계 (User-Agent statistics)
- V21 `user_agent_daily_stats`, `service/analytics`, 관리자 `/admin/agent-stats`(메뉴 `agent-stats`). IP는 남기지 않습니다.
- `UserAgentFilter`가 정적 파일(`/site-ui/`, `/site-images/`·`/banner-images/`, `/level-icons/`, `/site-icons/`, favicon, `/error`)을 뺀 사이트 요청을 막힌 것까지 `UserAgentCounter`에 셉니다(메모리, 저장 시간대 날짜와 300자로 자른 User-Agent — 제어 문자는 `?`, `agent_hash` = `domain/common/Sha256`; 두 번 쓰기 사이 서로 다른 User-Agent가 10,000개를 넘으면 나머지는 "(그 밖의 User-Agent)").
- `javaboard.agent-stats.flush-interval`(60초)마다와 정상 종료 때 `javaboard.agent-stats.batch-size`(200)개씩 묶어 한 묶음을 한 트랜잭션으로 씁니다(`UpdateOrInsert.applyAll`: 행마다 수정, 없으면 추가). 실패한 묶음(예: 다른 서버가 같은 행을 먼저 추가)만 메모리에 되돌려 다음 번에 다시 쓰고, 나머지 묶음은 그대로 씁니다(테스트는 `scheduled-flush`를 끄고 `flush()`를 부르며 묶음 크기 2). 갑자기 멈추면 쓰기 전 수는 사라집니다. 설정 `agent_stats.retention_days`(기본 400, 31~3650)보다 오래된 날은 `javaboard.agent-stats.cleanup-interval`(6시간)마다 지웁니다.
- 화면(`UserAgentStatsQueryService`): 한 달의 날짜별(`?month=yyyy-MM`, `dto/common/StatsMonth`, 방문자 통계와 공유)·한 해의 월별 요청·차단·서로 다른 User-Agent 수, 한 달 또는 하루(`&day=yyyy-MM-dd`)의 요청 많은 User-Agent 상위 100(로봇이면 "봇" 배지 `VisitorAgent.isRobot`, 지금 걸리는 규칙).

---

## 5. 게시판 (Boards)

### 게시판과 그룹 (Boards)
- V8, `domain/board`, `service/board`, `controller/admin/board`. 게시판 그룹(`/admin/board-groups`, 메뉴 `board-groups`)과 게시판(`/admin/boards`, 메뉴 `boards`)은 관리자가 등록·수정·삭제합니다. 코드는 `^[a-z][a-z0-9_]{1,29}$`이고 등록 뒤 바꿀 수 없습니다(`dto/common/Codes`, 주소 `/boards/<코드>`). 게시판은 다른 그룹으로 옮길 수 있습니다. 감사 `BOARD_GROUP_*`/`BOARD_*`, 같은 트랜잭션.
- 게시판이 있는 그룹, 글이 있는 게시판은 지울 수 없습니다(비활성으로 숨김). 지우면 그 권한 규칙도 지웁니다(`AclRuleService.forget`). 비활성 그룹·게시판은 화면에 보이지 않고 주소로 열면 404.
- 관리자 화면은 권한을 공유 대화상자 `admin/acl :: dialog`(`common-ui/acl.js`)로, 추가·수정은 `adminDialogs.editor`로 합니다.
- 새 글 표시 "N"(V24 `boards.new_mark_hours`, 쓴 뒤 몇 시간, 기본 24, 0 = 안 함, CHECK 0~8760; `domain/board/NewMark`, 대화상자 "새 글 표시(시간)"): 글은 제목 뒤(목록·홈, `ArticleRow.fresh`), 댓글은 시각 뒤(`CommentView.fresh`), 표시는 `fragments/board :: newMark`.
- 목록은 본문을 읽지 않습니다: 게시판 목록·공지·게시판 검색, 글 화면의 이전·다음 글, 홈 최신글, 마이페이지 내 글·댓글·스크랩은 `domain/board/ArticleSummary`(같은 `articles` 표를 본문 `content`·`content_doc` 없이 읽는 읽기 전용 엔티티, `ArticleSummaryRepository`)로 읽습니다. 행을 그리는 코드는 `ArticleHead`(Article과 ArticleSummary 공통 인터페이스)를 받습니다. 본문을 보는 검색은 `Article`에서 맞는 id를 찾는 하위 쿼리로 목록을 거릅니다(`repository/common/MatchingIds`). 본문 요약을 보여 주는 사이트 검색만 `Article`을 읽습니다(`ListColumnsTest`).
- 게시판 목록(id·코드·이름·목록 범위·활성·그룹)은 서버 메모리에 둡니다(`BoardDirectory`, `repository/board/BoardEntry`, `javaboard.board.settings-cache-ttl` 기본 60초, 0이면 매번 읽음). 사이드바 메뉴, 읽을 수 있는 게시판, 권한의 상위 그룹 찾기(`BoardAclType.parentsOf`)가 요청마다 3~5번 읽던 것입니다. 게시판·그룹을 JPA로 저장·삭제하면 바로, 그리고 트랜잭션이 끝날 때 다시 잊습니다(`repository/common/EntityChanges`). 서버가 여러 대면 다른 서버는 그 시간 안에 반영합니다. 게시판 설정 자체(`BoardAccess.open`)는 요청마다 코드로 한 번 읽습니다(`PageQueriesTest`).
- 글 본문이 필요 없는 곳은 요약으로 읽습니다: Q&A·중고장터·구인 목록의 배지(`listExtras`), 본문 이미지 요청의 비밀글 확인(`EditorImageService.send`, `ArticleSummaryRepository.findOnBoard`; `SecretReaders`와 스킨의 `closedNotice`·`showsSecretTo`는 `ArticleHead`를 받음), 관리자 다운로드 기록·신고의 "글이 남아 있는지"(`findExistingIds`). 머리말 포인트는 `findPointsById`, 출석 인사 목록은 계정을 함께 읽지 않습니다.
- 홈: 읽을 수 있는 게시판의 최근 글 10개와 그룹별 게시판 위젯(최대 12개, 글 수는 최신글 스킨에 따라). 사이드바(넓은 화면)와 게시판 화면 위 탭에 읽을 수 있는 게시판 목록(`siteBoards`). 목록·홈 날짜는 `DisplayTime.formatShort`.

### 게시판 권한 (Board permissions)
- ACL 대상 종류 `BOARD_GROUP`/`BOARD`(id 키, `BoardAcl`). 권한: 목록 LIST(글 목록, 게시판 메뉴, 홈 위젯; `BoardAccess.menu`), 읽기 READ(글, 댓글, 파일, 투표), 글쓰기 WRITE, 답글 REPLY, 댓글 COMMENT, 다운로드 DOWNLOAD, 관리 MANAGE(남의 글·댓글 삭제, 공지·비밀 전환, 복사·이동).
- LIST와 READ가 따로여서 비회원에게 목록만 보이고 글은 로그인해야 읽게 할 수 있습니다(403 화면이 로그인을 안내; 로그인 뒤 그 글로 돌아오기는 아직 없음).
- 게시판에 규칙이 없으면 그룹을 따릅니다. 새 그룹은 레벨 1 LIST/READ/DOWNLOAD, 레벨 2 WRITE/REPLY/COMMENT로 시작합니다(`BoardAcl.NEW_GROUP_GRANTS`, `AclRuleService.replace`라 `ACL_UPDATE`도 남음). 레벨은 관리자만 권한 표에서 권한마다 "레벨 n 이상"으로 고릅니다(`acl.js`; 게시판 관리자는 못 바꿈). V32가 EVERYONE을 LEVEL 1, MEMBERS를 LEVEL 2로 바꾸고 READ 규칙마다 LIST를 더했습니다.
- `BoardAccess`가 게시판을 엽니다(게시판과 그룹이 활성이 아니면 404). 보는 사람의 `BoardPermissions`(`MemberAclService.permissionsOn` 한 번)와 읽을 수 있는 게시판 메뉴(요청마다 기억, 홈 위젯은 `BoardHomeService`)를 줍니다.
- 관리자 계정의 게시판 이용: `/admin/login`으로 로그인한 관리자는 열린 모든 게시판에서 규칙과 관계없이 모든 권한을 가집니다(`BoardAccess.permissions`/`menu`). 쓰고, 답하고, 댓글을 달고, 편집기 이미지를 올리고, 자기 글을 고치고, 관리합니다(`BoardPages.userId`). 게시판 쓰기는 로그인한 계정이면 되고(`SecurityConfig`), 마이페이지·쪽지·알림·스크랩·신고는 회원만입니다. 이름은 프로필 닉네임(관리자 계정으로 만든 계정은 아이디), 프로필이 없으면 "관리자"(`MemberDisplayNames.ADMINISTRATOR`), 레벨은 최고.

### 목록 검색과 사이트 검색 (List searches, Search)
- 목록 검색(게시판, 쪽지함) 공통: `dto/common/TextSearch` 레코드(`field`, 50자로 자른 `q`, 페이지 링크에 유지하는 `link(page)`, 칸은 이름이 있는 `SearchField` enum), 조건은 `repository/common/TextMatch`(검색어를 `dto/common/SearchWords`로 단어 최대 5개로 나누고 모든 단어가 어느 한 곳에 있어야 함 `everyWord(words, places)`; `lower(...)` `LIKE`, `%`·`_`는 글자로 찾음, 모든 DB의 표준 SQL), 폼과 "검색 결과 N건 · 전체 목록"은 `fragments/search :: form(action, search, classes)` / `result(search, total, all)`. 새 검색 목록은 폼을 더 만들지 않고 `TextSearch` 레코드를 더합니다. 검색어는 SQL 파라미터로만 넘깁니다.
- 게시판 검색 대상(`ArticleSearch.Field`): 제목+내용+댓글(`ALL`, 기본), 제목+내용, 제목, 내용, 댓글(`COMMENT`), 글쓴이(닉네임). 삭제된 댓글은 찾지 않습니다(`repository/board/ArticleTextMatch`). 댓글까지 찾을 때는 "제목·내용에 낱말이 있는 글 id" `UNION` "그 낱말이 있는 댓글의 글 id"를 `IN`으로 씁니다(둘 다 검색하는 게시판으로 한정). `OR`+댓글 `EXISTS`로 쓰면 PostgreSQL이 trigram 인덱스를 못 쓰고 게시판 글을 모두 읽었습니다(부하 테스트: 글 30만·댓글 179만에서 9초 → 0.4초). 검색 중에는 공지도 일반 행처럼 찾습니다.
- 검색어 길이(`BigramSearch`, `SearchQueries`가 게시판 목록·사이트 검색·앱 `GET /api/v1/boards/{code}/articles?q=` 모두에 적용): 낱말마다 3글자 이상(`codePointCount`), 짧으면 검색하지 않고 기록하지 않으며 "검색어는 낱말마다 3글자 이상 입력하세요."(웹은 금지어 거절과 같은 자리, 앱은 400). 글쓴이 검색(`AUTHOR`, 닉네임 찾기)은 길이 제한 없음. 사이트 설정 `search.bigram_enabled`(그룹 "방문자·검색", 기본 꺼짐)를 켜고 서버가 DB에서 `pg_bigm` 확장과 V56 색인 세 개(`idx_articles_title_bigm`, `idx_articles_content_bigm`, `idx_article_comments_content_bigm`)를 찾으면 2글자부터. 확인은 `pg_extension`·`pg_indexes` 두 쿼리, 10분 보관, 설정 저장 때 다시(PostgreSQL이 아니면 늘 없음). 결과는 시스템 상태의 "두 글자 검색 (pg_bigm)" 줄(`BigramSearchGauge`, 켰는데 없으면 빨강). 쿼리 모양은 그대로(`LIKE`), 색인 고르기는 DB가 함.
- 사이트 검색 `GET /search?q=&board=&sort=RELEVANCE|RECENT&page=`(`SiteSearchController`, `service/search/SiteSearchService`, `search/results.html`, 헤더와 화면의 `fragments/site-search :: form`, 누구나): 보는 사람이 READ할 수 있는 열린 게시판의 글(`BoardAccess.readable`) 20개씩 한 목록, 게시판별 탭과 수, 정확도순(`ArticleSearchRepository`: 단어가 제목에 있으면 3, 내용에 1, 다음은 최신) 또는 최신순. 게시판별 수는 사이트 설정 `search.count_limit`(기본 1000, 0~100000, 0이면 모두 셈, 그룹 "방문자·검색", `SearchCountLimit`)까지만 셉니다: 게시판마다 따로 그 게시판의 글·댓글에서 상한+1개까지 id를 읽고(`ArticleSearchRepository.countUpTo`, PostgreSQL은 그 게시판 파티션만), 넘으면 탭과 전체 수가 "1000+"(`SiteSearchView.Tab.label`, `totalLabel`), 쪽은 상한까지(부하 테스트 DB 글 30만에서 흔한 낱말 수 세기 0.81초 → 0.42초). 0이면 예전처럼 한 번에 묶어 셉니다(`countByBoard`). 게시판별 수는 같은 검색 단어·같은 읽을 수 있는 게시판 묶음·같은 보는 사람(회원은 자기 비밀글·댓글이 세어지므로 회원마다, 비회원은 모두 함께, 관리자 계정은 관리자끼리)이면 `javaboard.search.count-cache`(2분) 동안 서버 메모리에 두고 다시 씁니다(`service/common/RecentCache`, 최대 1만 개). 다음 페이지·게시판 탭·정렬을 바꾸면 목록만 읽고, 그 사이 새 글은 수에 늦게 들어갑니다. 한 쪽의 글(id 순서)도 같은 열쇠에 탭·정렬·쪽을 더해 같은 시간 동안 두어, 같은 검색을 다시 하면 그 글들만 id로 읽습니다(`ArticleSearchRepository.findAllInOrder`; 부하 테스트에서 두 글자 낱말은 trigram 인덱스를 못 써 검색마다 수 초). 둔 쪽을 다시 보일 때도 지금 볼 수 있는 게시판인지·비밀글인지를 다시 확인하므로(그 사이 옮겨지거나 비밀글이 된 글, 지운 글은 빠짐) 늦어지는 것은 제목·새 글뿐입니다. 결과마다 게시판, 제목, 첫 단어 둘레 약 160자 본문(검색어 표시 `SearchHighlighter`, 조각은 `th:text`, `utext` 아님), 레벨, 글쓴이, 날짜, 댓글 수, 댓글에서만 찾았으면 "댓글에서 찾음".
- 사이트 검색도 게시판 검색처럼 기록합니다(`BoardSearchLogs.recordSite`, 첫 페이지·기본 정렬·전체 게시판만, `board_id` 0, 대상 `SITE` — V34가 `ck_search_logs_field`를 넓힘; 통계 화면 이름 "사이트 전체").
- PostgreSQL은 `lower(title)`, `lower(content)`, `lower(article_comments.content)`의 pg_trgm GIN 인덱스로 `LIKE`를 빠르게 합니다(V35, `db/vendor/postgresql`; 한국어는 UTF-8 `LC_CTYPE` 필요, INSTALL.md). pg_trgm은 두 글자 이하 검색어에 인덱스를 못 쓰므로, 서버에 `pg_bigm`이 있으면 V56이 같은 식의 pg_bigm 인덱스(`*_bigm`, 모든 길이)로 바꿉니다(없으면 그대로, 나중에 설치하면 `scripts/search-bigram-indexes.sql`; INSTALL 3.2). 검색 SQL은 같습니다.
- 아직 없음: 벡터(pgvector)·하이브리드(RRF) 검색.
- 구성: 목록 검색 공통: 검색 값 `dto/common/TextSearch`(+ 대상 `SearchField`), 조건 `repository/common/TextMatch`, 화면 `fragments/search.html` — 게시판 `ArticleSearch`, 쪽지함 `MessageSearch`

### 글 (Posts)
- V9 `articles`, `controller/board`, 템플릿 `board/` + `fragments/board.html`, 확인 창 `form[data-confirm]`(`site-ui/common.js`).
- `GET /boards/{code}`(페이지, `field`, `q`)와 `/boards/{code}/{id}`는 누구나 열고 게시판 READ로 정합니다. 쓰기(`GET /boards/*/write`, `/boards/*/*/reply`, `/boards/*/*/edit`, 모든 `POST /boards/**`)는 로그인한 계정(비로그인은 `/login`)과 WRITE/REPLY, 수정은 작성자만, 삭제는 작성자나 MANAGE(답글이 있으면 409 — 먼저 답글을 지움). 다른 회원의 살아 있는 댓글이 있는 글은 작성자가 지울 수 없고(관리자는 가능, 댓글도 함께), 본인 댓글만 있으면 함께 지웁니다.
- 목록: 공지 → 최신 스레드 순, 답글은 원글 아래 들여쓰기·"답글" 표시. 페이지 범위를 넘으면 마지막 페이지. 답글 순서는 그누보드식 `(thread_no, reply_path)`(`ReplyPath`: 단계마다 36진수 2자, 최대 10단계, 글마다 답글 1296개; 새 답글은 스레드 첫 글을 잠금). 답글 제목 기본값 "Re: 원글 제목".
- 내용: 제목은 한 줄(줄바꿈·탭 불가), 본문은 일반 텍스트로 사이트 설정 `article.max_content_length`(기본 20,000자 = 한 줄 100자로 약 200줄, 1,000~200,000)까지(HTML은 글자로 보임, 웹편집기 게시판은 아래 "웹편집기"). 한도는 `ArticleForm`의 `@WithinContentLimit`(`service/board/ArticleContentLimit`, 검사기는 Spring이 만들어 설정을 주입)로 웹·앱 모두 폼 검사에서 거부("내용은 20,000자(약 200줄) 이하로 입력하세요. 지금 N자입니다."), 쓰기 화면 안내도 그 값(`@articleContentLimit`). 글·댓글·쪽지 입력창 아래에는 "1,842 / 20,000자" 글자 수(`fragments/form :: charCount`, `site-ui/char-count.js`, 모든 사이트 화면에 실림; 90%부터 주황, 넘으면 빨강). 세는 법은 서버와 같습니다(`TextLengthLimit.count`: 줄바꿈 1자 — 브라우저가 보내는 `\r\n`도 1자, 이모지는 Java·JS 모두 2). 웹편집기는 편집기가 바뀔 때마다 보이는 글자(`getText`, 이미지 "[이미지]")를 숨은 `content` 칸에 넣고 `input`을 알려 그 칸을 셉니다(서식은 세지 않음; 서버는 문서에서 같은 규칙으로 글자를 뽑되 빈 줄 3개 이상과 줄 끝 공백을 줄이므로 화면 숫자가 같거나 조금 큼). 한도 종류는 `service/settings/TextLengthLimit` 하위 빈 하나와 `@WithinContentLimit(limit = ...)`로 더합니다. 이미지는 세지 않습니다(첨부·편집기 이미지는 파일이라 따로 제한, 편집기 문서는 이미지를 id로만 가리키고 base64 인라인 이미지는 받지 않음). 아주 큰 붙여넣기는 이 한도 전에 요청 크기 한도(`JAVABOARD_UPLOAD_MAX_REQUEST_SIZE`, 일반 폼은 Tomcat 기본 2MB)에서도 막힙니다. 화면은 이스케이프, 제어 문자는 `@PlainText`로 폼 오류. 모든 POST는 CSRF 토큰(없으면 403).
- 글 화면의 이전·다음 글은 목록 순서(`thread_no`, `reply_path`)로 바로 앞·뒤 글입니다(`ArticleSummaryRepository.findBefore`·`findAfter`, 본문 없이). 조건에 `thread_no <=`(`>=`) 경계를 함께 써서 목록 인덱스가 그 글에서 시작하게 합니다(없으면 PostgreSQL이 게시판 인덱스를 반대쪽 끝부터 읽음, 부하 테스트에서 글 10만 개 게시판의 최근 글마다 0.14초).
- 조회수는 읽는 사람마다 하루 한 번(회원은 계정, 비회원은 IP+브라우저 `VisitorIdentity`, 앱은 로그인 또는 IP), 검색 로봇과 글쓴이 본인(로그인한 계정이 작성자)은 세지 않습니다(이미 읽은 글의 작성자로 판단해 쿼리를 더하지 않음, `ArticleViews.count`). 서버 메모리에 모았다가 10초마다(`javaboard.board.view-flush-seconds`) 글마다 한 번의 UPDATE로 쓰고, 서버가 멈출 때도 씁니다(`service/board/ArticleViews`, `DailyCounter`; 비정상 종료 때 아직 안 쓴 수는 사라짐). 글 화면은 아직 안 쓴 수를 더해 보여 줍니다. 글 보기에 세션을 만들지 않습니다(부하 테스트: 비회원·로봇의 글 보기마다 DB 세션 행을 만들고 고쳐 썼음). 글 화면 데이터(이전·다음 글 포함)는 `ArticleViewQuery.view`. 글 화면(웹·앱)은 글을 한 번만 읽습니다: `ArticleReading.open`(권한·비밀글 확인)이 읽은 글을 화면 데이터와 스킨 값(`postExtras`)에 그대로 넘기고(예전에는 세 번), 조회수는 그때 읽은 수에 아직 안 쓴 수를 더합니다(`ArticleViews.shown`). 글 하나는 게시판과 함께 찾습니다(`ArticleRepository.findOnBoard`, 파티션 하나만).
- 수정 표시(웹·앱): 글은 작성일 옆 수정 시각, 댓글은 "수정됨". 작성 뒤 1초 넘게 지나 바뀌었고, 바뀐 지 사이트 설정 `board.edited_mark_days`(그룹 "게시판", 기본 3일, 0이면 보이지 않음, 0~3650) 안일 때만 보입니다(`service/board/EditedMark`, 설정은 메모리에 두어 쿼리 없음). 그 뒤에는 원래 글처럼 읽히므로 표시하지 않습니다(사용자 결정). 공지 지정·관리자 비밀 전환·조회수·댓글 수·추천은 수정 시각을 바꾸지 않습니다.
- 검색 없는 목록의 글 수(쪽 번호·글 번호용, 공지 제외)는 서버 메모리에 두고(`service/board/BoardPostCounts`) 사이트 설정 `board.count_cache_minutes`(기본 60, 0이면 매번)마다 다시 셉니다. 그사이 새 글은 +1, 지운 글은 -1, 새 공지·복사·이동·공지 변경·게시판 삭제·설정 변경은 다시 셈. 정확하지 않아도 되는 수라 수정으로 공지가 된 글 등은 다음 셀 때 맞춰집니다. 쪽 끝을 넘은 요청은 다시 셉니다. 검색·본인 글만 목록은 늘 셉니다(부하 테스트: 글 10만 개 게시판에서 목록마다 61ms, DB 시간의 85%). 서버 여러 대면 서버마다 따로 둡니다.
- 공유(`service/board/share`, `fragments/share.html`, `site-ui/share.js`): 글 아래 "URL 복사" 버튼(클립보드 API, http에서는 `execCommand` 대신, 결과는 `share-status`에 알림). 웹은 URL 복사만 두고 카카오톡 같은 SNS 공유·폰 공유창은 두지 않음(사용자 결정, 외부 SDK 없이 CSP 그대로; SNS 공유는 나중에 앱에서). 새 공유 방식은 `ShareTarget` 빈 하나(키·이름·순서·켜짐, 필요하면 `/site-ui/share/<키>.js`가 `window.javaboardShare.register(키, handler)`)만 더하면 버튼이 생김(`PostShares`가 순서대로 모음).
- 링크 미리보기(Open Graph, `fragments/share :: meta`): `og:title`·`og:url`(절대 주소, 운영은 forwarded 헤더 기준)·`og:image`(글의 첫 첨부 이미지, 없으면 사이트 아이콘)·`og:site_name`(`site.title`)·`og:description`(본문 앞 120자 한 줄)과 `canonical`. 비밀글은 제목 "비밀글입니다"만, 비회원이 읽을 수 없는 게시판의 글은 제목만(설명·이미지 없음) — 미리보기는 회원이 아닌 사람에게도 보이므로. 주소를 카카오톡 등에 붙여넣으면 이 미리보기가 나옴.
- 추천·비추천(V16 `article_votes`, 글+회원 PK, `vote_type` UP/DOWN CHECK; 수는 `articles.recommend_count`/`disrecommend_count`에 같은 트랜잭션으로): 게시판마다 따로 켜고(`use_recommend`/`use_disrecommend`, `BoardVoting`, 기본 끔) 목록에 수를 보일지(`show_votes_in_list`) 정합니다. `POST /boards/{code}/{id}/vote`(`ArticleVoteController`, `ArticleVoteService`)는 READ가 있는 로그인 회원, 자기 글은 불가. 같은 버튼을 다시 누르면 취소, 다른 버튼이면 바뀜(`voteMessage`/`voteError` 플래시, `#votes`로). 비로그인은 수만 보임. 감사 없음(테이블이 기록). 글을 지우면 투표도 지우고, 완전 삭제된 회원의 것은 지우며 수를 줄입니다(`ArticleVoteMemberCleaner`).
- 글쓴이는 `MemberDisplayNames`로. 탈퇴·완전 삭제한 회원도 글·댓글·목록·사이트 검색·출석에는 그때 닉네임으로 보이고(`Author.gone`, 레벨·공개 ID·아이콘 없음), 이름을 누르면 회원 메뉴에 "탈퇴한 회원입니다"만(`fragments/member :: name`의 `gone` → `data-member-gone`, `site-ui/common.js`; `ArticleView`·`ArticleRow`·`CommentView`의 `authorGone`). 이름만 쓰는 곳(`MemberDisplayNames.of`: 쪽지, 알림, 신고 등)은 그대로 "탈퇴한 회원"(사용자 결정).
- 오류 화면은 `BoardErrorAdvice`(`board/message`): 권한 없음 403(비로그인이면 로그인 링크), 없는 게시판·글·비활성 게시판 404.
- 감사(`recordBoardAction`, `board_audit_logs`, 같은 트랜잭션, 회원이 행위자): `ARTICLE_CREATE`/`REPLY`/`UPDATE`/`DELETE`/`NOTICE`(게시판·글 id, 관리자가 남의 글을 지우면 `moderated=true`). 제목·내용은 기록하지 않습니다.
- 구성: 공개 게시판 화면(`/boards/<코드>`, 글 보기·쓰기·답글·수정·삭제): `com.javaboard.controller.board`(`BoardReadController`, `ArticleWriteController`, 댓글 `CommentController`, 추천·비추천 `ArticleVoteController`(서비스 `service/board/ArticleVoteService`), 신고 `ReportController`(서비스 `com.javaboard.service.report`, 관리자 `controller/admin/report`), 오류 화면 `BoardErrorAdvice`), 템플릿 `board/`와 조각 `fragments/board.html`, 확인 창은 공통 `site-ui/common.js`(`form[data-confirm]`), 댓글 폼 여닫기 `site-ui/board.js`

### 등록하지 못한 글 (Unsent posts)
- 테이블·설정 없음. 글 폼(`board/write.html`, `form[data-keep-post]`: 새 글·답글·수정)을 보내면 제목, 본문, 편집기 문서, 비밀글·공지 체크를 그 탭의 `sessionStorage`에 복사합니다(`site-ui/post-keep.js`, 편집기가 되살린 문서로 시작하도록 `fragments/head.html`이 화면 스크립트보다 먼저 불러옴).
- 글이 올라가지 않고(Turnstile 통과나 로그인이 만료) 같은 폼으로 돌아오면 "등록하지 못한 글을 되살렸습니다."로 다시 채웁니다(첨부 파일은 남지 않아 다시 붙임). 그 사이 다른 사이트 화면(`/login`, `/challenge` 제외)에는 "등록하지 못한 글이 있습니다. 이어서 쓰기". 복사본은 글 화면이 열리거나 되살리거나 6시간이 지나거나 탭을 닫으면 지웁니다. 서버가 오류로 돌려보낸 폼은 덮어쓰지 않습니다. 바뀐 폼을 떠나면 먼저 묻습니다(`beforeunload`).
- 세션이 끝난 뒤 보낸 화면 폼(CSRF 거부, 로그인 없음, HTML 요청)은 `/login?expired`("로그인이 만료되었습니다. 다시 로그인하세요.", `security/ExpiredSignInFormHandler`, 감사 `ACCESS_DENIED`/`CSRF_REJECTED`는 그대로). 로그인한 회원의 토큰 거부는 403. 임시 저장 버튼은 두지 않기로 했습니다.

### 공지 (Notices)
- 첫 글만 공지가 됩니다(답글 불가). 게시판 MANAGE 회원은 글쓰기의 "공지" 체크나 글의 "공지로"/"공지 해제"(`POST /boards/{code}/{id}/notice`, `ARTICLE_NOTICE`). 공지 지정·해제는 수정으로 치지 않습니다(수정 시각 그대로, 일괄 갱신 `ArticleRepository.markNotice`; 관리자 화면도 같음). 글쓴이가 수정 화면에서 바꾸는 것은 수정입니다.
- 그룹·전체 공지(V68 `articles.notice_scope` GROUP·SITE·NULL, `notice_starts_at`, `notice_ends_at`, `notice_by_id`, `boards.show_global_notices`): 첫 글을 다른 게시판 목록 맨 위(그 게시판 공지 위)에 올립니다. 그룹 공지(`NoticeScope.GROUP`)는 같은 게시판 그룹의 다른 게시판, 전체 공지(`SITE`)는 모든 게시판. 글 화면 아래 "그룹·전체 공지로 올리기"(`details#wide-notice`) 폼에서 범위(없음·그룹·전체 라디오)와 시작·끝 일시(서비스 시간대, 시작을 비우면 바로·끝을 비우면 내릴 때까지; 시작을 나중으로 = 예약)를 정합니다(`POST /boards/{code}/{id}/global-notice`, `GlobalNoticeController`, `GlobalNoticeService`; 수정으로 치지 않음, 감사 `ARTICLE_GLOBAL_NOTICE` `board=<code>, scope=<GROUP|SITE|NONE>`). 정할 수 있는 사람(`BoardAccess.noticeScopes`): 그룹 공지는 그 게시판 그룹의 MANAGE(`BOARD_GROUP` 회원 ACL, 게시판 그룹 관리자; 관리자 계정도 자기 회원 계정에 준 규칙으로, `MemberAclService.permissionsOfMember`)와 최고 관리자(`SUPER_ADMIN`), 전체 공지는 관리자 계정. 전체 공지가 닿는 곳(`WideNoticeReach`, 정한 사람 `notice_by_id` 기준): 최고 관리자는 모든 게시판, 다른 관리자는 그 계정이 회원 ACL로 MANAGE를 가진 게시판만(사용자 결정; `allowedKeysOfMember`, 목록 캐시를 만들 때 계산). 따로 공지 게시판을 두지 않습니다(사용자 결정).
- 목록에는 지금 기간 안인 것만 최신순으로(`GlobalNotices.on`, `WideNotice.showsAt`·`reaches`, 모델 `globalNotices`, 조각 `fragments/board :: globalNotices`, 링크는 글이 있는 게시판). 검색 중, 그 게시판 자신의 글, 보는 사람이 목록을 볼 수 없는 게시판의 글은 빼고, 게시판 설정 "그룹·전체 공지"(라디오, 기본 허용)를 끈 게시판에는 보이지 않습니다. 목록은 서버 메모리에 10분 두고(기간은 요청마다 비교) 그 게시판의 글·댓글·설정이 바뀌거나 공지·비밀이 바뀌면 바로 다시 읽습니다(목록마다 쿼리가 늘지 않음). 앱 API 목록에는 아직 없습니다.
- 관리자는 사이트에서 같게 하거나, 게시판 관리 행의 "공지": `GET /admin/boards/{id}/notices`(`BoardNoticePageController`, `admin/board-notices.html`, `boards-ui/board-notices.js`; `ArticleQueryService.list`로 그 게시판 목록 — 공지 먼저, 같은 검색, 비활성 게시판도)와 `PUT /api/admin/boards/{id}/articles/{articleId}/notice` `{"notice":true|false}`(`BoardNoticeApiController`, `ArticleNoticeAdminService`; 메뉴 `boards`, 답글 409, 감사 `BOARD_NOTICE_UPDATE` `board=<code>, notice=<bool>`).

### 비밀글 (Secret posts)
- V39 `boards.secret_mode`, `articles.is_secret`, `article_comments.is_secret`; `domain/board/SecretMode`, `service/board/SecretAccess`. 게시판마다 안 씀(`OFF`, 기본), 작성자 선택(`OPTIONAL`: 글쓰기·수정의 "비밀글"과 새 댓글·답글의 "비밀 댓글" 체크, `.secret-choice`/`.comment-secret-choice`), 항상 비밀글(`ALWAYS`: 새 글·댓글 모두, `.secret-always` 안내).
- 원칙 "내 것만 본다": 쓴 사람 본인, 관리자 계정, 그 게시판 MANAGE만 봅니다. 원글 작성자도 남의 비밀 댓글은 못 보고, 답글은 원글의 비밀 여부를 따르지 않습니다. 공지도 비밀일 수 있습니다(항상 비밀글 게시판의 공지는 비밀이 되지 않고, 관리자가 잠글 수는 있음).
- 목록·홈 위젯은 제목과 🔒(`fragments/board :: secretMark`, `ArticleRow.secret`)를 보이되 그림은 없습니다(갤러리는 빈 그림). 열면 포인트 차감 전에 403 "비밀글입니다. 쓴 사람과 관리자만 볼 수 있습니다."(`ArticleQueryService.findVisible` — `ArticleReading.open`이라 모든 첨부와, 추천·투표·스크랩·신고·답글도 이것을 씀). 볼 수 없는 댓글은 "비밀 댓글입니다."(`.comment-secret`, `CommentView.hidden`)만, 답글·신고 불가, 알림도 같은 문구. 비밀글의 편집기 이미지는 글을 따릅니다(`EditorImageService.send`).
- 게시판·사이트 검색은 남의 비밀글을 빼고 보이는 댓글로만 찾습니다(`ArticleTextMatch.visibleTo(viewerId, moderator, 모든 글을 보여 주는 게시판 id)` — 게시판 표를 조인하지 않음, 댓글 쪽 조건; 게시판 검색은 MANAGE, 사이트 검색은 관리자가 모두 봄).
- 징계용 전환(설정과 관계없이, 수정으로 치지 않음 — 수정 시각 그대로, 일괄 갱신): 게시판 관리자와 관리자 계정은 글의 "비밀글로"/"비밀글 해제"(`POST /boards/{code}/{id}/secret`, `ARTICLE_SECRET`), 댓글의 "비밀로"/"비밀 해제"(`POST /boards/{code}/{id}/comments/{commentId}/secret`, `COMMENT_SECRET`, OPTIONAL 게시판은 댓글 작성자도). 관리자는 게시판 관리 → 공지 목록의 비밀글 칸으로도(`PUT /api/admin/boards/{id}/articles/{articleId}/secret`, `BOARD_SECRET_UPDATE`).
- OPTIONAL 게시판에서 작성자가 글을 고치면 폼 값으로 다시 정해지므로 관리자가 잠근 글을 작성자가 풀 수 있습니다(누가 잠갔는지 기록하지 않음). 설정을 끄면 기존 비밀은 그대로, 복사·이동도 유지합니다.

### 복사·이동 (Copy and move)
- 그누보드식(스팸·잘못 올린 글 처리). 글 행이 게시판으로 키·파티션되어 있어 복사 뒤 삭제입니다(스키마 변경 없음). `ArticleCopyController`, `GET/POST /boards/{code}/{id}/copy`, `board/copy.html`, 글의 "복사·이동"은 MANAGE에게만, 대상은 자기가 관리하는 게시판만(`BoardAccess.managed`). 같은 게시판으로 복사도 됩니다.
- `ArticleCopyService`가 `Article.copyOf`를 저장합니다(같은 작성자·제목·본문·형식·문서, 작성·수정 시각(복사를 마치는 동안 임시 `keepTimes`로 유지), 조회수, 추천 수; 새 스레드, 공지 아님). 추천 기록과 댓글을 복사하고(`ArticleRowsCopier`, 답글 구조 유지, 삭제된 댓글 포함) 트랜잭션 안에서 `ArticleCopiedEvent`를 냅니다: `AttachmentService`와 `EditorContentService`가 파일을 새 이름으로 복사(`AttachmentStore.duplicate`, 롤백하면 지움; 문서의 편집기 이미지 번호는 `RichDocuments.renumberImages`), `PollCopier`가 투표를 항목·참여와 함께 복사.
- 이동은 그다음 원글을 `ArticleService.remove`(`byAuthor=false`, 포인트 회수 없음)로 지웁니다. 답글이 있으면 거부(`requireNoReplies`; 복사는 그 글만 새 원글로), 같은 게시판으로는 안 됩니다. 원글 주소·알림·신고 링크는 없어집니다.
- 설정 `board.copy_move_comment`(그룹 게시판, 기본 켬, 캐시 `javaboard.board.settings-cache-ttl`)가 켜져 있으면 `ArticleCopyNote`가 관리자 이름으로 "이 게시물은 … 게시판에서 복사/이동되었습니다." 댓글을 남깁니다.
- 감사 `ARTICLE_COPY`/`ARTICLE_MOVE`(대상 게시판, `from=<code>/<id>`).

### 인기글 (Popular posts)
- V43 `boards.popular_enabled`/`popular_min_recommends`/`popular_min_views`, `popular_articles`; `domain/popular`, `service/popular`, `controller/admin/popular`.
- 게시판 대화상자("인기글", `domain/board/BoardPopular`)에서 사용 여부와 추천 수·조회 수 기준(0 = 그 기준 안 씀, 켜면 하나 이상 필요 `BoardRequest.isPopularMinimums`, 400)을 정합니다.
- 어느 기준에든 닿는 순간 등록합니다(사유 RECOMMEND 먼저, 다음 VIEW). `ArticleViews`(조회수를 쓴 뒤)와 `ArticleVoteService`가 `ArticleCountedEvent`를, 게시판 저장이 `BoardUpdatedEvent`(이미 넘은 글도 등록)를 내고, `PopularArticleSelector`가 커밋 뒤 별도 트랜잭션(`REQUIRES_NEW`)에서 처리합니다(다른 요청이 동시에 등록한 글은 두므로 읽기·추천이 실패하지 않음).
- 등록하지 않음: 공지, 비밀글, 목록 범위 OWN(1:1 문의) 게시판, 참여하지 않는 게시판. 답글은 될 수 있습니다. 나중에 비밀·공지가 된 글은 행이 남습니다.
- 관리자 "인기글"(`/admin/popular-articles`, 메뉴 `popular-articles`, 그룹 게시판): 최신순, 게시판·상태(전체·인기글·차단) 필터(`admin/stats :: boardFilterKeeping`). "삭제"는 행을 막고(`PUT /api/admin/popular-articles/{id}/block`, `blocked_at`/`blocked_by`; 행이 남아 다시 등록되지 않음), "차단 해제"는 되돌립니다(`DELETE …/block`). 감사 `POPULAR_ARTICLE_BLOCK`/`UNBLOCK`(대상 글 id, `board=<게시판 id>`).
- 글이 지워지면 함께 지우고(`ArticleDeletingEvent`), 이동하면 선정 시각·차단과 함께 새 글로 옮깁니다(`ArticleCopiedEvent.move`). 복사본은 없이 시작합니다.
- 아직 없음: 사이트에 인기글을 보여 주는 화면과 그 스킨.

### 신고 (Reports)
- V17 `board_reports`, `boards.use_report`; `service/report`, `ReportController`, `board/report.html`, 관리자 `/admin/reports`(메뉴 `reports` "신고 관리").
- 켠 게시판(`Board.isReportable`)은 남의 글·댓글에 "신고"를 보입니다(비로그인은 로그인으로; 신고 화면은 로그인 회원만, 관리자 계정 제외). READ가 있는 회원이 대상마다 한 번(UNIQUE `target_type`+`target_id`+`reporter_id`; 다시 열면 "이미 신고한 게시글입니다."), 자기 것은 403.
- 사유: 설정 `report.reasons`(한 줄 하나, 최대 20개·50자, 기본 스팸·광고, 욕설·비방, 음란·선정적인 내용, 개인정보 노출, 불법 정보, 도배; `ReportReasons`, `ReportReasonAdminService`가 `PUT /api/admin/reports/reasons`로 저장, `SITE_SETTING_UPDATE`) 중 하나 또는 "기타"(NULL로 저장, 내용 필수), 내용 선택(500자).
- 신고는 그때의 사유 문구, 대상 작성자, 제목이나 본문 앞부분(`target_summary`)을 복사하고 글·댓글에 FK가 없어 지워져도 남습니다. 완전 삭제된 회원은 `reporter_id`/`target_author_id`를 NULL로(`BoardReportMemberCleaner`).
- 신고만으로 글을 숨기지 않습니다. 목록은 최신순, 게시판 필터, 있으면 링크·없으면 "(삭제됨)", 대상별 "신고 N건"(`BoardReportQueryService`). 신고 접수는 감사 없음(테이블이 기록).
- 처리 상태(V55 `board_reports.status`·`handled_by`·`handled_at`, `domain/board/ReportStatus`): OPEN 미처리(기본), DONE 처리 완료, NO_ACTION 조치 불필요, ON_HOLD 보류. 상태를 바꾸면 **같은 글·댓글(`target_type`+`target_id`)의 신고가 모두** 함께 바뀌고 처리자·시각이 남습니다(`ReportHandlingService`, `BoardReportRepository.setStatus`). 그 뒤 새로 들어온 신고는 미처리로 시작해 다시 보게 합니다. 상태만 기록하고 글 숨기기·삭제는 따로 합니다.
- 목록 거르기 `?status=open|done|no_action|on_hold|all`(`dto/report/ReportStatusFilter`, 없거나 모르는 값은 open — 기본 미처리), 상태별 건수 탭(`statusCounts`).
- 관리자(메뉴 `reports`): `/admin/reports`에서 행마다 상태 선택 → `PUT /api/admin/reports/{id}/status {status}`(`ReportStatusAdminController`, 응답 status·statusLabel·reports 바뀐 수), 감사 `REPORT_STATUS_UPDATE`(관리자 로그). 처리자 이름은 프로필 없으면 "관리자".
- 게시판 관리자(그 게시판 MANAGE, 사이트 관리자 계정 포함): 목록 머리의 "신고 관리 n"(미처리 수, 신고 사용 게시판만) → `/boards/{code}/reports`(`ReportHandlingController`, `board/reports.html`, 로그인 필요 `SecurityConfig`), `POST /boards/{code}/reports/{id}/status`(status, 돌아갈 list·page). 그 게시판 신고만 보이고 다른 게시판 신고 id는 404, MANAGE 없으면 403. 감사 `REPORT_HANDLE`(게시판 로그). 완전 삭제된 처리자는 `handled_by` NULL(`BoardReportMemberCleaner`). 앱 API에는 처리 기능 없음(신고 접수만).

### 투표 (Polls)
- V20 `polls`/`poll_options`/`poll_votes`/`poll_vote_options`, `boards.use_poll`(`Board.allowsPolls`, 기본 끔, 끄면 새 투표만 막음); `domain|repository|dto|service/poll`, `PollController`, `board/poll.html` + `fragments/poll :: panel`.
- 글쓴이가 자기 글에 하나(UNIQUE `article_id`), 글 아래 "투표 만들기": 제목(100자), 시작(비우거나 지난 시각이면 지금), 마감(시작 뒤, 최대 1년; 서비스 시간대 `DisplayTime.fromInput`/`toInput`), 항목 2~10개(100자, 빈 칸 제외, 중복 불가), 하나만 또는 최대 N개(`max_choices`, 2~항목 수), 결과 공개(`PollResultVisibility`: ALWAYS·AFTER_VOTE·AFTER_CLOSE; 마감 뒤에는 누구나).
- 투표(`PollVoteService`): READ가 있는 로그인 회원(글쓴이 포함)이 진행 중에 한 번(UNIQUE `poll_id`+`user_id`, 고른 항목은 `poll_vote_options`), 바꾸거나 취소할 수 없음. 무기명: 항목별 수·비율과 참여 인원만(작성자·관리자에게도 누가 골랐는지 안 보임), 내가 고른 항목은 나에게만 "내 선택".
- 수정(`PollService`): 참여자가 없으면 모두, 생기면 마감만("마감 일시 변경", "지금 마감"), 마감 뒤에는 불가. 삭제: 글쓴이는 참여자가 없을 때만, MANAGE는 언제나. 글을 지우면 투표도(`ArticleDeletingEvent`, `ArticleService.delete`), 다른 회원이 참여했으면 글쓴이는 글을 지울 수 없습니다.
- 완전 삭제된 회원의 참여는 지웁니다(`PollMemberCleaner`). 감사 없음.
- 구성: 게시글 투표(`domain/poll`, `repository/poll`, `dto/poll`, `service/poll`, `controller/board/PollController`): 만들기·수정·마감·삭제 `PollService`, 투표 `PollVoteService`, 글 화면 패널·수정 폼 값 `PollQueryService`, 회원 완전 삭제 `PollMemberCleaner`. 게시판 모듈은 투표를 모르고 글 삭제 직전에 `ArticleDeletingEvent`만 발행(투표 모듈이 거부하거나 정리)

### 첨부 파일 (Attachments)
- V22 `article_attachments`/`attachment_downloads`, 게시판 칸 `use_attachment`·`attachment_*`; `domain|repository|dto|service/attachment`, `AttachmentController`, `fragments/attachment :: images|list|form`, `site-ui/attachments.js`, 관리자 `/admin/attachment-downloads`(메뉴 `attachment-downloads` "다운로드 기록").
- 게시판마다(`BoardAttachments`): 사용(기본 끔, 끄면 새 첨부만 막음), 최대 개수(1~20), 파일 하나의 크기(MB, 서버 한도 `javaboard.attachment.max-file-size`/`JAVABOARD_ATTACHMENT_MAX_FILE_SIZE` 기본 20MB 이하, `AttachmentLimits`; 요청 전체 `JAVABOARD_UPLOAD_MAX_REQUEST_SIZE` 100MB), 허용 확장자(쉼표, 비우면 모두 — 관리자가 exe 등을 올려야 할 수 있어 일괄 위험 확장자 차단은 두지 않음, 사용자 결정), 이미지만(내용으로 PNG·JPEG·GIF·WebP, `domain/common/ImageType`), 이미지 위치 TOP/BOTTOM(`ImagePosition`), 표시 너비(100~2000), 원본 보기.
- 글 폼은 multipart(`ArticleForm.files`/`removeFiles`, 수정 때 기존 파일 삭제 선택). 폼 화면(`fragments/attachment :: form`): "첨부 파일 n/최대", 파일마다 작은 사진(이미지)·이름·크기·[×], "파일 추가". 새로 고른 파일의 사진은 브라우저가 그 파일로 96px 사각형을 그려 `data:` 주소로 보이고(서버로 가지 않음, CSP는 `blob:`을 허용하지 않아 data), [×]로 하나씩 빼며, 더 고르면 앞의 선택에 더합니다. 수정 때 남은 이미지는 글의 `/files/{id}/image` 사진을 작게 보이고, 삭제 상자는 스크립트가 [×]/"되돌리기"로 바꿉니다(스크립트가 없으면 파일 입력과 상자 그대로). 화면이 먼저 규칙을 알리고(파일을 빼고 안내), `ArticleService`가 트랜잭션 안에서 `ArticleSavedEvent`를 내면 `AttachmentService`가 다시 검사하고 저장합니다(거부는 `files` 칸 409, 폼에 글이 남음; 롤백된 저장의 파일은 지움 `service/storage/LocalFiles`).
- 파일은 웹 폴더 밖(`javaboard.attachment.upload-dir`/`JAVABOARD_ATTACHMENT_UPLOAD_DIR`, 무작위 32자리 16진 이름, `AttachmentStore`; 올린 이름은 받을 때 파일명으로만)에 두고 `AttachmentController`만 보냅니다(`/boards/{code}/{id}/files/{fileId}` 받기, `/image`, `/original`; `nosniff`, `sandbox` CSP, `no-store`, 받기는 늘 `attachment`).
- 이미지는 글 위나 아래에 게시판 너비까지. 더 넓은 그림은 올릴 때 작은 사본(`<name>-t`)을, 400px보다 넓으면(게시판 너비가 400px보다 넓을 때) 목록·작은 화면용 사본(`<name>-s`, `AttachmentStore.SMALL_WIDTH`)도 한 번 풀어서 함께 만듭니다. 사본은 WebP(손실 압축 품질 0.8, 투명 유지; `com.github.usefulness:webp-imageio`, libwebp가 jar에 들어 있음)이고, 그 서버에서 WebP 쓰기 도구를 못 쓰면 JPEG(투명하면 PNG)입니다. 이미 있던 JPEG 사본은 그대로 둡니다. `?size=small`(`/files/{id}/image`, 편집기 `/boards/{code}/images/{id}`, 앱 주소도)은 `-s`, 없으면 `-t`, 없으면 원본을 보냅니다(`AttachmentStore.findSmall`). 갤러리 목록·홈 갤러리 위젯 그림은 `?size=small`과 `srcset`(400w/800w), 글 안 첨부·편집기 그림은 표시 너비가 400px보다 크면 `srcset`·`sizes`로 작은 화면이 작은 사본을 고르게 합니다(모든 그림 `loading="lazy"`). WebP는 TwelveMonkeys `imageio-webp`로 읽습니다(`AttachmentStore`가 `ImageIO.scanForPlugins()`로 jar 안 읽기 도구를 찾음). 사본을 만들지 않고 너비·높이 속성만 주는 것은 2억 5천만 화소가 넘는 PNG·JPEG·GIF와 1,600만 화소가 넘는 WebP뿐입니다(`AttachmentStore.copiable`; WebP는 통째로 풀어 메모리를 더 씀).
  - 작은 사본은 원본을 통째로 풀지 않고 사본 너비의 약 2배 이상으로 줄여 읽은 뒤(`service/storage/ImageReaders.readScaled`, 행·열 건너뛰기 subsampling) 부드럽게 줄입니다.
  - 동시에 만드는 사본 수는 사이트 설정 `attachment.thumbnail_concurrency`(기본 0 = CPU 수, 0~64, `ThumbnailSlots`)까지. 넘친 업로드는 `javaboard.attachment.thumbnail-wait`(5초)까지 기다리고, 그래도 자리가 없으면 사본 없이 저장하고(그동안 원본을 게시판 너비로 보여 줌) 같은 트랜잭션에서 V58 `thumbnail_jobs`에 넣습니다(`ThumbnailQueue.later`, 대상은 `ThumbnailTarget` 빈: 첨부 `AttachmentThumbnailTarget`, 편집기 `EditorThumbnailTarget`; 복사한 글도). 예약 작업(`javaboard.attachment.thumbnail-queue-interval` 30초)이 오래된 것부터 자리가 빌 때만(`ThumbnailSlots.tryRun`, 업로드보다 먼저 자리를 차지하지 않음) 사본을 만들어 행에 붙이고 작업을 지웁니다. DB 표라 재시작에도 남고 서버 여러 대가 나눠 처리합니다(먼저 `claimed_at`을 잡은 서버, 10분 지나면 다시 잡음). 풀 수 없는 그림이나 3번 실패한 것은 버립니다(원본으로 보임). 남은 수는 시스템 상태의 "미뤄 둔 사진 사본". 편집기 이미지도 같습니다.
- 권한: `/image`는 READ, 받기와 원본은 READ + DOWNLOAD(`BoardPermissions.download`; V22가 READ가 있던 곳에 DOWNLOAD를 줌), 원본은 게시판 설정도.
- 받기·원본 보기마다 `attachment_downloads`(종류, 회원, IP, User-Agent `VisitorAgent.forStorage`, 파일 이름; 글·파일 FK 없음)에 남기고 `download_count`를 올립니다. 설정 `log.download_retention_months`(기본 12, 1~120)가 지난 달은 매월 15일에 월 파티션째 지웁니다(`LogRetention`). 관리자는 게시판별로 봅니다.
- 글을 지우면(`ArticleDeletingEvent`) 첨부 행을, 커밋 뒤 파일을 지우고 다운로드 기록은 남깁니다. 완전 삭제된 회원은 `user_id`를 NULL로(`AttachmentDownloadMemberCleaner`).
- 하루 다운로드 한도(`DownloadQuota`): 사이트 설정 `attachment.daily_download_count`·`attachment.daily_download_mb`(기본 0 = 없음). 받기·원본 보기를 기록하기 전에 그날(저장 시간대) `attachment_downloads`를 회원(비회원은 IP)별로 세고 크기는 첨부 행을 붙여 더해(`AttachmentDownloadRepository.totalsOfMember`/`totalsOfVisitor`, 새 표 없음) 넘으면 429. 글 안 사진(`/image`)은 세지 않고, 관리자·게시판 관리자(`Requester.staff`)는 제한 없음. 동시에 받으면 한두 개 넘을 수 있음.
- 회원별 하루 업로드 한도(`UploadQuota`, V54 `upload_usage` 회원·날짜별 파일 수·바이트): 사이트 설정 `attachment.daily_upload_count`(기본 100개)와 `attachment.daily_upload_mb`(기본 200MB), 0이면 그 한도 없음. 웹편집기 이미지(`EditorImageService.upload`, 앱 `POST /api/v1/boards/{code}/images`도)와 첨부 파일(`AttachmentService`, 웹·앱 글쓰기·수정)을 합해 세고, 글에 남았는지와 상관없이 올린 것을 셉니다(글에서 지워도 줄지 않음). 날짜는 저장 시간대 기준. 파일을 쓰기 전 별도 트랜잭션의 UPDATE 한 번(한도 조건 포함, 동시에 올려도 넘지 않음)으로 더하고, 넘으면 429(`files` 칸, "오늘 올릴 수 있는 파일 수(100개)를 모두 썼습니다…", 용량이면 남은 용량)로 거부합니다. 비회원 업로드는 세지 않습니다. 등급별 차등·누적 총량·저장소 전체 한도는 두지 않음(사용자 결정). 30일 지난 행은 `javaboard.attachment.usage-cleanup-interval`(6시간)마다 지움, 완전 삭제 회원은 `UploadUsageMemberCleaner`. 관리자 `/admin/upload-usage`(메뉴 `upload-usage` "업로드 사용량", `UploadUsageQueryService`): 날짜를 골라 회원별 파일 수·용량(많은 순).
- multipart 한도를 넘는 요청은 CSRF를 읽기 전에 실패하므로(403) `attachments.js`가 먼저 막습니다. 감사 없음(기록 테이블이 기록).
- 구성: 첨부 파일(`domain/attachment`, `repository/attachment`, `dto/attachment`, `service/attachment`, `service/storage/LocalFiles`, 공개 `controller/board/AttachmentController`, 관리자 `controller/admin/attachment`): 게시판별 규칙은 `domain/board/BoardAttachments`(게시판 설정의 일부). 글 모듈은 저장 때 `ArticleSavedEvent`, 삭제 때 `ArticleDeletingEvent`만 발행하고 첨부 모듈이 같은 트랜잭션에서 파일 검사·저장·삭제(`AttachmentService`, 실패하면 글 저장도 롤백, 롤백된 파일은 지움). 보관 `AttachmentStore`(웹 폴더 밖, 무작위 이름, 작은 사본), 보내기·다운로드 기록 `AttachmentFileService`·`AttachmentDownloadLog`(보관 기간 설정·주기 삭제), 화면 `AttachmentQueryService`, 관리자 다운로드 기록 `DownloadLogQueryService`, 회원 완전 삭제 `AttachmentDownloadMemberCleaner`. 이미지 형식 판단 `domain/common/ImageType`은 배너 업로드와 공용

### 웹편집기 (Web editor)
- V23 `boards.content_editor`/`editor_image_max_kb`, `articles.content_format`/`content_doc`, `editor_images`; `service/editor`, `EditorImageController`, `fragments/editor :: box`, 관리자 `/admin/editor`(메뉴 `editor` "웹편집기").
- 게시판마다 본문을 TEXT(일반 텍스트, 기본) 또는 RICH(Tiptap, `BoardEditor`)로 받고, 편집기 이미지 하나의 최대 크기를 정합니다(1~100MB, 첨부 서버 한도 이하). 번들 `static/site-ui/editor.js`는 `src/main/editor`에서 만듭니다(Tiptap 3, npm 버전 고정, esbuild; `scripts/build-editor.sh`, 번들도 커밋; 다시 만들 때만 Node 필요).
- 기능(`EditorFeatures`, 설정 `editor.features`, 기본 모두 허용, `SITE_SETTING_UPDATE`): 굵게·기울임·밑줄·취소선·코드·제목·목록·인용·코드 블록·구분선·정렬·글자색 6가지·링크·이미지·유튜브. 문단·줄바꿈·목록 항목은 늘 허용, 스크립트·스타일·`on*`·`style` 속성·모르는 태그·`javascript:`/`data:` 링크·외부 이미지 주소·유튜브 밖 iframe·이미지가 아닌 업로드는 늘 금지.
- 저장: 편집기 JSON(`content_doc`)과 거기서 서버가 뽑은 글자(`content`: 검색·요약·`@NoBannedWords`/`@PlainText`/`@Size`를 `Validator.validateValue`로). 브라우저가 보낸 HTML은 쓰지 않습니다. `RichDocuments.check`가 아는 요소와 지금 허용된 기능, 검사한 속성만 남기고(한도: 글 폼에서 JSON은 본문 한도의 15배 — 기본 300,000자, `RichDocuments.MAX_JSON` 3,000,000자는 모든 문서의 상한; 노드 5,000개, 깊이 20, 이미지 50개), `render`가 볼 때마다 그때 허용된 기능으로 `Html`(이스케이프)을 거쳐 HTML을 만듭니다(끈 기능은 이미 쓴 글에서도 사라짐).
- 요소마다 `service/editor/parts`의 `DocumentNode`/`DocumentMark` 빈(레지스트리 `DocumentSchema`; 새 요소는 `EditorFeature`를 선언하면 `/admin/editor`에 나옴). 규칙: style 속성 없음(정렬과 글자색은 `text-align-*`/`text-color-*` 클래스), 링크는 절대 http(s)만(`rel="nofollow ugc noopener noreferrer"`), 이미지는 그 글에 묶인 `editor_images` 행의 id로만, 유튜브는 11자 영상 번호만 sandbox `youtube-nocookie.com` iframe으로(CSP가 허용하는 유일한 프레임).
- 편집기 이미지: `POST /boards/{code}/images`(WRITE나 REPLY가 있는 회원, RICH 게시판, 이미지 기능 허용; 내용으로 PNG·JPEG·GIF·WebP, 게시판 `editor_image_max_kb`와 서버 첨부 한도 이하; 글에 넣지 않은 이미지는 회원마다 하루 100개). 첨부처럼 저장하고(`AttachmentStore`, 게시판 너비를 넘으면 작은 사본), `ArticleSavedEvent`에서 `EditorContentService`가 그 게시판에 본인이 올린 이미지만 글에 묶고, 글에서 빠진 이미지는 저장 때, 모두는 글 삭제 때 지웁니다. 글에 넣지 않은 이미지는 하루 뒤(`EditorImageCleaner`, `javaboard.editor.cleanup-interval`)와 게시판 삭제 때(`BoardDeletingEvent`) 지웁니다.
- `GET /boards/{code}/images/{id}`: 글에 넣지 않은 이미지는 올린 사람만, 글의 이미지는 READ로(`nosniff`, sandbox CSP).
- 게시판을 TEXT로 되돌리면 RICH 글은 그대로 보이고, 고치면 안내 뒤 텍스트 글로 저장됩니다(서식·이미지 삭제). 스크립트가 없으면 텍스트 상자로 쓰고 줄마다 문단이 됩니다.
- 완전 삭제된 회원은 이미지의 올린 사람 연결만 끊습니다(`EditorImageMemberCleaner`; 글의 이미지는 그대로, 글에 넣지 않은 것은 하루 뒤 정리). 글 감사는 `ARTICLE_*` 그대로.
- 구성: 웹편집기(`domain/board/BoardEditor`·`ContentFormat`, `domain/editor`, `repository/editor`, `dto/editor`, `service/editor`(+ `parts`), 공개 `controller/board/EditorImageController`, 관리자 `controller/admin/editor`, 편집기 소스 `src/main/editor` → `static/site-ui/editor.js`): 게시판 모듈은 편집기를 모르고 `ArticleSavedEvent`·`ArticleDeletingEvent`·`BoardDeletingEvent`를 발행하며 본문 HTML은 `service/board/ArticleBodyRenderer` 구현(`EditorBodyRenderer`)에게 받음. 문서 요소는 `DocumentNode`·`DocumentMark` 빈(`DocumentSchema`), 검사·HTML 만들기는 `RichDocuments`, 허용 기능 설정 `EditorFeatures`

### 댓글 (Comments)
- 댓글 쿼리(`ArticleCommentRepository`)는 모두 게시판 id를 함께 받습니다(PostgreSQL 게시판별 파티션 하나만 읽게, DB_DESIGN "조회 규칙"). 추천·첨부도 같습니다(`ArticleCopiedEvent.sourceBoardId`).
- V10 `article_comments`, `CommentController`(`/boards/{code}/{id}/comments[/{commentId}/edit|delete]`), `CommentService`/`CommentQueryService`.
- 페이지: 글 화면은 답글이 아닌 댓글을 사이트 설정 `comment.page_size`(기본 50, 5~500, `CommentPageSize`)개씩, 사이트 설정 `comment.order`(그룹 게시판, 라디오: `oldest` 먼저 쓴 댓글부터(기본)·`newest` 최근 쓴 댓글부터, `CommentOrder`; 모든 게시판·앱 공통) 순서로, 각 댓글의 답글(늘 오래된 것부터)과 함께 보입니다(`CommentQueryService.of(…, page)`: 그 페이지 댓글 `findThreads` + 그 댓글들의 답글 `findReplies`만 읽음; 페이지가 여럿이면 댓글 수는 `countLiveOf`로 따로). 아래에 페이지 번호(`fragments/board :: pagination`, 링크는 `CommentPageLinks` — 글 목록의 `page`·`field`·`q`를 지키고 `cpage=N#comments`).
  - 댓글 하나를 가리키는 주소는 `?comment=<id>#comment-<id>`(`dto/board/PostLinks.comment`): 그 댓글(답글이면 부모)이 있는 페이지를 엽니다(`pageOf`). 댓글 쓰기·수정·비밀 전환 뒤, 알림, 내 댓글, 신고, 질문 채택이 이 주소를 씁니다. 예전 알림처럼 `#comment-<id>`만 있는 주소는 그 댓글이 이 페이지에 없으면 `site-ui/board.js`가 `?comment=`로 다시 엽니다(`data-comment-pages`).
- 2단계(`parent_id`; 답글에 단 답글도 같은 댓글 아래, `ArticleComment.replyTo`). 읽기 READ, 쓰기·답글 COMMENT(로그인), 수정은 작성자, 삭제는 작성자나 MANAGE. 일반 텍스트, 사이트 설정 `comment.max_length`(기본 2,000자, 100~20,000, 그룹 게시판, `CommentContentLimit`, 웹·앱 `CommentForm`의 `@WithinContentLimit`, 입력창 아래 글자 수). 삭제된 댓글에는 답글을 달 수 없습니다.
- 답글이 있는 댓글을 지우면 `is_deleted`로 남기고 내용을 비워 "삭제된 댓글입니다."(SHOW_TEXT) 또는 흔적 없이 숨기고 답글은 보이게(HIDE) — 게시판 설정 `boards.deleted_comment_display`. 답글이 없으면 행을 지우고, 삭제된 댓글의 마지막 답글이 지워지면 그 댓글도 지웁니다.
- 목록은 삭제되지 않은 댓글 수 "[N]". 수는 글에 저장합니다(V57 `articles.comment_count`): 댓글을 쓰면 +1, 지우면 -1(답글 때문에 "삭제된 댓글입니다."로 남아도 빠짐), 복사·이동한 글은 옮긴 댓글을 한 번 셉니다(`ArticleRepository.addComments`·`recountComments`; 엔티티 저장으로는 바뀌지 않게 `updatable = false`). 그래서 목록·홈·마이페이지·사이트 검색은 댓글을 세지 않습니다(`CommentCountTest`). 거부된 폼은 플래시(`commentError`, `commentDraft`, `commentParent`, `commentEditing`)로 글로 돌아갑니다. 댓글 폼은 `fragments/board :: commentForm`, `site-ui/board.js`의 `button[data-toggle]`로 엽니다.
- 감사 `COMMENT_CREATE`/`UPDATE`/`DELETE`(대상 댓글 id, `article=`, `parent=`, 행이 남으면 `kept=replies`, 관리자 삭제 `moderated=true`). 내용은 기록하지 않습니다.

### 게시판 스킨 (Skins)
- V33 `boards.skin`(기본 `basic`), `service/board/skin`. 스킨은 코드에만 있고 올리지 않습니다. 목록 모양과 그 스킨의 기능만 바꾸고 글·쓰기·권한 규칙은 같습니다.
- `BoardSkins`가 `BoardSkin` 빈을 `@Order`(관리자 선택 순서)로 모읍니다. 8종: 기본 `basic`, 갤러리 `gallery`, Q&A `qna`, 1:1 문의 `inquiry`, 상담 문의 `guest_inquiry`, 중고장터 `market`, 구인 `jobs`, 한줄 `oneline`. 대화상자의 "스킨"에서 스킨이 아닌 값은 400 "스킨을 다시 고르세요.", 없어진 스킨 값은 기본으로 보입니다.
- `board/list.html`이 화면 틀을 두고 스킨 조각을 넣습니다(`th:replace="~{__${skinList}__}"`, 이름은 코드에서만). 스킨을 고르면 권장 설정이 채워지고(`BoardSkin.suggestedSettings`, 스킨 선택지의 `data-settings`, `boards.js`; 저장 전에 바꿀 수 있음), 꼭 필요한 설정은 저장 때 확인합니다(`BoardSkin.requireSettings`, 400).
- 갤러리: 공지는 위에 줄로, 글은 카드(휴대폰 2·태블릿 3·PC 4칸)로 첫 그림 — 첫 이미지 첨부, 없으면 글의 첫 편집기 이미지(먼저 올린 것), 없으면 빈 그림 — 과 제목(답글·댓글·N 표시), 레벨·닉네임, 날짜. 그림은 READ가 필요해 LIST만 있으면 빈 그림입니다. 그림은 따로 작은 사본이 아니라 게시판 너비 이미지입니다.
- 게시판에 글이 있는데 스킨을 바꾸는 것은 막지 않습니다. 새 스킨이 같은 여분 칸을 다르게 읽을 수 있으니 주의합니다.

### 스킨 여분 칸 (Skin fields)
- V44 여분 칸; `domain/board/ExtraColumn`, `ArticleExtras`, `service/board/skin/SkinField`, `SkinFields`, `fragments/skin.html`.
- 글마다 자기 값을 두는 스킨(중고장터 상태, Q&A, 구인 정보)은 `BoardSkin.fields()`에 선언합니다 — `SkinField.text`/`number`/`date(name, label, column)`와 `mandatory()`, `maxLength(n)`(255 이하, 기본 100), `choices(...)`, `range(min, max)`(숫자, 기본 0 이상), `matching`. 저장 칸: 텍스트 `TEXT_1..5`(`articles.extra_1..5`), 정수 `NUMBER_1..2`(`extra_num_1..2`, 정렬·범위용), 날짜 `DATE_1`(`extra_date_1`). 한 스킨의 이름과 칸은 겹치면 안 됩니다(`BoardSkins`가 기동을 멈춤).
- 글 폼은 제목 아래에 칸을 보이고(`extras[name]`, 숫자는 쉼표 허용, 날짜는 날짜 선택; 등록하지 못한 글에도 남음), 서버는 저장 때(`ArticleSavedEvent`, 같은 트랜잭션) 필수·목록·길이·제어 문자·금지어·숫자 범위·날짜를 검사합니다(칸 옆 409, 저장 안 함). 글 화면은 정한 값을 제목 아래 보입니다(숫자는 천 단위 쉼표). 목록에 보일지는 스킨의 목록 조각이 정합니다.
- 선언하지 않은 칸은 그대로 둡니다. 복사·이동은 두 게시판의 스킨이 같을 때만 값을 두고 아니면 비웁니다. 스킨은 게시판마다 칸을 좁힐 수 있습니다(`BoardSkin.fields(Board)`, 예: Q&A 포인트는 포인트가 켜졌을 때만, 게시판 한도 안에서).
- **규칙:** 글마다 값이 필요한 스킨은 먼저 여분 칸을 씁니다. 새 칸은 여분 칸이 못 담는 것만(DB가 지켜야 하는 FK, 글마다 여러 값 → 자기 테이블, 더 많은 정렬용 숫자·날짜). FK 없이 둔 id(Q&A 채택 댓글)는 행이 없어도 견뎌야 합니다. 개인정보 칸(예: 구인 연락처)은 비회원에게 숨기고 회원 완전 삭제 때 비워야 합니다(`MemberDataCleaner`).

### 스킨 설정 (Skin settings)
- `boards.skin_options`, `service/board/skin/SkinOption`, `SkinOptionValues`, `SkinOptionsService`. 게시판마다 값(수수료, 한도)이 필요한 스킨은 게시판 칸을 더하지 않고 `BoardSkin.options()`에 `SkinOption.number(name, label, min, max, default)`로 선언합니다.
- `name=value` 줄로 저장하고, 없거나 모르거나 범위를 벗어난 값은 기본값으로 읽습니다(`BoardSkin.optionValues(board)`).
- 설정을 선언한 스킨의 게시판에는 게시판 관리에 "스킨 설정" 버튼이 생깁니다(`BoardSkins.withOptions`, 대화상자 `#skin-options-dialog`, `admin/boards-ui/board-skin-options.js`, `<template>`에서 설정마다 숫자 칸). `GET`/`PUT /api/admin/boards/{id}/skin-options`(`{"values":{name:value}}`, 선언한 설정 모두 범위 안, 모르는 이름은 400, 설정 없는 스킨은 409), 감사 `BOARD_SKIN_OPTIONS_UPDATE`(`skin=`, 값). 이전 스킨의 값은 남지만 읽지 않습니다.
- **규칙:** 스킨의 게시판별 값은 먼저 스킨 설정에 둡니다.

### Q&A 게시판 (Q&A boards)
- 스킨 `qna`, `QnaBoardSkin`, `service/board/qna/{QnaRewards, QnaAnswerService}`, `QnaController`, `board/skins/qna.html`(기본 목록 + `rowBadges`). 스킨 설정: 채택 수수료(%) `feePercent`(0~100, 기본 10), 최소·최대 포인트 `minReward`/`maxReward`(기본 10 / 10,000).
- 포인트가 켜져 있으면 글 폼에 "포인트"(걸 포인트, `extra_num_1`, 선택, 게시판 한도 안). 글을 올리면 작성자에게서 묶어 두고(`QNA_HOLD`, 모자라면 칸 옆에 거부·저장 안 함), 다른 사람의 댓글이 없고 채택 전일 때만 고쳐 바꿀 수 있습니다(아니면 409 "답변이 달린 질문은 포인트를 바꿀 수 없습니다.").
- 채택: 작성자가 댓글 아래 "채택"(확인, `POST /boards/<code>/<id>/answer` `commentId`)으로 다른 회원의 살아 있는 댓글 하나를 한 번만(409 "이미 답변을 채택했습니다" / "내 댓글은 채택할 수 없습니다" / "삭제된 댓글은 채택할 수 없습니다", 댓글 위에 표시; 다른 사람은 403). 답변자는 걸린 포인트에서 수수료를 빼고 내림한 만큼 받습니다(`QNA_REWARD`, `QnaBoardSkin.payout`; 수수료는 사라짐). 댓글 id는 `extra_num_2`, 감사 `QNA_ANSWER_CHOOSE`(게시판 로그, 대상 댓글, `article=`, `reward=`, `paid=`).
- 채택된 댓글은 "채택된 답변"(받은 포인트), 목록은 포인트(`300P`)나 "채택 완료". 포인트가 꺼져 있으면 칸이 숨고 채택해도 주지 않습니다.
- 채택 전 질문을 지우면(게시판 관리자도) 묶은 포인트를 돌려줍니다. 채택된 질문은 작성자가, 채택된 댓글은 답변자가 지울 수 없고(409), 게시판 관리자는 지울 수 있으며 돌려주지 않습니다. Q&A 게시판으로의 복사는 아무것도 묶지 않고(포인트·채택 비움), 이동은 묶은 포인트를 새 글로 옮깁니다.
- 아직 없음: 채택된 답변자에게 알림(새 알림 종류는 `ck_notifications_type`을 넓히는 마이그레이션 필요), 답이 없는 질문의 포인트 돌려주기.

### 1:1 문의 게시판 (1:1 문의 boards)
- V40 `boards.list_scope` ALL/OWN(`domain/board/ListScope`, 대화상자 "목록 범위" 전체/본인 글만), 스킨 `inquiry`(`InquiryBoardSkin`, `board/skins/inquiry.html`). 스킨을 고르면 항상 비밀글, 본인 글만, 추천·비추천·신고·스크랩 끔이 채워집니다.
- 본인 글만이면 회원은 공지와 자기 글만 봅니다(목록·글 수·페이지 `ArticleQueryService.list`, 이전·다음 글 없음, 답글 없음 `ArticleQueryService.canReply`). 비회원이 목록을 열면 `/login`. 관리자·게시판 관리자는 모두 봅니다. 남의 글은 다른 곳에도 나오지 않습니다: 홈 최근 글·위젯은 이런 게시판을 빼고(`ArticleRepository.findRecent`, `BoardHomeService`), 게시판·사이트 검색은 자기 글만(`ArticleTextMatch.visibleTo`, `BoardMenu.Item.everyPost`).
- 답변은 관리자·게시판 관리자의 댓글이고 거기서는 비밀이 되지 않아(`CommentService.write`) 문의한 회원이 보고 댓글 알림을 받습니다. 목록에 "답변 대기"/"답변 완료"(작성자가 아닌 사람의 살아 있는 댓글, `CommentQueryService.answered`). 답변이 달리면 작성자는 고칠 수 없습니다(409 "답변이 달린 문의는 수정할 수 없습니다.", `ArticleService.requireEditable`; 지우기는 원래 불가).

### 상담 문의 게시판 (상담 문의 boards)
- 스킨 `guest_inquiry`, `GuestInquiryBoardSkin`, `service/board/inquiry/{GuestInquiryService, GuestInquiryRetention}`, `GuestInquiryController`, `board/contact.html`(목록은 1:1 문의와 같음).
- 비회원(게시판에 WRITE가 있는 레벨 1)과 회원이 게시판 전용 폼 `/boards/<code>/contact`(로그인 없이 열림, Turnstile WRITE)로 문의합니다: 제목, 이름(`extra_1`, 30자), 연락처(`extra_2`, 010-1234-5678 같은 전화번호나 이메일, 100자, `SkinField.matching`), 내용(`fragments/board :: contentBox`, 일반 텍스트), 약관 `inquiry` "상담 문의 개인정보 수집·이용 동의"(`PolicyConsent.FORM`, `/admin/policies`에서 씀; 본문이 없으면 "지금은 문의를 받을 수 없습니다"와 409). 숨긴 `website` 칸에 값이 오면 로봇으로 보고 조용히 버립니다.
- `ArticleService.write`로 저장합니다(비회원·회원 작성 제한, 금지어, 감사 `ARTICLE_CREATE` `visitor=true` — 이름·연락처 없음). 늘 비밀글이고 동의는 `extra_3`(`agreed=<instant>, policy=<본문 바뀐 날>`).
- 보낸 뒤에는 "문의가 접수되었습니다…"만 보입니다. 비회원은 목록을 열면 폼으로 가고 문의를 다시 볼 수 없고, 회원은 이름이 닉네임으로 시작하며 자기 문의를 봅니다. 게시판 관리자는 목록과 글을 읽고(작성자는 `이름 (비회원)`, `BoardSkin.guestName`) 댓글로 답합니다.
- 일반 쓰기·답글·수정 화면은 404(`BoardSkin.writeForm`, `usesPostForm`). 이 스킨은 목록 범위 본인 글만·비밀글 항상일 때만 저장됩니다(400).
- 스킨 설정 보관 일수 `retentionDays`(30~3650, 기본 365): 지난 문의는 댓글과 함께 `javaboard.inquiry.cleanup-interval`(기본 6시간)마다 지웁니다(`ArticleService.purge`, 감사 없음).
- 아직 없음: 새 문의를 관리자에게 알림(새 알림 종류 마이그레이션 필요), 보낸 문의 고치기.

### 중고장터 게시판 (중고장터 boards)
- 스킨 `market`, `MarketBoardSkin`, `service/board/market/{MarketStatus, MarketTrades}`, `MarketController`, `board/skins/market.html`(글 머리 아래 `BoardSkin.postFragment`, 목록은 기본).
- 거래 상태는 글의 `extra_1`(비면 판매중, 보류 `HOLD`, 완료 `SOLD`, 미판매 `UNSOLD`; 폼으로는 정하지 않음), 제목 뒤에 보입니다(`rowBadges`, 판매중 제외).
- 글쓴이나 게시판 관리자가 글 화면에서 바꿉니다(`POST /boards/<code>/<id>/market-status` `status`; 다른 사람 403, 다른 스킨 404). 보류는 공개 그대로이고 판매중으로 되돌립니다. 완료·미판매는 거래를 끝내 되돌릴 수 없습니다(확인 뒤, 이후 변경은 409 "거래가 끝난 글은 상태를 바꿀 수 없습니다.", 버튼 위에 표시).
- 끝나면 글이 비밀이 되어 글쓴이, 게시판 관리자, 그 글에 댓글을 단 회원(열려 있을 때만 댓글 가능)만 봅니다(`BoardSkin.showsSecretTo`, `SecretReaders`; 이미지·파일·댓글·추천도). 포인트가 켜져 있고 게시판 글쓰기 포인트가 음수이면 쓴 포인트의 일정 비율(스킨 설정 마감 환급 비율(%) `refundPercent`, 0~100, 기본 50, 내림)을 글마다 한 번 돌려줍니다(`MARKET_REFUND`). 감사 `MARKET_STATUS_CHANGE`(게시판 로그, `from=`, `status=`, `refund=`).
- 끝난 거래는 고쳐도 비밀로 남습니다(작성자 선택 게시판이어도). 글쓴이가 지우면 환급을 회수합니다(지우기는 원래 쓰기 비용을 돌려줌). 가격 칸은 없습니다(한 글에 여러 물건).
- 아직 없음: 거래가 끝날 때 댓글 단 회원에게 알림, 댓글 단 회원의 사이트 검색에 끝난 거래 보이기.

### 구인 게시판 (구인 boards)
- 스킨 `jobs`, `JobBoardSkin`, `service/board/jobs/JobPostings`, `JobController`, `board/skins/jobs.html`, `board/closed.html`(목록은 기본).
- 글마다 필수 마감일(`extra_date_1`, `SkinField.date`). 새 글 폼은 게시판 기본 구인 기간(스킨 설정 `defaultDays`, 1~365, 기본 28, `BoardSkin.startingExtras`) 뒤 날짜로 시작합니다. 새 글은 오늘 이전 불가, 365일 넘게 뒤도 불가(칸 옆 409).
- 글쓴이나 게시판 관리자가 "마감"(확인, `POST /boards/<code>/<id>/close`, `extra_1` = `CLOSED`, 되돌릴 수 없음, 감사 `JOB_CLOSE`; 다른 사람 403, 다른 스킨 404)으로 바로 닫습니다.
- 마감했거나 마감일이 지난(서비스 시간대; 고쳐서 날짜를 옮기면 다시 열림) 글은 글쓴이, 게시판 관리자, 댓글 단 회원만 내용을 봅니다. 다른 사람은 `board/closed.html`(제목, 글쓴이, 시각과 "마감된 공고입니다." 또는 "기간이 지난 공고입니다.", `BoardSkin.closedNotice`)을 보고, `SecretReaders`가 `ClosedPostException`으로 막아 파일·이미지·댓글·추천도 닫히며 사이트 검색에 본문 조각이 나오지 않습니다. 목록은 제목 뒤에 `~M.d`, "마감" 또는 "기간 만료".
- 아직 없음: 마감 글 다시 열기, 마감 전 알림.

### 한줄 게시판 (한줄 boards)
- 스킨 `oneline`, `OneLineBoardSkin`, `board/skins/oneline.html`. 글은 한 줄 텍스트(100자 이하 `OneLineBoardSkin.MAX_LENGTH`, 제목과 본문에 같이 저장)이고 목록 위 상자에서 씁니다(`POST /boards/<code>/lines`, `OneLineController`, Turnstile 글쓰기).
- 글쓴이는 자기 줄에서 고치고("수정"이 그 줄의 폼을 엶, `site-ui/board.js`; `POST /boards/<code>/lines/<id>`, 목록 페이지 유지), 글쓴이나 게시판 관리자가 그 자리에서 지웁니다(일반 `/delete`, 확인 뒤).
- 글 화면이 없습니다(`BoardSkin.postPages()` false): 목록에 글쓰기 링크가 없고, 쓰기·답글·수정 화면은 404, 글 링크(검색·알림·최근 글)는 목록의 `#line-<id>`를 엽니다. 거부된 줄(빈 줄, 너무 김, 제어 문자, 금지어, 작성 제한)은 이유와 글을 보낸 상자 옆에 돌려줍니다(플래시 `lineError`, `lineText`, `lineEditing`). 댓글·답글은 없습니다.
- 권장 설정: 텍스트 편집기, 비밀글 끔, 전체 목록, 30개씩, 첨부·투표·추천·신고·스크랩·인기글 끔.

### 글쓰기 양식과 안내문 (Write templates and post notices)
- V45 `boards.write_template`·`write_template_enabled`·`post_notice`·`post_notice_position`, `service/board/text/{BoardWriteTextService, WriteTemplates}`, `dto/board/{BoardWriteTexts, PostNotice}`. 게시판 관리의 "양식" 버튼(대화상자 `#write-texts-dialog`, `board-write-texts.js`, `GET`/`PUT /api/admin/boards/{id}/write-texts`, 감사 `BOARD_WRITE_TEXTS_UPDATE` — 길이만, 글은 기록하지 않음).
- 줄바꿈이 있는 일반 텍스트: 양식 5,000자, 안내문 3,000자 이하. 글 없이 켜면 400.
- 글쓰기 양식: 켜져 있으면 새 글의 본문 칸이 양식으로 시작합니다(`WriteTemplates.startingContent`; 웹편집기는 문단으로; 상담 문의 폼도). 답글·수정은 아닙니다. 글은 보낸 그대로 저장하고, 새 첫 글의 본문이 양식 그대로면(공백·줄바꿈 무시) 본문 칸 옆에 "양식의 빈 곳을 채워 주세요."(409, 저장 안 함; 편집기가 본문을 정한 뒤 검사, `EditorContentService.ORDER`).
- 안내문: 글 위(TOP, 위 이미지 앞)·아래(BOTTOM, 아래 이미지 뒤)·둘 다(BOTH)·안 보임(NONE). 글에 저장하지 않아 바꾸면 모든 글에 바로 반영됩니다. 웹 주소는 링크(새 탭, `rel=noopener nofollow ugc`), 나머지는 글자(`fragments/board :: postNotice`). 글 화면이 없는 한줄 게시판에는 보이지 않습니다.
- 기간·기기·통계가 필요한 광고는 배너로 합니다(글 위·아래 배너 위치는 다음 후보).

### 최신글 스킨 (Latest-post skins)
- V36 `boards.latest_skin`(기본 `basic`), `service/board/skin`. 홈 화면 게시판 위젯마다 목록 스킨과 따로 고릅니다(대화상자 "최신글 스킨"; 아닌 값은 400 "최신글 스킨을 다시 고르세요.", 없어진 값은 기본).
- `LatestSkins`가 `LatestSkin` 빈을 `@Order`로 모읍니다: 기본 `basic`(제목·날짜 줄, 5개), 갤러리 `gallery`(그림 카드 2칸, 제목·표시, 4개). `BoardHomeService`가 위젯마다 스킨 조각과 추가 값을 주고, `index.html`이 위젯 틀(게시판 이름, 더보기)과 `~{__${widget.fragment}__}`(코드에서만)를 둡니다. 갤러리 그림은 `ArticleThumbnails`, 갤러리 목록처럼 READ가 필요합니다.
- 맨 위 최근 글은 게시판마다 최신 N개를 따로 읽어 합칩니다(`ArticleQueryService.recent`, `ArticleRepository.findRecent(게시판)`): 여러 게시판을 한 쿼리로 정렬하면 PostgreSQL이 그 게시판들의 글을 모두 읽어 정렬했습니다(부하 테스트: 글 30만에서 0.1~0.5초, 새 글로 캐시가 비워질 때마다).
- 홈 캐시(`HomeCache`): 위젯 내용(게시판·READ 여부·글 수마다)과 맨 위 최근 글(보는 사람이 볼 수 있는 게시판 묶음마다)을 서버 메모리에 사이트 설정 `home.cache_minutes`(기본 10분, 0이면 두지 않음, 0~1440)만큼 둡니다. 행은 보는 사람 없이 만들어 모두에게 같고(비밀글 표시는 목록 규칙 그대로), 그 게시판의 글 쓰기·수정·삭제·복사·이동, 공지·비밀 전환(`ArticleFlagsChangedEvent`), 댓글 쓰기·삭제, 게시판 설정 저장·삭제가 커밋되면 그 게시판 것을 바로 버립니다. 비어 있는 위젯들은 한 번에 다시 읽습니다(`ArticleQueryService.recentPerBoard`: 게시판마다 최신 N개, 작성자는 모두 합쳐 한 번, 댓글 수는 글에 저장된 값). 서버가 여러 대면 다른 서버의 변경은 그 시간 안에 반영되고, DB를 직접 고치면 시간이 지나야 보입니다. 조회수·새 글 표시는 최대 그 시간만큼 늦습니다.
- `BoardSkins`와 `LatestSkins`는 `SkinRegistry`(선택 순서, 기본값, 400 검사)를 공유하고, `BoardSkinChoices`가 저장 때 둘 다 확인합니다.

---

## 6. 작성 제한 (Writing limits)
- 도배 방지. 설정 그룹 작성 제한(`service/posting/PostingSettings`)을 `PostingLimits`가 글·답글·댓글·쪽지 저장 전에 확인하고, 넘으면 429와 걸린 규칙·기다릴 시간으로 거부하며 폼에 쓰던 내용을 남깁니다(`FormErrors.shownOnForm`). 게시판 관리자(그 게시판)와 관리자 계정은 제한하지 않습니다.
- 여러 시간 창 규칙을 한 줄에 하나 "기간 개수"로 적고 모두 함께 적용합니다(`RateRule`, 단위 초·분·시간·일 `service/settings/DurationText`, 최대 10개, 1초~30일, 비우면 없음). 글(답글 포함)과 댓글을 따로: `posting.<article|comment>_limits`(회원, 회원 id 기준으로 모든 게시판 합산), `_new_member_limits`(새 회원, 회원 규칙에 더해), `_visitor_limits`(비회원 IP마다), `_visitor_total_limits`(비회원 전체, IP를 바꾸는 공격 대비).
- `board_audit_logs`(V31 인덱스)로 세므로 지운 글도 세고, 다시 로그인하거나 서버가 여러 대여도 같습니다. 완전 삭제된 회원의 행(회원 없음, 상세 "username=…")은 비회원으로 세지 않습니다. 비회원 규칙은 비회원이 쓸 수 있는 곳(상담 문의 등)에 적용됩니다.
- 새 회원: `posting.new_member_days`(가입 뒤 새 회원인 일수, 0 = 없음; 관리자가 등록한 회원도). 가입 뒤 쓰기까지 기다림: `posting.article_wait`, `posting.comment_wait`, `posting.message_wait`("0" = 바로, 예: "30분", "1일"). 새 회원의 24시간 쪽지: `posting.new_member_message_daily_limit`(이 값과 `message.daily_send_limit` 중 작은 것).
- 처음 값: 회원 글 `1분 3`·`1시간 20`·`1일 50`, 댓글 `1분 10`·`1일 200`; 새 회원(3일) 글 `10분 1`·`1일 5`, 댓글 `1분 3`·`1일 30`, 쪽지 5; 비회원 IP마다 글 `10분 1`·`1일 5`, 댓글 `1분 2`·`1일 20`; 비회원 전체 글 `1시간 30`, 댓글 `1시간 100`; 기다림 없음. 테스트는 제한 없이 시작합니다(`javaboard.posting.default-limits=false`).

---

## 7. 포인트와 출석

### 포인트 (Points)
- V29, V30. 설정 `point.enabled`(그룹 포인트, `service/point/PointSettings`)로 켭니다. 끄면 적립·차감·읽기 거부가 모두 없고, 관리자 지급과 만료는 동작합니다.
- 설정: `point.login`(로그인, 저장 시간대 하루 한 번, 관리자 계정 포함; 로그인이 커밋된 뒤 별도 트랜잭션이라 로그인을 막지 않음), `point.message_send`(받는 사람마다; 나에게 보낸 쪽지는 적립 없음, 하루 `point.message_daily_limit`통까지; 음수는 나에게 보내는 것까지 모든 쪽지의 사용료이고 모자라면 쪽지를 보내지 않음), `point.expire_days`(0 = 무기한; 적립·지급한 포인트가 그 일수 뒤 만료, 바꾸면 그 뒤 적립분부터), `point.comment_article_days`(기본 90, 0 = 제한 없음; 쓴 지 그 일수가 지난 글(답글은 답글 자신의 작성 시각)에 단 댓글은 게시판의 댓글 포인트를 적립하지 않음, 음수 사용료는 그대로 냄).
- 게시판 포인트: 게시판마다 `board_point_settings`(행 없음 = 끔), 게시판 관리의 "포인트" 버튼(`GET/PUT /api/admin/boards/{id}/points`, 메뉴 `boards`, 감사 `BOARD_POINT_UPDATE`; 게시판 삭제 때 `BoardDeletingEvent`로 지움).
  - 글·답글 쓰기(`ArticleSavedEvent`), 댓글 쓰기(`CommentWrittenEvent`): 한 번 적립. 음수인데 모자라면 거부(글·댓글을 저장하지 않음). 댓글은 `CommentWrittenEvent.articleCreatedAt`이 `point.comment_article_days`보다 오래되면 적립하지 않습니다(`PointSettings.tooOldToEarnByComment`).
  - 읽기(`service/board/ArticleReading`의 `ArticleOpeningEvent`, 글 화면과 첨부 이미지·받기·원본): 회원·글마다 한 번(다시 읽으면 무료). 음수인데 모자라거나 비회원이면 403(로그인 안내). 작성자·게시판 관리자·관리자는 무료.
  - 작성자가 자기 글을 지우면(`ArticleDeletingEvent.byAuthor`) 쓰기로 받은 것과 그 아래 자기 댓글로 받은 것을 회수하고 게시판의 "글 삭제" 점수를 더합니다. 자기 댓글을 지우면(`CommentDeletingEvent`) 받은 것을 회수하고 "댓글 삭제" 점수. 게시판 관리자가 남의 것을 지우면 아무것도 회수하지 않습니다. 회수는 포인트가 켜져 있으면 게시판 포인트를 그 사이 꺼도 적용됩니다.
- 장부(`service/point/PointLedger`, `users.points`와 `point_histories`를 쓰는 유일한 곳): 회원 행을 잠급니다. 적립은 먼저 음수 잔액을 갚고 나머지를 `remaining_points`에 둡니다. 사용은 먼저 만료되는 항목부터(무기한은 마지막). 회수·삭제 점수·관리자 차감으로 잔액이 음수가 될 수 있습니다. 내역은 적립/사용/만료/조정/취소와 잔액(`balance_after`)을 남기고 지우지 않습니다(회원 완전 삭제 때만). 한 번만 생기는 변동(로그인 날, 글의 쓰기·읽기·삭제, 댓글, 쪽지)은 `point_once`로 유일하게 지킵니다(`point_histories`는 파티션이라 유일 키를 둘 수 없음). 회수는 그 사유·대상에서 회원이 아직 가진 만큼의 `CANCEL` 항목입니다.
- 만료: `PointExpiry`가 저장 시간대 매일 00:05(`javaboard.point.expire-cron`)에 회원마다 한 트랜잭션으로 기한이 된 항목을 만료 처리하고 남은 양을 `EXPIRE` 항목으로 뺍니다.
- 관리자 "포인트"(`/admin/points`, 메뉴 `points`, 그룹 회원): 모두의 내역 최신순, 정확한 아이디·게시판 필터, 준·뺀 합계와 회원 잔액. "포인트 지급"은 한 회원에게 사유와 함께 줍니다(음수는 뺌; `POST /api/admin/points/grants`, 감사 `POINT_GRANT`는 `points=<n>`만, 사유는 기록하지 않음). 회원에게 알림이 갑니다(`NotificationType.POINT`, "관리자", 링크 `/my/points`).
- 회원 쪽: `/my/points`(잔액, 30일 안에 만료될 양, 내역; 관리자 계정도 여는 유일한 `/my` 화면, `SecurityConfig`), 사이드바 카드와 마이페이지의 잔액 링크(`fragments/point :: link`, `PointAdvice`의 `memberPoints`, 포인트가 켜졌을 때만).
- 포인트 정책(`/policies/points`, `PointPolicyPage`, `PointPolicyPageController`, 템플릿 `point-policy.html`): 포인트가 켜졌을 때만 푸터에 "포인트 정책" 링크가 붙고, 꺼지면 링크가 없고 404입니다. 내용은 지금 설정에서 바로 만듭니다(따로 쓰는 글 없음). 절은 `service/point/policy`의 `PointPolicySection` 빈(`order` 순): 기본(`EverydayPointPolicy`: 로그인, 쪽지, 만료, 관리자 지급), 게시판(`BoardPointPolicy`: 보는 사람이 목록을 볼 수 있는 게시판 중 포인트를 켠 곳의 0이 아닌 항목만, `BoardPointSettingsService.allRules`; 댓글 적립이 있는 게시판이 있고 `point.comment_article_days`가 0이 아니면 오래된 글 댓글 안내 한 줄), 출석체크(`service/attendance/AttendancePointPolicy`, 출석체크가 켜졌을 때만, `AttendancePage.Rules` 문구 재사용). 앱 API는 아직 없습니다.
- 관리자 계정도 회원처럼 포인트를 받고 씁니다(로그인·글·댓글·출석). 작은 사이트는 관리자를 회원처럼 운영해서이며, 나눠야 하는 사이트는 고쳐 씁니다.

### 출석체크 (Attendance)
- V37 `attendance_checks`, `service/attendance`. `/attendance`(설정 `attendance.enabled`(그룹 출석체크)가 켜져 있으면 사이드바 바로가기 아이콘 줄(`fragments/quick-icons`, 다른 부가기능 아이콘도 이 줄에 더함), 꺼지면 404). 달력(저장 시간대, 일요일부터)에 회원이 출석한 날을 표시합니다.
- 회원과 관리자 계정이 하루 한 번 덕담(`attendance.greeting_length` 코드 포인트 이하 — 이모지 1자, 앞뒤 공백 제외, `@PlainText`, 글·댓글 금지어 목록; Turnstile 쓰기)을 쓰면 출석합니다.
- 포인트 = 무작위 `min_points..max_points`, 쓴 글자 수가 서버가 제출 때 뽑은 길이(1..제한)와 같으면 × `multiplier`, + 그날 순번의 선착순 보너스(`arrival_bonuses`, 쉼표 목록, n번째가 n등), + 연속 `streak_days`일마다 `streak_bonus`(0 = 끔). `ATTENDANCE` 장부 항목 하나로 줍니다. 순번은 지운 것까지 그날 행으로 셉니다(유일 `(check_date, arrival_rank)`, 겹치면 재시도).
- 포인트가 꺼져 있으면 출석할 수 없습니다(`AttendanceRules.requirePointsOn`, 409 "포인트 설정이 되지 않아서 출석을 할 수 없습니다. 관리자에게 포인트 설정을 요청하세요"). 화면은 폼 대신 같은 안내(`.attendance-points-off`)와 달력·랭킹·덕담을 보입니다.
- 화면 배치(두 방식 같음): 위에 세 칸(작은 달력과 오늘 출석 수, 출석하기(폼 또는 오늘 결과), 명예의 전당), 그 아래 "출석체크 방법", 맨 아래 고른 날의 출석 목록.
- "출석체크 방법"(포인트가 켜졌을 때만, 덕담 방식): 기본 범위, 글자 수 맞히기(배수가 1보다 클 때), 선착순(`AttendancePage.Rules.arrivalText`, 같은 이웃 순번은 "4~10등 10점"처럼 묶고 0은 뺌), 연속 출석, 합산, 주간 랭킹, 지우면 회수.
- 덕담은 최신순(`page_size`), 누구나 봅니다. 작성자는 고칠 수 없고 지울 수만 있습니다(`POST /attendance/{id}/delete`, 회원 로그 `ATTENDANCE_DELETE`): 포인트를 회수하고(음수 가능), 그날은 다시 출석할 수 없고, 연속이 끊기며, 랭킹에서 빠지고, 순번은 다음 사람에게 넘어가지 않습니다.
- 명예의 전당(주간 랭킹, 월~일, 저장 시간대): 출석 포인트 → 출석일 → 먼저 온 순 10명. 가위바위보면 이번 주 같은 결과가 가장 길게 이어진 순(회원마다 가장 긴 것, 같으면 먼저 온 순, "9연 무").
- 목록은 고른 날(달력의 날짜를 누름, 기본 오늘, `?date=yyyy-MM-dd`, 오늘 뒤는 오늘)의 출석을 출석 순서(순번)대로 `attendance.page_size`개씩 보입니다(순번, 닉네임, 덕담·한마디, 포인트, 가위바위보면 손과 결과·연속). 달력 아래에 오늘 출석 회원 수(가위바위보면 승·무·패 수).
- 출석 방식(`attendance.mode`, `AttendanceRpsSettings`, 사이트 설정 "출석체크" 그룹): `greeting`(덕담, 기본) 또는 `rps`(가위바위보). 같은 `/attendance`·같은 표(`attendance_checks`, V65 칸)·같은 포인트 장부(`ATTENDANCE`)·지우기·관리자 화면을 씁니다.
  - 가위바위보: 손(`hand` = ROCK·SCISSORS·PAPER)과 한마디(`attendance.rps.min_length`~`max_length`자, 덕담과 같은 금지어·`@PlainText`; 관리자가 `attendance.rps.phrases`에 10개까지 보기를 두면 고르거나 직접 씀)를 내면 서버가 그때 손을 뽑습니다(`AttendanceRpsRules`). 포인트 = 결과의 범위(`attendance.rps.win_points`·`draw_points`·`lose_points`, "최소-최대") 중 무작위 + 같은 결과가 날마다 이어진 날수에 맞는 부가 포인트(`attendance.rps.win_bonus`·`draw_bonus`·`lose_bonus`, "일수:포인트"를 쉼표로, 그 날수가 된 날에만). 어제 출석(지우지 않은)과 결과가 같으면 이어지고, 아니면 1부터. 배수·선착순 보너스는 없습니다.
  - 두 방식 공통(`AttendanceLimits`): 출석 시간(`attendance.hours` "시:분-시:분", 서비스 시간대, 비우면 하루 종일; 밖이면 409와 폼 대신 안내), 한 IP 하루 한 번(`attendance.ip_once`, 기본 끔; IP는 저장하지 않고 그날 날짜와 IP의 해시만 `ip_hash`에 두었다가 저장 시간대 매일 00:07 `AttendanceIpPurge`가 지난 날 것을 지움).
  - 포인트 정책 화면의 출석체크 절도 방식에 맞게 바뀝니다(`AttendancePointPolicy`).
- 관리자 "출석체크"(`/admin/attendance`, 메뉴 `attendance`, 그룹 회원): 설정(`PUT /api/admin/attendance/settings`, `SettingChanges`로 저장)과 하루의 행(지운 것 포함). 관리자가 덕담을 지우면(`DELETE /api/admin/attendance/{id}`, `ATTENDANCE_ADMIN_DELETE`) 포인트는 회수하지 않습니다.

---

## 8. DB 파티션 (Database partitions)
- 글 테이블(`articles`, `article_comments`, `article_votes`, `article_attachments`)은 게시판별, 기록(감사 네 테이블, `visit_logs`, `search_logs`, `attachment_downloads`, `point_histories`, `error_logs`, `not_found_logs`, MCP 호출 통계 `mcp_usage`)은 월별입니다(V26, V30, V48, V64, `db/vendor/postgresql`; 생성 규칙은 `docs/DB_DESIGN.md` "DB 생성 규칙: 파티셔닝"). H2(테스트)에는 파티션이 없어 화면이 비어 있습니다.
- `service/partition`: `PartitionedTables`가 카탈로그에서 파티션 테이블을 읽고, `BoardPartitions`가 `BoardCreatedEvent`/`BoardDeletingEvent`에 게시판 파티션을 만들고 지우며, `MonthlyPartitions`가 이번 달과 앞으로 12개월을 만들어 둡니다(기동 때와 매일). 감사 로그 네 테이블·검색 기록·다운로드 기록은 `LogRetention`이 매월 15일에 보관 기간이 지난 달을 지웁니다("감사 로그" 절). 글에 딸린 새 행은 글의 `board_id`를 씁니다(V25). 새 파티션 테이블은 마이그레이션만 있으면 됩니다.
- 관리자 "DB 파티션"(`/admin/partitions`, 메뉴 `partitions`, 슈퍼 관리자만, 그룹 관리자; `controller/admin/partition`, `PartitionAdminService`, `DELETE /api/admin/partitions/{table}/{yyyyMM}`): 테이블마다 파티션 수와 파티션별 범위·행 수(DB 추정 `reltuples`)·크기(`pg_total_relation_size`)·상태(지난 달·이번 달·예정·게시판).
- 삭제: 월별 테이블의 지난 달(저장 시간대) 파티션만, 확인 창에서 골라 지웁니다(`MonthlyPartitions.drop`: 요청 트랜잭션에서 DETACH 뒤 DROP; 그 달 기록이 모두 영구 삭제). `PartitionDropGuard` 빈이 거부하면 409와 이유(목록에도 표시): `PointHistoryPartitionGuard`는 `remaining_points > 0`인 달을 지킵니다. 이번 달·앞으로의 달·게시판 파티션은 지울 수 없습니다. 감사 `PARTITION_DROP`(대상 파티션 이름, `rows=`, `bytes=`).
- 자동 삭제는 하지 않습니다(협의). 행 보관 기간 정리는 그대로 돕니다.
- 구성: DB 파티션(`service/partition`, 관리자 `controller/admin/partition`, `dto/partition`): 카탈로그 조회·DDL `PartitionedTables`, 게시판별 `BoardPartitions`, 월별 만들기·삭제 `MonthlyPartitions`, 관리자 화면·삭제 판단·감사 `PartitionAdminService`(슈퍼 관리자 전용 메뉴), 모듈별 삭제 거부 `PartitionDropGuard`(포인트 내역은 `service/point/PointHistoryPartitionGuard`)

### 시스템 상태 (System status)
- 관리자 "시스템 상태"(`/admin/system-status`, 메뉴 `system-status`, 그룹 관리자; `controller/admin/system/SystemStatusPageController`, `service/system/SystemStatusService`, `dto/system/SystemStatusView`): 이 서버 메모리에서 읽기만 하고 저장하는 것은 없습니다. 서버 여러 대면 서버마다 다릅니다(화면에 호스트 이름).
- 메모리 큐: `MemoryQueue` 빈(조회수 `ArticleViews`, 배너 `BannerCounter`, 팝업 `PopupCounter`, `DailyVisitors`, `UserAgentCounter`, `NotFoundCounter`, `BoardSearchLogs`)이 `QueueActivity`로 대기·저장·버림·마지막 저장·마지막 실패(오류 300자)를 셉니다. `DailyCounter`를 쓰는 곳은 `DailyCounter.status(label)`.
- 예약 작업: Spring이 `@Scheduled`마다 남기는 마지막 실행·결과·다음 실행(`ScheduledTaskHolder`, `TaskExecutionOutcome`)을 보여 줍니다. 이름은 메서드의 `@JobLabel`(모든 `@Scheduled`에 필수, `JobLabelTest`). 실패가 보이게, 기록 정리 작업은 예외를 삼키지 않습니다(Spring이 ERROR 로그를 남기고 다음 주기에 다시 실행).
- 바쁜 정도: `StatusGauge` 빈(DB 연결 `DatabasePoolGauge`(Hikari), 보낼 메일·푸시 수 `OutboxQueue`, 썸네일 `ThumbnailSlots`, 미뤄 둔 사진 사본 `ThumbnailQueue`).
- 새 큐·작업·게이지는 각각 `MemoryQueue`·`@JobLabel`·`StatusGauge`만 붙이면 화면에 나옵니다.

---

## 9. 사용자 화면 폴더 (Custom screens)
- `config/custom`: `CustomFiles`(폴더 `javaboard.custom.dir` = `JAVABOARD_CUSTOM_DIR`, 기본 `./custom`, 기동 때 읽음 — 바꾸면 재시작), `CustomScreensConfig`, `ProtectedTemplates`. 받아 쓰는 사람의 매뉴얼은 `DEVELOPMENT.md`이고, `/custom/`은 git에서 뺍니다.
- 사이트 저장소(합친 빌드, `DEVELOPMENT.md` "4", 예: 2cpukr/2cpu-custom): javaboard를 Gradle 복합 빌드(`includeBuild`, 의존성 `com.javaboard:javaboard`)로 함께 빌드한 jar 안의 classpath `custom/`(`javaboard.custom.packaged`, 기본 `custom`, 테스트만 바꿈)도 같은 규칙으로 읽습니다. 순서는 폴더 → jar → 기본 파일. `custom/application.yml`은 `spring.config.import: optional:classpath:custom/application.yml`로 기본 `application.yml` 위에 얹힙니다(프로필 파일·환경변수가 우선). 사이트 코드는 `com.javaboard.sites.<사이트>`(기본 스캔 범위), 실행 클래스는 `JavaboardApplication` 그대로.
- 템플릿: 폴더 `custom/templates/`의 `FileTemplateResolver`(순서 0)와 jar `custom/templates/`의 `ClassLoaderTemplateResolver`(순서 1, 둘 다 `checkExistence`, 캐시는 `spring.thymeleaf.cache`)가 기본 classpath 리졸버(`spring.thymeleaf.template-resolver-order: 2`)보다 먼저 물어, 같은 이름의 화면·조각이 기본 것을 대신하고 나머지는 기본으로 돌아갑니다. 거기서 찾지 않는 것(`CustomFiles.isProtected`): `admin/`으로 시작하는 이름, `..`이 든 이름, 관리자 템플릿이 직접 또는 다른 조각을 거쳐 쓰는 사이트 조각(기동 때 기본 템플릿의 `~{name` 참조에서 찾음: `fragments/form`, `fragments/editor`, `fragments/policy`). 예외로 jar의 리졸버만 기본에 없는 새 `admin/` 이름(`CustomFiles.isNewAdmin`, 사이트 저장소의 `@AdminMenu` 메뉴 화면)을 찾습니다(기본 관리자 화면은 여전히 바꿀 수 없고, 폴더 리졸버는 `admin/`을 찾지 않음).
- 정적 파일: `/site-ui/**`는 폴더 `custom/static/site-ui/`, jar `classpath:/custom/static/site-ui/`, `classpath:/static/site-ui/` 순서로 보내며 `/**`와 같은 내용 해시 주소(`VersionResourceResolver`)와 1년 public 캐시를 씁니다. 관리자 템플릿이 불러오는 `/site-ui/` 파일(`editor.js`, `rich.css`, `CustomFiles.isProtectedAsset`)은 늘 기본 파일, `/admin/**` 파일은 폴더·jar의 custom에서 가져오지 않습니다.
- `custom/static/site-ui/custom.css`·`custom.js`가 기동 때 폴더나 jar에 있으면 모든 사이트 화면 머리 끝에 붙습니다(`fragments/custom :: assets`, `fragments/head.html`·`challenge.html`·`popup/window.html`에서).
- 기동 로그: jar의 custom(있을 때)과 폴더, 템플릿·파일마다 "기본 파일을 대신함"/"추가됨", 보호되어 무시한 것마다 경고.
- `scripts/custom-changes.sh <commit>`이 그 커밋 뒤 기본 원본이 바뀐 사용자 파일과 diff를 보여 줍니다(업데이트 절차 `INSTALL.md` "10.1").
- 사용자 템플릿도 같은 CSP 규칙을 지켜야 합니다(`TemplateContentSecurityPolicyTest`는 기본 템플릿만 검사). `site.css`에 없는 Tailwind 클래스는 스타일이 없으니 사이트 클래스는 `custom.css`에 둡니다.

---

## 10. 사이트 설정 (Site settings screen)
- 설정은 `site_settings` 키-값 테이블이고, 처음 값은 기동 때 멱등하게 넣습니다. 앱이 아는 설정(`SiteSettingDefinitions`에 선언)은 저장 때 검증하고 정한 유형으로 저장합니다(보낸 유형은 무시; 예: `admin.page_size` 1~100 정수, `point.enabled` true/false 소문자). 그 밖의 키는 입력한 값·유형 그대로입니다. 바뀌면 `SiteSettingChangedEvent`, 저장 전 거부는 `SiteSettingChangeCheck` 빈.
- 목록 건수 `admin.page_size`는 60초 메모리 캐시이고 저장하면 그 서버는 바로, 다른 서버는 최대 60초 뒤 반영됩니다(`javaboard.admin.page-size-cache-ttl`). 시간대·언어 캐시도 같은 방식입니다(`javaboard.site.time-zone-cache-ttl`, `javaboard.site.language-cache-ttl`).
- 설정 화면(`/admin/settings`, V27): 관리자가 그룹을 추가·이름 변경·▲▼·삭제합니다(`SiteSettingLayoutService`, `GroupedLayout`, `PATCH /api/admin/settings/groups/{id}` `name` 또는 `direction`). 그룹이 없는 설정은 마지막에 "미분류"로, 그룹을 지우면 그 설정은 미분류 끝으로 갑니다. 설정은 그룹 안 ▲▼나 다른 그룹으로(`PATCH /api/admin/settings/{key}/place`).
- 시스템 설정(`SiteSettingDefinitions`)은 값만 바뀌고(유형·설명은 정의대로) 지울 수 없습니다(400). 관리자가 더한 설정은 유형·설명을 바꾸고 지울 수 있습니다(`DELETE /api/admin/settings/{key}`, `SITE_SETTING_DELETE`). 그룹은 처음 기동 때 각 소유자의 `settingGroup()` 이름으로 시작하고, 나중에 더해진 시스템 설정은 소유자 그룹 끝으로 갑니다(형제가 있는 그룹, 없으면 그 이름의 그룹, 없으면 만듦). 따로 바꾸는 관리자 화면이 있는 설정은 소유자가 `settingsPage()`로 그 주소를 알리고(`SiteSettingRegistry.page`, 응답의 `page`), 설정 화면의 "수정"은 대화상자 대신 그 화면으로 가는 링크입니다(웹편집기 `/admin/editor`, 신고 항목 `/admin/reports`, 금지어, 약관·방침, 메일 설정·가입 인증 메일, 봇 차단·robots.txt·Turnstile, 배너 통계, 방문자 사이드바, 출석체크, 사이트 아이콘은 맨 위 카드). 정해진 값 중 고르는 설정(`SiteSettingDefinition.choice`, 응답의 `choices`: 값과 이름)은 수정 창에서 라디오 버튼으로 고르고, 그 밖의 값은 거부됩니다(예: 출석 방식 `attendance.mode` greeting·rps).
- 사이트 아이콘(파비콘, 설정 화면 맨 위 카드, `admin/settings-ui/site-icon.js`): `POST /api/admin/settings/site-icon`(multipart `file`, `SiteIconApiController` → `service/settings/siteicon/SiteIconService`)은 PNG·JPEG·GIF·WebP 1MB 이하를 `UploadedPicture`로 읽어 192×192 투명 정사각형 PNG로 다시 그리고 `SiteIconStore`(배너 폴더, 공개 `/site-icons/<무작위>.png`, 1년 immutable)에 저장, 이름을 설정 `site.icon`(`SiteIcon`, 빈 값 = 기본 아이콘(카드에 "기본/올린 아이콘" 글자는 없음, 사용자 결정); 직접 입력은 저장한 파일 이름만 받음)에 `SiteSettingService`로 저장(감사 `SITE_SETTING_UPDATE`), 예전 파일은 커밋 뒤 지움. 기본 아이콘으로 되돌리는 버튼·API는 없습니다(사용자 결정: 새로 올리면 바뀜). 모든 화면의 head(사이트 `fragments/head`, 관리자 `admin/layout`·`admin/sign-in`, `challenge`, 팝업 창)는 `fragments/site-icon :: links`가 `${@siteIcon.url()}`(메모리 60초, 저장하면 바로 비움, `javaboard.site.icon-cache-ttl`)로 링크를 고릅니다. 글 공유 미리보기(`PostShares`)에서 글 사진이 없을 때의 그림도 이 아이콘.
- 외부 사이트 이미지 차단(핫링크, `security/HotlinkFilter` + `service/block/HotlinkRules`, 설정 `image.hotlink_block` 기본 켬·`image.hotlink_allowed_hosts` 허용 호스트 목록, 캐시 `javaboard.hotlink.cache-ttl` 30초): 이미지 요청만 봅니다(`Sec-Fetch-Dest: image`, 이 헤더가 없으면 `Accept: image/...`). 브라우저가 다른 사이트 화면을 위해 부른 요청(`Sec-Fetch-Site: cross-site`, 헤더가 없는 옛 브라우저는 다른 호스트의 `Referer`)이면 403·빈 본문(로그인·파일 처리 전, IP·봇 차단 다음). Referer가 없으면 막지 않음(개인정보 설정). 같은 사이트 화면의 이미지 응답에는 `Cross-Origin-Resource-Policy: same-site`(허용 사이트가 있으면 붙이지 않음). 주소 직접 열기·링크 미리보기 봇·앱은 이 헤더를 보내지 않아 그대로(사용자 결정: 모든 이미지, 기본 켬; Referer만으로 막는 방식은 우회·오차단 때문에 안 씀).
- 감사: 값 변경 `SITE_SETTING_UPDATE`(대상 키, 값은 기록하지 않음), 배치·그룹 `SITE_SETTING_PLACE`, `SITE_SETTING_GROUP_*`.
- 대시보드의 "최근 24시간 로그인"·"최근 24시간 실패"는 보안 로그 건수입니다(보안 로그 메뉴 권한이 있을 때 표시). 카드는 `/admin/security-logs?outcome=success|failure&hours=24`로 갑니다.

---

## 11. 회원 앱 API (Member app API)
- 회원용 모바일 앱(저장소 javaboard-flutter)이 쓰는 JSON API `/api/v1/**`. 패키지: 컨트롤러 `controller/app`(`AppAuthController`, `AppAccountController`, `AppSocialStartController`, `AppBoardController`, `AppCommentController`, `AppReportController`, `AppNotificationController`, `AppPushController`, `AppMessageController`, `AppArticleActionController`, `AppPollController`, `AppEditorImageController`, `AppProfileController`, `AppSocialLinkController`, `AppActivityController`, 폼 검사 `AppForms`), 보안 `security/app`(`AppTokenAuthentication`, `AppGate`, `AppSignIn`, `AppHandoff`), 서비스 `service/app`(`AppSessionService`, `AppSignInCodeService`, `AppSettings`, `AppVersion`, `AppArticleViews`, 글 보기 `AppArticleViewer`, 비밀 값 `AppSecrets`, 푸시 `service/app/push`), 엔티티 `domain/app/AppSession`(V49 `app_sessions`)·`AppSignInCode`(V50 `app_sign_in_codes`), DTO `dto/app`.
- 보안 체인 `appSecurityFilterChain`(`@Order(0)`, `/api/v1/**`): 세션·쿠키 없음(STATELESS, 요청 캐시 끔), 그래서 CSRF 토큰 없음, HTTP Basic 없음. 읽기(`GET /api/v1/boards/**`), 앱 정보, 로그인·갱신·가입·SNS 코드 교환·아이디/비밀번호 찾기는 누구나, 나머지는 로그인한 회원. 거부는 problem JSON(401은 `WWW-Authenticate: Bearer`, 실패 감사는 다른 API와 같이 `SecurityFailureAuditor`). IP 차단은 사이트와 같이 적용됩니다.
- 로그인 `POST /api/v1/auth/login`(`username`, `password`, 선택 `deviceName`): 회원 로그인 화면과 같은 확인(`ThrottledAuthenticationProvider`, `SignInDetails` MEMBER) — 시도 제한(차단 중 429, `LockPeriod` 문구), 관리자 계정은 비밀번호가 틀린 것과 같은 401, 실패 `LOGIN_FAILURE`(경로 `/api/v1/auth/login`), 성공 `LOGIN_SUCCESS`(상세 `client=app`), 마지막 로그인과 로그인 포인트. 응답은 토큰과 회원 카드(`MemberCardView`).
- 토큰(`AppSessionService`): 접근 토큰과 로그인 유지(refresh) 토큰, 각각 무작위 256비트(Base64URL)이고 DB에는 SHA-256만. 요청마다 `Authorization: Bearer <접근 토큰>`. `POST /api/v1/auth/refresh`(`refreshToken`)는 두 토큰을 모두 바꾸고(쓴 토큰은 다시 못 씀, 행 잠금으로 동시 갱신 하나만) 유지 기간을 다시 늘리며 마지막 로그인을 갱신합니다. `POST /api/v1/auth/logout`은 그 기기의 행을 지웁니다. 끝난 행은 6시간마다 지웁니다(`javaboard.app.cleanup-interval`).
- 로그인이 끊기는 경우: 비밀번호가 바뀜(로그인 때 비밀번호 해시 지문 `SessionAccountGuard.fingerprint`를 행에 두고 요청·갱신마다 비교), 계정이 `ACTIVE`가 아님(차단·탈퇴), 관리자가 됨, 로그아웃, 유지 기간 동안 쓰지 않음. 접근 토큰이 틀리거나 끝나면 401 `Bearer error="invalid_token"`이고 앱은 갱신하거나 다시 로그인합니다. 완전 삭제된 회원의 행은 `AppSessionMemberCleaner`가 지웁니다.
- 앱 설정(`AppSettings`, 설정 화면 그룹 "앱", 캐시 `javaboard.app.settings-cache-ttl` 30초): `app.login_keep_days`(로그인 유지 기간, 1~365일, 기본 30 — 쓸 때마다 늘어남), `app.access_token_minutes`(5~1440분, 기본 30), `app.min_version`·`app.latest_version`(빈 값 또는 `1.2.0` 꼴, `AppVersion`: 숫자 네 개까지, `+`/`-` 뒤는 무시), `app.maintenance`·`app.maintenance_message`, `app.android_store_url`·`app.ios_store_url`, `app.sign_in_callback`(SNS 로그인을 마친 브라우저가 여는 앱 주소, 기본 `javaboard://auth`; `scheme://경로` 꼴, `?`·`#` 없음, http·javascript 등은 거부, 빈 값은 기본).
- `AppGate`(보안 체인 맨 앞): 점검 중이면 앱 정보 말고 모든 요청에 503(`maintenance: true`, 안내문), 앱이 `X-App-Version`으로 보낸 버전이 최소 버전보다 낮으면 426(`updateRequired: true`, 스토어 주소). 헤더가 없으면 버전은 보지 않습니다. `GET /api/v1/app`은 늘 열려 최소·최신 버전, `updateRequired`·`updateAvailable`, 점검 안내, 스토어 주소, 약관 주소(`/policies/terms`, `/policies/privacy`), 쓸 수 있는 SNS(`socialProviders`: `id`·`label`·`startPath`, 웹과 같은 순서·같은 관리자 사용 설정), `signInCallback`, `accountRecovery`(메일이 설정되어 찾기를 쓸 수 있음), `maxContentLength`(글 본문 최대 글자 수, `ArticleContentLimit` — 앱이 글자 수를 미리 보여 줌), `maxCommentLength`·`maxMessageLength`(댓글·쪽지, 줄바꿈 1자; `AppTextLimits`), `minSearchWordLength`(검색어 낱말마다 최소 글자 수 `BigramSearch.minWordLength()`: 3, 두 글자 검색이 켜지고 준비되면 2 — 짧으면 글 검색 `?q=`가 400), 공유용 `siteUrl`(`MailSettings.siteUrl`: 메일 설정의 사이트 주소 또는 `JAVABOARD_SITE_URL`, 없으면 null이고 앱은 접속한 서버 주소를 씀)과 `sharePath`(`/boards/{code}/{id}`, Open Graph 미리보기), `passwordReveal`(비밀번호 칸 눈 아이콘, 사이트 설정 `login.password_reveal`)을 줍니다.
- 게시판(`AppBoardController`): `GET /api/v1/boards`(LIST할 수 있는 게시판, `BoardAccess.menu`), `GET /api/v1/boards/{code}`(게시판과 내 권한, `postForm` — 앱에서 글을 쓰는 게시판인지), 목록 `GET .../articles?page&field&q`(검색 금지어는 400, 검색 기록은 웹과 같음, 1:1 문의 게시판은 로그인 필요), 보기 `GET .../articles/{id}`(글·권한·댓글; 웹과 같은 `ArticleReading.open` — 비밀글·포인트 차감·닫힌 구인 글; 조회수는 웹과 같은 `ArticleViews` — 앱 로그인마다, 비로그인은 IP마다 하루 한 번, 작성자 본인은 세지 않음), 쓰기 `POST .../articles`, 답글 `POST .../articles/{id}/replies`, 수정 `PUT`, 삭제 `DELETE`. 본문은 일반 텍스트(`AppArticleRequest` → `ArticleForm`을 같은 검사로, `AppForms`); 웹편집기 게시판은 서버가 문단으로 바꿉니다("웹편집기"). 한줄·상담 문의처럼 글 폼을 쓰지 않는 게시판은 404(`BoardSkins.requirePostForm`).
- 댓글(`AppCommentController`, `.../articles/{id}/comments[/{commentId}]`): 목록(`?page=`, 웹과 같은 페이지 — `pages.current`·`pages.total`, 글 보기 응답의 `comments`는 1페이지), 쓰기(`content`, `parentId`, `secret`), 수정(쓴 사람), 삭제(쓴 사람·관리자), `CommentService` 규칙 그대로.
- 회원가입 `POST /api/v1/auth/register`(`AppAccountController`, `AppRegisterRequest extends RegisterForm`): 웹 가입과 같은 칸·규칙·약관 동의(`agreeTerms`, `agreeCollection`, `optionalConsents`)에 `over14`(만 14세 이상 확인, `true`여야 함)와 `deviceName`. 웹처럼 잘못된 요청도 `SignupLimit`에 셉니다(넘으면 429). `MemberSelfService.register` 뒤 바로 앱 로그인(`AppSignIn.signUp`, 감사 `LOGIN_SUCCESS` 상세 `client=app, signup`). 201 응답은 토큰, 회원 카드, `emailVerification`(인증 메일을 보냈는지).
- 본인 재확인(비밀번호 없는 SNS 계정, `AppReauthController`): `GET /api/v1/me/reauth`(required·providers·email), SNS는 로그인과 같은 `startPath?challenge=`로 앱 브라우저에서 다시 로그인해 받은 code와 verifier를 `POST /api/v1/me/reauth/sns`로(다른 회원이면 400), 메일 코드는 `POST /api/v1/me/reauth/email`(202, 인증된 이메일 없으면 400, 1분 안 429)·`POST /api/v1/me/reauth/email/confirm {code}`. 둘 다 `{reauthTicket, expiresInSeconds}`를 주고, `PUT /api/v1/me/profile`(새 이메일·첫 비밀번호)·`DELETE /api/v1/me`의 본문 `reauthTicket`으로 한 번 씁니다. `confirmUsername`·`withdrawUsername`은 없어졌습니다.
- 아이디·비밀번호 찾기 `POST /api/v1/auth/find-username`(`email`)·`find-password`(`username`, `email`): 웹의 `AccountRecoveryService` 그대로(인증한 이메일로만 메일, 재설정은 웹 링크). 회원인지 알리지 않게 항상 202, 메일이 설정되지 않았거나 가입 이메일 인증이 꺼져 있으면 404(`/api/v1/app`의 `accountRecovery`도 false).
- 탈퇴 `DELETE /api/v1/me`(`password`, 비밀번호 없는 SNS 계정은 본인 재확인 `reauthTicket`): `MemberSelfService.withdraw` 그대로(틀리면 400). 이 기기의 행을 지우고, 다른 기기는 계정이 `ACTIVE`가 아니어서 다음 요청부터 401.
- SNS 로그인·가입(`AppHandoff`, `AppSignInCodeService`, PKCE S256 — RFC 7636): 앱은 비밀 값 `verifier`(43~128자)를 만들고 그 SHA-256(Base64URL, 43자)인 `challenge`로 앱 안 브라우저에서 `GET /app/social/{sns}?challenge=...`(사이트 체인, 사용 중인 SNS만, 아니면 404, challenge 꼴이 아니면 400)를 엽니다. 브라우저 세션에 앱 표시(10분)를 남기고 웹 SNS 버튼과 같이 `/oauth2/authorization/{sns}`로 갑니다. 이후 단계(`SocialLoginHandler`, `SocialSignupController`)는 웹과 같고 — 새 회원은 가입 화면(약관 동의, 이메일 없으면 입력), 같은 이메일 계정이 있으면 연동 화면(그 계정 비밀번호) — 끝에서만 다릅니다: 브라우저는 로그인시키지 않고 `app.sign_in_callback?code=<1회용 코드>`로 보냅니다(감사 `SOCIAL_LOGIN_SUCCESS` 상세 `provider=…, client=app`). 실패·사용 불가·만료·취소는 `?error=social`·`social-unavailable`·`social-expired`·`cancelled`. 앱은 `POST /api/v1/auth/social/exchange`(`code`, `verifier`, 선택 `deviceName`)로 토큰을 받습니다. 코드는 SHA-256만 저장, 3분, 한 번(틀린 verifier도 코드를 써 버림, 401), 남은 코드는 6시간마다 지움. 그래서 다른 앱이 앱 주소를 가로채도 verifier가 없어 쓸 수 없습니다.
- 첨부: 글쓰기·답글·수정은 JSON 말고 multipart로도 받습니다 — `article` 부분(JSON, `Content-Type: application/json`, 수정 때 `removeFiles`)과 `files` 부분 여러 개. 웹과 같은 `ArticleForm` → `AttachmentService` 규칙(개수·크기·종류, 거부는 409). 글 보기 응답의 `attachments`(`PostAttachments`)는 앱 주소(`/api/v1/boards/{code}/{id}/files/{fileId}[/image|/original]`)를 주고, 같은 컨트롤러(`AttachmentController`, `EditorImageController`)가 웹 주소와 `/api/v1` 주소를 함께 받아 토큰으로 내려 줍니다(다운로드 권한·기록은 웹과 같음).
- 사진 위치 지우기(`service/storage/PhotoLocation`, `AttachmentStore.store`에서 웹·앱 업로드 모두): JPEG(`APP1` Exif)·PNG(`eXIf`, CRC 다시 계산)·WebP(`EXIF`)의 GPS 디렉터리를 0으로 비우고(방향·카메라 정보는 남음, 다시 인코딩 없음) XMP 묶음(위치가 또 있을 수 있음)은 뺍니다. 읽을 수 없는 파일은 그대로 둡니다.
- 신고(`AppReportController`): `GET·POST /api/v1/boards/{code}/articles/{id}/report`, 댓글은 `.../comments/{commentId}/report`. `BoardReportService` 그대로(게시판 신고 사용, 회원·대상마다 한 번 — 409, 항목 또는 "기타"+사유). GET도 로그인 필요(`AppReportController.READ_PATHS`).
- 알림(`AppNotificationController`, `/api/v1/notifications`): 목록(웹과 같은 `NotificationListView`, `?filter=unread`면 안 읽은 것만, 응답 `filter`는 `all`·`unread`), `unread-count`, `POST /{id}/open`(읽음 + 갈 곳 `AppDestination`: `ARTICLE`(게시판 코드·글·댓글 번호), `POINTS`, `MESSAGE`(쪽지 번호), `WEB`), `read-all`, 하나·전체 삭제. 쪽지 알림의 `messageId`로 앱이 쪽지 API(`GET /api/v1/messages/{id}`)를 엽니다.
- 푸시(`service/app/push`): 기기 토큰은 앱 로그인 행 `app_sessions.push_token`(V51; 로그아웃·만료·비밀번호 변경 때 함께 사라지고, 같은 토큰을 다른 로그인이 등록하면 옮김). `PUT·DELETE /api/v1/me/push/token`, 상태 `GET /api/v1/me/push`(`enabled`, `registered`, `available`), 켜기·끄기 `PUT /api/v1/me/push`(`enabled`) = 알림 방법 `APP_PUSH`(회원의 모든 기기, 웹 알림 설정과 같음). 새 알림을 저장할 때(`NotificationCreatedEvent`, 같은 트랜잭션) 보낼 함(`OutboxQueue`, 종류 `PUSH`, 내용 `<알림 id>:<회원 id>`)에 넣고, 커밋 뒤 `PushOutboxHandler`가 `NotificationQueryService.push`(제목: 종류, 내용: 누가 무엇을 + 글 제목이나 내용 앞부분)를 회원의 기기마다 보냅니다(모든 기기가 실패하면 보낼 함이 다시 보냄). 데이터에 `notificationId`·`kind`·`link`·`boardCode`·`articleId`·`commentId`·`messageId`. 보내는 곳 `AppPushSender`: `JAVABOARD_FCM_CREDENTIALS_FILE`(`javaboard.push.fcm.credentials-file`)이 있으면 `FcmPushSender`(FCM HTTP v1, 서비스 계정 키로 서명한 JWT → 접근 토큰, 끝나기 5분 전까지 재사용; 404·UNREGISTERED면 그 토큰을 지움), 없으면 `NoPushSender`(보내지 않음). 키 파일 내용은 기록하지 않습니다.
- 쪽지(`AppMessageController`, `AppMessageBlockController`, `/api/v1/messages`): 웹 쪽지(`MessageQueryService`, `MessageService`, `MessageBlockService`)를 그대로 써서 하루 한도(429)·새 회원 작성 제한·금지어·차단 규칙이 웹과 같습니다. 쪽지함 `GET ?box=inbox|sent&page&field&q`(`AppMessagePage`, 안 읽은 수 포함), `unread-count`, 읽기 `GET /{id}`(받은 쪽지는 읽음, `AppMessageView`에 `canAnswer`), 쓰기 화면 값 `GET /compose?to&reply`(답장 제목 `MessageQueryService.replyTitle`, 최대 인원·하루 한도), 보내기 `POST`(웹 `MessageForm` JSON, `AppForms.checked`, 201 `{sent}`), 받는 사람 확인 `GET /recipients/check?nickname`, 지우기 `DELETE /{id}`·`POST /delete {ids}`(내 쪽지함에서만). 쪽지 차단 목록 `GET·POST /api/v1/messages/blocks`(`{nickname}`), `DELETE /blocks/{공개ID}`(목록의 `key`).
- 추천·스크랩(`AppArticleActionController`, `.../articles/{id}`): 추천 `POST /vote`(`{type: UP|DOWN}`, `ArticleVoteService.vote` 그대로 — 같은 것을 다시 누르면 취소, 다른 것이면 바꿈, 자기 글·사용 안 하는 게시판은 403), 스크랩 `PUT·DELETE /scrap`(`ArticleScrapService`, 게시판 스크랩 사용). 답은 `AppDone`(문구 `message`와 바뀐 상태 `state`). 글 보기 응답(`AppArticleView`)에 `votes`(게시판이 추천을 쓸 때 `ArticleVotes`), `scrapped`(쓰지 않으면 null), `poll`(투표가 있으면 `PollView`)을 더함.
- 투표(`AppPollController`, `.../articles/{id}/poll`): 보기 `GET`(없으면 404), 편집 값 `GET /form`(`PollEditing`, 로그인 필요 — `FORM_PATH`), 만들기 `POST`(201)·고치기 `PUT`(웹 `PollForm` JSON, 회원이 투표했으면 마감만 바뀜 `keepAllButEnd`)·마감 `POST /close`·삭제 `DELETE`(204)는 글쓴이, 투표하기 `POST /vote`(`{options:[항목 번호]}`, 두 번은 409). `PollService`·`PollQueryService` 규칙 그대로(기간 1년, 항목 2~10개, 결과 공개 방법). `PollForm`의 인자 많은 생성자는 JSON에 쓰지 않음(`@JsonCreator(mode = DISABLED)`, Jackson 3이 고르지 않게).
- 편집기 이미지(`AppEditorImageController`): `POST /api/v1/boards/{code}/images`(multipart `file`)는 웹 편집기 업로드(`EditorImageService.upload`, 같은 크기·종류·한도)이고 `url`은 앱 주소(`/api/v1/boards/{code}/images/{id}`). 글쓰기·수정 JSON의 `contentDoc`(편집기 문서 JSON, `content`는 그 일반 텍스트)는 웹편집기 게시판에서 웹과 같이 검사·저장합니다(텍스트 게시판은 무시). 앱 글 보기의 `contentHtml` 안 이미지 주소는 웹 주소 그대로입니다.
- 내 정보(`AppProfileController`, `/api/v1/me`): `GET /profile`(`AppProfileView`: `MemberProfileView`, 이메일 인증 대기, 선택 동의, SNS 연동), `PUT /profile`(웹 `ProfileForm` — 별명·이메일·새 비밀번호, 현재 비밀번호 또는 SNS 계정은 아이디 확인; 비밀번호를 바꾸면 `AppSessionService.keepAfterPasswordChange`로 이 기기만 새 토큰 `tokens`을 받고 다른 기기는 끊김), `PUT /username`(SNS 가입 때 만든 아이디 한 번 바꾸기, 아니면 400), `PUT /consents`(`{agreed:[]}`), `POST /email-verification`(인증 메일 다시 보내기, 202).
- SNS 연동(`AppSocialLinkController`, `/api/v1/me/social`): 목록 `GET`, 해제 `DELETE /{sns}`(`MemberSocialService` 규칙 그대로), 연동 시작 `POST /{sns}/link` → `{path}`. 앱은 브라우저로 `/app/social/{sns}/link?ticket=…`(사이트 체인, `AppSocialStartController`)를 엽니다. 티켓은 `AppSignInCodeService.issueLink`(같은 `app_sign_in_codes`, challenge `link:<sns>`라 로그인 코드로는 못 씀, 3분, 한 번)이고 브라우저 세션에 연동 표시(`AppHandoff.startLink`)를 남겨 웹 연동(`SocialSession.requestLink`)과 같이 SNS로 갑니다. 끝나면 `SocialLoginHandler`가 브라우저를 로그인시키지 않고 `app.sign_in_callback?linked=true` 또는 `?error=<이유>`로 보냅니다(`AppHandoff.routeLink`).
- 내 활동(`AppActivityController`, `/api/v1/me`): 포인트 `GET /points?page`(`AppPointPage`: 잔액, 곧 사라질 포인트, 내역), 내 글 `GET /articles`, 내 댓글 `GET /comments`, 스크랩 `GET /scraps`(모두 `?board&page`, `AppActivityPage`: 게시판 탭·행·쪽), 스크랩 지우기 `DELETE /scraps/{scrapId}`(204), 로그인 기록 `GET /sign-ins?page`(`AppSignInPage`, 웹 `/my/sign-ins`와 같음, 최근 90일 20개씩). 웹 마이페이지와 같은 `MyBoardActivityService`·`PointQueryService`.
- 요청 한도(`security/app/AppRateLimit`, 앱 보안 체인에서 토큰 확인 뒤 `AuthorizationFilter` 앞): 설정 그룹 "앱"의 `app.rate_limits`(모든 요청, 기본 "1분 120 / 1시간 3000"), `app.write_rate_limits`(POST·PUT·PATCH·DELETE만, 기본 "1분 20 / 1시간 300"), 둘 다 `RateRule` "기간 개수" 줄, 비우면 제한 없음. 로그인한 회원은 계정마다(휴대폰은 통신사 IP를 여럿이 같이 쓰므로), 아니면 IP마다 셉니다(`WindowedCounter`, 서버 메모리, 서버마다 따로). 넘으면 `app.rate_block_minutes`(0~1440, 기본 5)분 동안 그 회원·IP의 모든 앱 요청을 429로 거절하고(0이면 넘은 기간이 끝날 때까지) `Retry-After` 헤더와 `retryAfterSeconds`를 줍니다. 앱 정보 `GET /api/v1/app`은 세지 않습니다. 테스트는 한도 없이 시작(`javaboard.app.default-rate-limits=false`).
- 포인트 정책(`AppPointPolicyController`, `GET /api/v1/points/policy`, 누구나): 웹 `/policies/points`와 같은 `PointPolicyPage.view` 절(`id`, `title`, `lines`, `rows`(`name`, `items`), `linkHref`(웹 경로)·`linkLabel`)을 JSON으로, 게시판 행은 보는 사람이 볼 수 있는 게시판만. 포인트를 쓰지 않으면 404.
- 회원 프로필(`AppBioController`, `MemberBioService` 그대로): 내 글 `GET·PUT /api/v1/me/bio`(`content`, `open`, `maxLength`; 웹 `BioForm` 검사 — 길이 `member.bio_max_length`·금지어·제어 문자면 400, 빈 글 가능), 다른 회원 `GET /api/v1/members/{공개 ID}/profile`(누구나, `MEMBER_PROFILE_PATH`; `nickname`, `parts`[{text, href}], 비공개·빈 프로필은 빈 목록, 없는 회원 404). 글 보기의 `authorProfile`·`authorBio`, 댓글의 `authorProfile`은 웹 DTO에서 그대로. 관리자가 프로필을 켜지 않았으면(`member.bio_enabled`, 기본 꺼짐) 세 주소 모두 404이고 글·댓글의 `authorProfile`은 false(앱은 `GET /api/v1/me/bio`가 404면 프로필 칸을 숨김).
- 아직 없음: 앱에서 로그인 알림(새 기기 로그인 메일 등) 설정 — 웹 알림 설정에만 있음(앱 푸시 켜기·끄기는 `/api/v1/me/push`).

---

## 12. AI 연결 (MCP connector)
- AI 앱(Claude, ChatGPT 등)이 MCP로 글을 **읽기만** 합니다(쓰기 도구는 보안·봇 문제로 나중에 검토, 사용자 결정). 주소 두 개: `/mcp/guest`(로그인 없음, 비회원이 웹에서 읽을 수 있는 것만)와 `/mcp/member`(OAuth로 회원이 허용한 AI 앱, 그 회원이 읽을 수 있는 것만). AI 앱은 로그인 없이 열리는 주소에서는 로그인을 묻지 않아서 둘로 나눔. 사진·파일은 주지 않고, AI 읽기는 조회수에 세지 않음.
- 패키지: 컨트롤러 `controller/mcp`(`McpController` POST만 — GET·DELETE 405, `McpOAuthController` 메타데이터·등록·토큰, `McpAuthorizePageController` 동의 화면), 서비스 `service/mcp`(`McpServer` JSON-RPC, 도구 `service/mcp/tool`, `McpBoards`, `McpSettings`, `McpHiddenMembers`, `McpUsageCounter`, `McpClientService`·`McpDocumentClients`·`McpClientDocuments`, `McpAuthorizationService`, `McpAdminService`·`McpConnectionsAdmin`, `McpMemberCleaner`), 한도 `security/mcp/McpRateLimit`, 엔티티 `domain/mcp`(V63).
- 규격: 2026-07-28(상태 없음 — 요청마다 `_meta`의 `io.modelcontextprotocol/protocolVersion`, `server/discover`, 헤더 `MCP-Protocol-Version`·`Mcp-Method`·`Mcp-Name`(`=?base64?…?=` 가능)이 본문과 다르면 400 -32020, 모르는 버전 400 -32022, 결과에 `resultType: complete`, 목록에 `ttlMs`·`cacheScope`(비회원 public, 회원 private))와 옛 2025-11-25·2025-06-18·2025-03-26(`initialize`). 알림(id 없음) 202, 모르는 메서드 404 -32601. 다른 사이트 브라우저의 `Origin`은 403.
- 도구(`McpTool` 구현 빈만 더하면 목록에 들어감, `membersOnly`): `list_boards`, `list_posts`(비밀글 제목은 "비밀글입니다."), `search_posts`(사이트 검색과 같은 규칙·글자 수), `read_post`(본문을 `mcp.content_max_chars`자씩 나눠 `part`로 이어 읽기 — 답에 `part`·`parts`, 댓글은 `mcp.comment_max`개씩 `comment_page`로 — 답에 `comment_page`·`more_comments`; 댓글은 1부분이나 `comment_page`를 줄 때만 넣음), 회원만 `my_notifications`, `my_posts`. 결과는 텍스트 JSON 하나(글 주소 포함).
- 관리자 설정(그룹 "MCP"): `mcp.guest_enabled`·`mcp.member_enabled`(기본 끔, 끄면 연결된 앱도 바로 404), `mcp.content_max_chars`(4000), `mcp.comment_max`(30), `mcp.allowed_app_hosts`(허용할 AI 앱 호스트 한 줄에 하나, 비우면 모든 앱; 돌아갈 주소나 CIMD 문서 주소의 호스트로 맞춤, 공통 `HostList`, 아니면 동의 화면 403), 한도 `mcp.guest_rate_limits`(IP마다 "1분 30 / 1시간 300 / 1일 1000")·`mcp.member_rate_limits`(계정마다 "1분 60 / 1시간 1000")·`mcp.rate_block_minutes`(10). 한도는 웹·앱과 따로 셈(`security/RateLimiter` 공통, 429 + `Retry-After`). 게시판별 AI 허용 `boards.mcp_open`(기본 허용, 웹 읽기 권한을 넘지 않음).
- 회원 OAuth: 보호 자원 메타데이터 `/.well-known/oauth-protected-resource[/mcp/member]`(RFC 9728), 인가 서버 메타데이터 `/.well-known/oauth-authorization-server[/mcp/member]`(RFC 8414, `client_id_metadata_document_supported`, `authorization_response_iss_parameter_supported`). 토큰 없이 `/mcp/member`면 401 `WWW-Authenticate: Bearer resource_metadata=…`. 앱 확인은 CIMD(앱 `client_id`가 https 문서 주소 — `McpClientDocuments`: https·호스트 이름·기본 포트·경로만, 해석한 주소가 모두 공인 IP여야 함(내부망 SSRF 막기), 리다이렉트 안 따라감, 5초·5KB, 문서의 `client_id`가 주소와 같아야, 이름·돌아갈 주소 필수, 공개 클라이언트만; `max-age` 5분~24시간(없으면 1시간) 보관, 다시 읽기 실패면 보관본) 또는 DCR `POST /oauth/register`(공개 클라이언트, 돌아갈 주소는 https 또는 localhost http, IP마다 시간당 20, 7일 안 쓰면 지움). 동의 `GET·POST /oauth/authorize`(로그인 안 했으면 로그인 뒤 돌아옴 `LandingPageSuccessHandler.returnAfterSignIn`, 관리자 계정은 거부, CIMD 앱은 문서 호스트, localhost로 돌아가는 앱은 경고 표시; CSP `form-action` 때문에 돌아가기는 `oauth/return.html` + `follow-link.js`), PKCE S256만, 코드 5분 1회, `iss` 포함. 토큰 `POST /oauth/token`(authorization_code·refresh_token)은 앱 로그인(`app_sessions`)과 같은 토큰·수명이지만 `mcp_client_id`가 있어 AI 토큰은 `/api/v1`에서, 앱 토큰은 MCP에서 401. 비밀번호를 바꾸면 모두 끊김.
- 회원: 마이페이지 "AI 앱(MCP)" 카드(`MyAiController`, 둘 중 하나라도 열렸을 때) — 연결 주소 복사, 연결된 AI 앱 목록·끊기(`MEMBER_MCP_DISCONNECT`), "내 글·댓글을 AI 앱에 보이지 않기"(`user_profiles.mcp_hidden`, `MEMBER_MCP_HIDDEN_UPDATE`; 목록·검색에서 빠지고 글 읽기는 거부, 댓글은 "AI 제외 댓글", 글마다 설정은 없음 — 사용자 결정). 허용하면 감사 `MEMBER_MCP_CONNECT`와 알림 `AI_APP`(모르는 연결을 바로 알게).
- 관리자 "AI 연결 (MCP)"(`/admin/mcp`, 메뉴 `mcp`, 게시판 그룹): 두 주소 상태, 지금 MCP 사용 중(`McpActiveCallers`: 현재 접속자 시간 `presence.window_minutes` 안에 부른 회원·비회원 IP 수, 서버 메모리, 쿼리 없음, 서버마다 따로), 게시판별 AI 허용(`PUT /api/admin/mcp/boards {open:[id]}`, `MCP_BOARDS_UPDATE`), 회원이 연결한 AI 앱 최근 100개와 끊기(`DELETE /api/admin/mcp/connections/{id}`, `MCP_CONNECTION_DELETE`), 월별 호출 통계(회원별·비회원 IP별 상위 100 — IP는 [차단]으로 `/admin/ip-blocks?ip=`가 등록 창을 채워 엶 — 게시판별, 게시판 없음 0).
- 통계: `McpUsageCounter`(`MemoryQueue`)가 메모리에서 (달, 회원 또는 IP, 게시판)마다 세고 10초마다 한 트랜잭션에 "수정 후 없으면 추가"(키 10만 개 상한, 넘으면 버림). `mcp_usage`는 PostgreSQL에서 월별 파티션(V64)이고 보관 기간 없이 "DB 파티션"에서 지난 달을 지움.
- 쿼리 수(`McpQueriesTest`, 운영 캐시): 연결 확인·도구 목록·`list_boards` 0, `list_posts`·`search_posts` 4, `read_post` 6(댓글 둘째 쪽부터는 웹 댓글 쪽을 차례로 읽음), `my_posts` 4, `my_notifications` 5. 회원 요청은 토큰과 계정을 한 쿼리(`AppSessionRepository.findTokenCheck`, 앱 API도 같음)와 회원 그룹 1. 비회원 묶음 설정·게시판·권한·AI 제외 회원은 메모리(AI 제외 목록 10분, 바꾸면 바로 비움).

