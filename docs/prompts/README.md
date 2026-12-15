# 프롬프트 히스토리 관리 가이드

이 디렉터리는 javaboard 프로젝트 개발 과정에서 사용된 AI 프롬프트와 작업 기록을 관리하는 공간입니다.

## 1. 파일 명명 규칙
- prompts.txt: 현재 진행 중이거나 최근 작성 중인 프롬프트 텍스트
- NNN-주제.md: 단계별 프롬프트 및 실행 결과 기록 (예: 001-site-setting-init.md)

## 2. 프롬프트 표준 기록 양식
매 작업마다 아래 형식을 복사하여 사용합니다.

[날짜] 작업명
- 작업 목표: 
- 담당 AI: OpenAI GPT-4o / Codex (via OpenCode)

### 프롬프트
(실제 OpenCode에 입력한 프롬프트 전문)

### 실행 결과 및 검증
- 생성/수정 파일:
- 빌드/테스트 명령어: ./gradlew compileJava compileTestJava
- 상태: 성공 / 실패 / 재시도

## 3. 작업 및 복구(Rollback) 절차
1. 프롬프트 작성: VS Code Insiders에서 프롬프트를 작성하여 prompts.txt에 저장합니다.
2. OpenCode 실행: OpenCode 앱 또는 CLI에서 prompts.txt 내용을 기반으로 작업을 요청합니다.
3. 검증: WSL 우분투 터미널에서 `./gradlew compileJava compileTestJava`를 실행합니다.
4. 문제 발생 시:
   - `git reset --hard HEAD` 명령으로 코드 변경사항을 취소합니다.
   - prompts.txt에서 실패한 원인을 보완해 프롬프트를 수정하고 다시 실행합니다.
5. 완료 후 커밋: 코드 작업이 정상 검증되면 문서와 함께 Git에 커밋합니다.

## 4. Local Environment Setup (.env)
새 로컬 PC에서 기동 시 `~/javaboard/.env` 파일을 작성해야 합니다.

```bash
cat << 'EOF' > .env
SPRING_DATASOURCE_URL=jdbc:postgresql://127.0.0.1:5432/app_db
SPRING_DATASOURCE_USERNAME=app_user
SPRING_DATASOURCE_PASSWORD=실제_DB_비밀번호
# 선택: DB에 저장하는 시각의 시간대(기본 Asia/Seoul)
# JAVABOARD_STORAGE_TIME_ZONE=Asia/Seoul
EOF
```


# 1. 완료된 핵심 작업 (Completed)
- [x] Spring Boot 4.0 / Java 25 환경 구성
- [x] Flyway 도입 및 V1__init_schema.sql 적용 완료
- [x] Swagger UI 연동 확인 완료
- [x] SiteSetting 관리자 GET/PUT REST API 구현 완료
- [x] DeepSeek 리뷰 반영 1~4탄 (보안, 검증, ProblemDetail, DTO 제약 완비)
- [x] SiteSetting PUT API 감사 로그(Audit Log) 연동 및 트랜잭션 롤백 보장 구현
- [x] DB 기반 운영 계정 연동(users & admin_users, BCrypt 해시, is_active 차단) 및 감사 로그 FK 매핑 완비
- [x] Admin Web UI 구축 (사이트 설정 목록 조회, 추가/수정 폼, CSRF 자동 첨부, ProblemDetail 에러 처리, 총 39개 테스트 PASS)
- [x] 인증/인가 실패(401/403/로그인 실패) 감사 로그 확장 (REQUIRES_NEW 독립 트랜잭션, 민감 정보 제외, 총 42개 테스트 PASS)
- [x] DB 기반 admin 계정 비밀번호 해시 동기화 (`pgcrypto` 활용 수동 갱신) 및 BAD_CREDENTIALS 해결
- [x] Form Login 성공 시 `/admin/settings` 이동 및 실패 시 `/login?error=true` 에러 메시지 표출 완료 (총 42개 테스트 PASS)
- [x] Claude Code CLI (Claude 5.5 Sonnet) 환경 전환 및 `CLAUDE.md` 가이드라인 구축 완료
- [x] 문서 정리: Codex 표현을 Claude Code 기준으로 변경, `docs/CODEX_GUIDE.md` → `docs/WORK_GUIDE.md`
- [x] `CLAUDE.md` 보강(`@AGENTS.md` 연결, 감사 로그 트랜잭션 설명 정정) 및 `.claude/settings.json` Gradle 명령 허용 목록 추가
- [x] VS Code(Eclipse JDT) 경고 8건 해소: unnamed pattern(`_`) 적용, User-Agent 정제 로직 단순화 (42개 테스트 PASS)
- [x] 프롬프트 기록 규칙 수립: 작업마다 `docs/prompts/YYYY-MM-DD-작업명.txt` 기록 + 이 README 진행 현황 갱신
- [x] 관리자 Web UI 좌측 사이드바 레이아웃 개편 (Thymeleaf 공통 레이아웃, 헤더 로그아웃 CSRF, 대시보드·감사 로그 준비 중 화면, 총 44개 테스트 PASS)
- [x] 관리자 Web UI Tailwind CSS 도입 및 L자형 레이아웃 (Play CDN 3.4.17 고정, Heroicons 인라인 SVG, 총 44개 테스트 PASS)
- [x] 사이트 설정 폼: BOOLEAN 유형 값을 true/false 라디오 버튼으로 선택 (총 44개 테스트 PASS)
- [x] 감사 로그 조회 화면(`/admin/audit-logs`): 최신순 20건 페이징, 작업 구분·성공 여부 뱃지, `yyyy-MM-dd HH:mm:ss` 일시 (총 47개 테스트 PASS)
- [x] 관리자 목록 한 페이지당 건수를 사이트 설정 `admin.page_size`(기본 20, 1~100)로 지정 (총 48개 테스트 PASS)
- [x] 번호형 페이징(이전 1 … 11~19 … 마지막 다음) 공통 조각 도입, 감사 로그에 적용 (총 54개 테스트 PASS)
- [x] 감사 로그 IP를 IPv4로 기록: 서버를 IPv4 전용으로 기동(`java.net.preferIPv4Stack`) (총 56개 테스트 PASS)
- [x] 로그인 성공 시 `/admin/dashboard`로 이동, 대시보드 화면(환영 메시지, 통계 카드 4개, 최근 감사 로그 5건) 구현 (총 59개 테스트 PASS)
- [x] 관리자 계정 관리(`/admin/users`): 목록, 신규 추가 모달, 소프트 삭제, 슈퍼 관리자 보호(403), `ADMIN_USER_CREATE`·`ADMIN_USER_DELETE` 감사 기록, 사이드바 '관리자 감사 로그' 메뉴명 변경 (총 71개 테스트 PASS)
- [x] 관리자 정보 수정: 이메일·비밀번호 변경(아이디·역할 변경 불가, 빈 비밀번호는 유지), 슈퍼 관리자 계정은 본인만 수정, `ADMIN_USER_UPDATE` 감사 기록 (총 76개 테스트 PASS)
- [x] 관리자 관리 화면: 권한 없음 안내에 현재 로그인 계정·역할 표시, 비활성 버튼 이유 툴팁 (총 76개 테스트 PASS)
- [x] 회원 관리(`/admin/members`): 회원 수동 등록(INDIVIDUAL 자동 부여), 다중 회원그룹(N:M, 기존 `user_groups`·`user_group_members` 재사용), 상태 ACTIVE/BLOCKED 변경, `MEMBER_*` 감사 기록, `admin.page_size` 페이징 (총 87개 테스트 PASS)
- [x] 회원그룹을 관리자가 정의: 회원그룹 관리 화면(`/admin/member-groups`) 등록·수정·삭제(소속 회원 있으면 삭제 불가, 비활성화 가능), 고정 그룹·자동 부여 제거, `GROUP_*` 감사 기록 (총 91개 테스트 PASS)
- [x] 관리자 화면 알림 통합: 저장·등록·삭제 등 성공 알림을 헤더 가운데 한 곳(`#admin-notice`, 공통 `admin/common-ui/notice.js`)에 표시, 8초 후 자동 숨김·닫기 버튼, 페이지별 상태 문구 제거 (총 92개 테스트 PASS)
- [x] 헤더 알림을 로고 오른쪽(왼쪽 정렬)으로 옮기고, 알림이 없을 때 빈 영역이 보이던 문제 수정(Tailwind `flex`가 `hidden` 속성을 덮어쓰던 원인) (총 92개 테스트 PASS)
- [x] 사이드바 메뉴를 회원 관련(회원 관리·회원그룹 관리)과 관리자 관련(관리자 관리·관리자 감사 로그)으로 묶어 순서 변경 (총 92개 테스트 PASS)
- [x] 회원 관리 목록을 5열·2줄 행으로 개선(회원: 닉네임+아이디/이메일, 상태·가입일 묶음, 한 글자씩 세로 줄바꿈 해소) (총 92개 테스트 PASS)
- [x] 회원 목록 열 제목에서 중복된 "회원"을 빼고 "닉네임 · 아이디 · 이메일"로 정리 (총 92개 테스트 PASS)
- [x] 회원 삭제(탈퇴 처리, `MEMBER_DELETE`)와 탈퇴 회원 메뉴(`/admin/withdrawn-members`, 탈퇴 회원 목록·DB 완전 삭제 `MEMBER_PURGE`) 추가. 회원 목록은 탈퇴 회원 제외 (총 96개 테스트 PASS)
- [x] 관리자 관리 목록도 4열·2줄 행으로 개선(아이디+보호됨/이메일, 역할·상태/생성일) (총 96개 테스트 PASS)
- [x] 마지막 로그인 일시·IP 표시: V2 마이그레이션으로 `users.last_login_ip` 추가, 폼 로그인 성공 시 `last_login_at`·`last_login_ip` 기록, 관리자·회원·탈퇴 회원 목록의 가입일(생성일) 위에 표시 (총 97개 테스트 PASS)
- [x] 로그인 IP를 세 목록에서 독립된 "로그인 IP" 열로 분리(커뮤니티 운영에서 중요한 정보라 눈에 띄게 표시) (총 97개 테스트 PASS)
- [x] 코드 리뷰 반영: 비밀번호 변경 시 기존 로그인 세션 종료(관리자·회원 공통, `CredentialSessionGuard`), 그룹 삭제 시 ACL 규칙 정리, 탈퇴 회원 목록을 가입순 내림차순으로, 로그인 기록 실패·Flyway V1/V2 마이그레이션 테스트 추가 (총 107개 테스트 PASS)
- [x] 2차 코드 리뷰 반영: 끊긴 세션의 동시 요청 500 방지, 본인 비밀번호 변경 시 커밋 후 세션 갱신, 정적 파일은 세션 검사 생략, 실제 PostgreSQL 마이그레이션 테스트(환경변수 opt-in) 추가 (총 112개 PASS, 1개 SKIP)
- [x] 3차 코드 리뷰 반영: 세션 검사 생략을 정적 파일 위치(GET /admin/*-ui/**)로 한정, 본인 비밀번호 변경 중 동시 요청 시 대기 지문 인정, PostgreSQL 테스트 스키마 이름 실행마다 무작위, CLAUDE.md 테스트 설명 갱신 (총 115개 PASS, 1개 SKIP)
- [x] 최종 코드 리뷰 반영: 세션에 비밀번호 지문을 저장하지 못하면 로그인 실패로 처리, 지문 없는 로그인 세션은 끊음, 마이그레이션 테스트가 버전 목록을 고정하지 않도록 수정(V3 추가 시 테스트 수정 불필요) (총 118개 PASS, 1개 SKIP)
- [x] 로그인 성공 감사 기록: 폼 로그인 성공 시 `LOGIN_SUCCESS`(계정·IP·User-Agent)를 `admin_access_logs`에 별도 트랜잭션으로 기록, 감사 로그·대시보드에 표시 (총 119개 PASS, 1개 SKIP)
- [x] 로그인 성공 감사 코드 리뷰 반영: 계정 없는 감사 로그 행의 안내 문구를 성공·실패에 맞게 표시(완전 삭제된 회원), 통합 테스트가 남기는 LOGIN_SUCCESS 행 정리 (총 120개 PASS, 1개 SKIP)
- [x] 보안 리뷰 반영: 문서의 개발용 관리자 비밀번호 삭제, 로그인 시도 제한(계정 연속 5회 실패 시 15분 잠금 — `users.failed_login_count`/`locked_until`, IP별 15분 20회), 보안 실패 감사 IP별 분당 30건 제한, Tailwind Play CDN → 직접 빌드한 CSS + CSP, 비밀번호 규칙(영문·숫자·특수문자 필수), 차단·탈퇴 시 기존 세션 종료, 운영 프로필(`prod`: Secure 쿠키, 프록시 헤더, Swagger 끔) (총 132개 PASS, 1개 SKIP)
- [x] 성능 리뷰 반영: 정적 파일 내용 해시 URL + 1년 캐시, 관리자 정적 파일은 DB 권한 조회 생략, 요청마다 사용자 조회 2회 → 1회, HTTP Basic 성공 5분 기억(BCrypt 생략, 매번 비밀번호·상태 확인), 감사 로그 전체 건수 30초·목록 건수 설정 60초 캐시, 카운터 정리 1초에 1회로 제한, gzip 압축 (총 144개 PASS, 1개 SKIP)
- [x] 유지보수 리뷰 반영: 계정 잠금 확인 NPE 수정, 세션을 실제로 PostgreSQL(`SPRING_SESSION`)에 저장(Spring Session JDBC, 안 쓰던 Redis·Bucket4j 제거), `schema.sql` 삭제(마이그레이션이 유일한 스키마 기준), 역할·상태·감사 작업 이름 상수화(`AdminRoles`, `MemberStatus`, `AuditAction`), 로그인 화면 Thymeleaf 템플릿화, `CredentialSessionGuard` → `SessionAccountGuard`, 날짜 표시 형식 공통화(`DisplayTime`), 통합 테스트 공통 기반(`WebIntegrationTest`)으로 중복 제거·Spring 컨텍스트 약 9개 → 5개 (총 148개 PASS, 1개 SKIP)
- [x] 테스트 리뷰 반영: 세션 저장소를 마이그레이션 테이블(H2·실제 PostgreSQL)에서 검증·로그아웃 시 세션 행 삭제, IP별 로그인 제한·잠금 해제 후 로그인을 HTTP로 검증, 운영 프로필 프록시 헤더(X-Forwarded-For/Proto) 검증, 비밀번호·아이디 규칙 공통화(`AccountRules`)와 모든 요청 검증, 템플릿·관리자 스크립트 CSP 검사 테스트, 관리자 화면 브라우저 테스트(Playwright, opt-in), 설정 테스트 1,100줄을 4개 클래스로 분리 (총 177개: 171개 PASS, 6개 SKIP — PostgreSQL 2·브라우저 4)
- [x] 서비스 시간대 설정: 사이트 설정 `site.time_zone`(기본 Asia/Seoul, 잘못된 시간대는 저장 거부, 저장 즉시 반영)으로 화면 시각을 서버 시간대와 따로 표시(`ServiceTimeZone`, `DisplayTime` 빈), 감사 로그 안내 문구에 현재 시간대 표시 (총 183개: 177개 PASS, 6개 SKIP)
- [x] 문서 언어 설정: 사이트 설정 `site.language`(기본 ko, BCP 47 언어 태그만 허용, 저장 즉시 반영)를 로그인 화면·관리자 공통 레이아웃의 `<html lang>`에 출력(`SiteLanguage`), 페이지 템플릿 검사 테스트, 설정 캐시 공통화(`CachedSetting`) (총 189개: 183개 PASS, 6개 SKIP)
- [x] 확장성·아키텍처 리뷰(10건) 및 작업 규칙 추가: `AGENTS.md` "코드 구조와 재사용"(공통 코드 목록, 복사 금지·두 번째 사용 시 분리, 분기 추가 대신 추가로 확장, 클래스 크기·책임, 모듈 경계, 협의 대상) — 코드 변경 없음
- [x] 아키텍처 리뷰 1~5 반영: 관리자 스크립트 공통화(`common-ui/api.js`·`dialogs.js`, 863줄 → 656줄), 목록 화면 공통(`AdminListPage`)·CSRF 쿠키를 모든 관리자 화면에 자동 발급, `@AdminPage` 마커(레이아웃 값 자동), 설정 정의 목록(`SiteSettingDefinitions`·`SiteSettingRegistry`: 시드·저장 검증·값 유형 고정, 저장 후 이벤트로 캐시 비우기, `admin.page_size` 1~100·`point.enabled` true/false 검증), 계정 생성 공통(`AccountService`) (총 200개: 194개 PASS, 6개 SKIP)
- [x] 아키텍처 리뷰 6~7 반영: 회원 완전 삭제를 `MemberPurgeService`로 분리하고 모듈별 `MemberDataCleaner`(회원 계정·포인트·감사 로그·방문 기록)로 확장, 빠진 모듈을 잡는 JPA 모델 검사 테스트, 감사 로그를 기록(`AuditRecorder`)과 조회(`AuditLogQueryService`)로 분리 (총 201개: 195개 PASS, 6개 SKIP)
- [x] 아키텍처 리뷰 나머지 반영: `MemberAdminService`를 조회(`MemberQueryService`)·화면 변환(`MemberViews`)과 분리(299줄·의존성 11개 → 164줄·8개), 회원 상태·관리자 역할을 enum으로 저장(`MemberStatus`, `AdminRole`, 컬럼 그대로), 회원그룹 엔티티·저장소를 `member` 패키지로 이동, 관리자 컨트롤러를 기능별 패키지로 분리, 대화상자 오류 상자·버튼 줄 템플릿 조각(`admin/dialogs.html`) (총 202개: 196개 PASS, 6개 SKIP)
- [x] DB 저장 시간대 설정: 시각을 서버(JVM) 시간대가 아닌 환경변수 `JAVABOARD_STORAGE_TIME_ZONE`(기본 Asia/Seoul, 잘못된 값은 기동 실패) 기준으로 저장·조회(`StorageTimeZone` → Hibernate `hibernate.jdbc.time_zone`, `Instant`를 일반 TIMESTAMP로 바인딩), H2·실제 PostgreSQL에서 저장 값 검증 (총 207개: 200개 PASS, 7개 SKIP)
- [x] 시각 기록 규칙: 모든 작업에서 시각·날짜를 서버 시간대가 아닌 환경설정 시간대로 기록(서버는 미국, 서비스는 한국 같은 경우 대비) — `AGENTS.md` 핵심 원칙 7·`CLAUDE.md`에 규칙 추가, 서버 시간대 API(`LocalDate.now()`, `ZoneId.systemDefault()`, `new Date()`, `CURRENT_TIMESTAMP` 등) 사용을 막는 소스 검사 테스트(`ServerTimeZoneUsageTest`), 소스 검사 도우미 공통화(`support/SourceRules`) (총 209개: 202개 PASS, 7개 SKIP)
- [x] 회원가입·마이페이지·회원 탈퇴: `/register`(누구나, 관리자가 만든 활성 `INDIVIDUAL` 그룹이 있을 때만 소속), `/my/profile`(닉네임·이메일·비밀번호 변경, 현재 비밀번호 확인), `/my/withdraw`(비밀번호 확인 후 `WITHDRAWN`, 로그아웃·세션 삭제), 로그인 후 관리자는 대시보드·회원은 마이페이지로 이동, `/my/**`는 회원만, 감사 `MEMBER_REGISTER`·`MEMBER_UPDATE`·`MEMBER_WITHDRAW`(같은 트랜잭션), 모바일 우선 Tailwind 화면(`site.css` 별도 빌드), 360px·데스크톱 브라우저 테스트 (총 220개: 212개 PASS, 8개 SKIP; 브라우저 6개 PASS)
- [x] 마이페이지 경로를 `/mypage/**`에서 `/my/**`로 변경(`/my/profile`, `/my/withdraw`, 템플릿 `templates/my/profile.html`, 감사 경로 포함)
- [x] 사이트 기본 골격: 홈(`/`, 누구나) + 공통 레이아웃(`layouts/default`·`narrow`)과 조각(`fragments/head`·`header`·`sidebar`·`footer`·`form`), 데스크톱 2컬럼(본문 3/4·사이드바 1/4)·모바일 1컬럼(로그인 카드 먼저), 햄버거 메뉴, 사이드바 로그인/프로필 카드(회원그룹 뱃지, 마이페이지·관리자 포털·로그아웃), 푸터(서비스 시간대·현재 시각·저작권), 최근 게시글·게시판 위젯 자리, 회원 로그인 후 홈으로 이동, `@SitePage` 표시 (총 230개: 220개 PASS, 10개 SKIP; 브라우저 8개 PASS)
- [x] 입력 폼 필수 항목 표시: 라벨 옆 작은 빨간 `*`(화면 낭독기 "필수", `aria-required`), 폼 위 안내 문구, 도움말을 입력칸 바로 아래로(오류는 그 아래) — 회원가입·마이페이지·탈퇴 대화상자 (총 231개: 221개 PASS, 10개 SKIP; 브라우저 8개 PASS)
- [x] 관리자 폼 필수 항목 표시: 회원 등록, 관리자 추가·수정, 회원그룹 등록·수정, 사이트 설정 폼의 필수 항목 13개에 같은 `*`와 안내(공통 조각 `fragments/form :: requiredMark`·`requiredNote`), 누락 검사 테스트 (총 232개: 222개 PASS, 10개 SKIP; 브라우저 8개 PASS)
- [x] 필수/선택 표시 하나로 정리: 관리자 폼 선택 항목의 "(선택)" 문구 삭제(`*` 없는 항목이 선택), 관리자 비밀번호 변경 칸 도움말에 "바꾸지 않으려면 비워 두세요", `RequiredFieldMarkTest`가 "(선택)" 재등장 검사 (총 232개: 222개 PASS, 10개 SKIP; 브라우저 8개 PASS)
- [x] 홈 화면 정리: 헤더의 비로그인 로그인·회원가입 링크와 사이드바 로그인 카드의 안내 문구 삭제(로그인·회원가입은 사이드바 카드에서만), 카드의 "회원가입" 줄바꿈 방지 (총 233개: 223개 PASS, 10개 SKIP; 브라우저 8개 PASS)
- [x] SNS 회원가입·로그인·연동(네이버·카카오·구글·애플, Spring Security OAuth2 Client): 설정된 SNS만 버튼 표시(로그인·회원가입·사이드바), 처음이면 바로 가입(이메일·닉네임이 없거나 쓰이면 `/register/social`에서 입력), 같은 이메일 계정은 그 비밀번호 확인 후 연동, 마이페이지 연동·해제, 자동 아이디(`<SNS>_xxxxxxxx`) 1회 변경, 비밀번호 없는 계정(V3: `password_hash` NULL 허용, `username_generated`), 로그인 화면을 사이트 레이아웃으로 이동, 감사 `SOCIAL_LOGIN_SUCCESS`·`MEMBER_SOCIAL_REGISTER/LINK/UNLINK`·`MEMBER_USERNAME_CHANGE` (총 249개: 236개 PASS, 13개 SKIP; 브라우저 11개 PASS; PostgreSQL 마이그레이션 3개 PASS)
- [x] README에 SNS 로그인 설정 안내 추가: `.env`에 넣을 `JAVABOARD_OAUTH_*` 예시(값 없음)와 작성 규칙(따옴표·`export` 금지, `.p8` 파일 권한), SNS별 콜백 주소·동의 항목, 재시작 후 확인 방법, 키를 관리자 화면·DB가 아닌 `.env`에 두는 이유, 환경변수 표·줄바꿈 등 README 가독성 정리 (문서만 변경, 테스트 변화 없음: 총 249개)
- [x] 관리자에서 사용할 SNS 선택: 사이트 설정 `social.<id>.enabled`(BOOLEAN, 기본 true, SNS마다 `SocialLoginSettings`가 자동 정의·시드), 키 설정 + 사용인 SNS만 버튼·로그인 시작·콜백 허용, 저장 즉시 적용 (총 252개: 239개 PASS, 13개 SKIP; 브라우저 11개 PASS)
- [x] 키 없이 SNS 버튼 확인: 개발 전용 `./gradlew bootRunFakeSns`(가짜 네이버·카카오·구글·애플을 127.0.0.1:8089에 띄워 연결, 입력한 사람으로 가입·로그인, prod 거부, `FakeSocialServer`를 `src/testFixtures`로 옮겨 테스트와 공유·운영 jar 제외) (총 255개: 242개 PASS, 13개 SKIP)
- [x] 사이드바 로그인 카드 정리: 버튼 문구 "로그인"(javaboard 제거), 카드의 SNS 버튼 삭제(SNS는 로그인·회원가입 화면에만), 쓰지 않게 된 SNS 조각의 2열 변형 삭제 (총 255개: 242개 PASS, 13개 SKIP; 브라우저 11개 PASS)
- [x] 헤더 메뉴 정리: "홈"(로고가 홈 링크)과 "게시판 (준비 중)" 삭제, 비로그인 헤더는 로고만(햄버거도 숨김), 로그인 회원은 계정 링크·모바일 햄버거 유지 (총 255개: 242개 PASS, 13개 SKIP; 브라우저 11개 PASS)
- [x] 이용약관·개인정보처리방침 관리: 관리자 "약관·방침" 화면(`/admin/policies`)에서 일반 텍스트 본문 입력·수정(사이트 설정 `policy.terms`·`policy.privacy`, 최대 30,000자, `SITE_SETTING_UPDATE` 감사), 공개 화면 `/policies/{terms|privacy}`(최종 수정은 날짜만)와 푸터 링크, 관리자 메뉴 항목 공통 조각 `admin/nav :: item` (총 260개: 246개 PASS, 14개 SKIP; 브라우저 12개 PASS)
- [x] 회원가입 약관 동의: 일반 가입(`/register`)과 SNS 가입(`/register/social`)에 이용약관·개인정보처리방침 필수 동의 체크("전체 동의", 각 문서 "보기" 새 창), 동의 시각을 `users.terms_agreed_at`·`privacy_agreed_at`(V4)에 저장, 새 SNS 회원은 항상 가입 화면에서 동의 후 가입 (총 261개: 247개 PASS, 14개 SKIP; 브라우저 12개 PASS; PostgreSQL 마이그레이션 3개 PASS)
- [x] 가입 화면 약관 "보기"를 새 창 대신 같은 화면의 팝업으로 표시(닫기·Esc·바깥 누르기로 닫음, 뒤 화면 스크롤 고정), 약관 본문 마크업을 공개 화면과 공용 조각 `fragments/policy :: document`로 분리 (총 261개: 247개 PASS, 14개 SKIP; 브라우저 12개 PASS)
- [x] 관리자·회원 로그인 화면 분리: 관리자 `/admin/login`(아이디·비밀번호만, SNS·회원가입 없음, 로그아웃 `/admin/logout`), 회원 `/login`, 보안 체인 분리(`/admin/**` 전용), 각 화면은 다른 종류 계정을 잘못된 비밀번호처럼 거부하고 실패로 셈, 관리자 로그인 감사 `ADMIN_LOGIN_SUCCESS` (총 267개: 252개 PASS, 15개 SKIP; 브라우저 13개 PASS)
- [x] 범용 ACL 2종(기존 `acl_policies` 사용, 새 테이블 없음): 회원 ACL(`MemberAclService`·`@PreAuthorize("hasPermission(#id, 'BOARD', 'READ')")`, EVERYONE·MEMBERS·USER·GROUP, 우선순위·DENY 우선, 규칙 없으면 거부, BOARD→BOARD_GROUP 같은 상위 상속, 대상 종류는 `AclResourceType` 빈, 관리자 화면 공통 권한 표 `AclRuleService`·`/api/admin/acl/{종류}/{키}`, `ACL_UPDATE` 감사)과 관리자 메뉴 권한(관리자 계정별 없음·보기·관리, `@AdminMenu`+인터셉터로 모든 관리자 화면·API에 적용, 권한 없는 메뉴 숨김, 슈퍼 관리자 전체·대시보드는 모두, 새 관리자는 권한 없음, 기존 관리자는 V5 시드로 유지, `PUT /api/admin/users/{id}/menu-permissions`·`ADMIN_PERMISSION_UPDATE` 감사) (총 277개: 262개 PASS, 15개 SKIP; 브라우저 13개 PASS; PostgreSQL 마이그레이션 3개 PASS)
- [x] ACL 보안 리뷰 반영: 대상에 규칙이 하나라도 있으면 상위 상속 안 함(체크 안 한 작업이 상위 권한으로 열리지 않게), 저장 시 화면에 없는 DENY·다른 우선순위 규칙 유지(`hiddenRules` 표시, 겹치는 체크는 저장 안 함), 메뉴 권한 확인 뒤에만 대상 존재 응답, 관리자 세션은 회원 ACL에서 "모든 방문자"로만, 관리자 삭제 시 메뉴 권한 규칙 삭제, 관리자 메뉴 판정은 요청 작업 권한만 확인 (282개 중 267개 PASS, 15개 SKIP)
- [x] ACL 성능 리뷰 반영: 관리자 메뉴 권한을 요청당 1번 조회(`RequestMemo`, 전에는 일반 관리자 화면마다 8~9번 더), 권한 표 저장·조회 N+1 제거, 회원 ACL 목록 일괄 판정 `allowedKeys`(상속 단계마다 쿼리 1번)와 회원 주체 요청당 1번 계산, `@AdminMenu` 조회 캐시, V6 `idx_acl_subject` 추가·중복 `idx_acl_lookup` 삭제, 쿼리 수 테스트 `AclQueryCountTest` (286개 중 271개 PASS, 15개 SKIP; 브라우저 13 PASS; PostgreSQL 마이그레이션 3 PASS)
- [x] ACL 유지보수 정리: 주체 기준 규칙 삭제(`deleteBySubject`, 회원그룹 서비스는 `AclRuleService.forget`)와 화면 규칙 교체(`replaceDefaultAllow`)를 저장소 한 곳으로, `@AdminMenu`는 레지스트리만 읽고 사이드바 항목은 `item(키, 아이콘)`(주소·이름 자동, 모르는 키는 오류), 안 쓰는 `ROLE`·`EXECUTE` 삭제, `allowedKeys` 나눔 (287개 중 272개 PASS, 15개 SKIP; 브라우저 13 PASS)
- [x] ACL 확장성·아키텍처 리뷰 반영: 판정 규칙·주체 값을 `security.acl`로 옮기고 그룹 삭제는 이벤트(`MemberGroupDeletedEvent`)로 알려 패키지 순환 제거, 주체 종류 확장 빈 `AclSubjectSource`(기존 4종 이전), `@PreAuthorize`의 모르는 대상 종류·권한과 잘못된 관리자 메뉴·예약 이름은 오류, `ACL_UPDATE` 감사에 추가·삭제 내역 (288개 중 273개 PASS, 15개 SKIP)
- [x] ACL 버그 리뷰 6건 수정: 화면 규칙 교체를 id 한 목록으로 삭제(규칙 수천 개에서 쿼리가 너무 길어지던 문제), 보기 없이 관리만 있는 규칙을 "관리"로 보이던 표시 수정, 표에 행이 없는 주체(없어진 그룹 코드 등)의 규칙은 저장 때 지우지 않고 `hiddenRules`로 셈, `hasPermission`의 대상 종류 null·오타를 id가 null이어도 오류로, V7 CHECK 제약(enum에 없는 값 차단)·삭제된 관리자 규칙 정리 (292개 중 277개 PASS, 15개 SKIP; PostgreSQL 마이그레이션 3 PASS)
- [x] 게시판 1단계(게시판 그룹·게시판 관리 + ACL 연결): V8 `board_groups`·`boards`, 관리자 "게시판 그룹"·"게시판 관리" 화면(등록·수정·삭제, 게시판이 있는 그룹 삭제 금지, 감사 `BOARD_GROUP_*`·`BOARD_*`), ACL 대상 종류 `BOARD_GROUP`·`BOARD`(게시판은 그룹 권한 상속, 권한 읽기·글쓰기·답글·댓글·관리, `REPLY`·`COMMENT` 추가), 새 그룹 기본 권한, 공용 권한 표 대화상자(`admin/acl :: dialog`, `acl.js`)와 등록·수정 대화상자 도우미(`adminDialogs.editor`), 게시판별 삭제된 댓글 표시 설정(문구 표시·숨김) (298개 중 282개 PASS, 16개 SKIP; 브라우저 14 PASS; PostgreSQL 마이그레이션 3 PASS)
- [x] 게시판 2단계(공개 게시판): V9 `articles`, `/boards/{코드}` 목록(공지·스레드 답글 정렬·N 표시·검색·페이지·같은 그룹 탭)·글 보기(이전/다음 글, 세션당 조회 1회)·글쓰기·답글·수정·삭제(답글 있으면 불가)·공지, READ/WRITE/REPLY/MANAGE 권한 판정, 홈 최근 글·그룹별 위젯과 사이드바 게시판 메뉴, 403/404 안내 화면, 글 있는 게시판 삭제 금지, 회원 완전 삭제 시 작성자 연결 끊기, 감사 `ARTICLE_*`, 공통 `BoardAccess`·`MemberDisplayNames`·`recordContentAction`·`DisplayTime.formatShort`·`fragments/board` (309개 중 292개 PASS, 17개 SKIP; 브라우저 16 PASS; PostgreSQL 마이그레이션 3 PASS)
- [x] 게시판 3단계(댓글): V10 `article_comments`, 글 아래 댓글·답글 2단계(답글의 답글은 같은 댓글 아래), COMMENT 권한·작성자 수정·작성자/관리자 삭제, 답글 있는 댓글 삭제 시 게시판 설정대로 "삭제된 댓글입니다." 표시 또는 숨김(답글은 유지)·마지막 답글과 함께 정리, 다른 회원 댓글이 달린 글은 작성자 삭제 금지, 목록 댓글 수 [N], 답글·수정 폼 그 자리 열기(`board.js`), 감사 `COMMENT_*`, 공통 `fragments/board :: commentForm`·테스트 기반 `BoardWebTest` (315개 중 298개 PASS, 17개 SKIP; 브라우저 16 PASS; PostgreSQL 마이그레이션 3 PASS)
- [x] README.md "문서 안내"에 빠진 `README.md`(이 문서)와 `docs/prompts/README.md`(작업 기록 규칙·진행 현황) 추가 (문서만 변경, 테스트 변화 없음: 총 315개)
- [x] 감사 로그를 목적별 4개 테이블로 분리(V11): 관리자 `admin_audit_logs`(기존 `admin_access_logs` 이름 변경), 회원 `member_audit_logs`, 게시판 `board_audit_logs`(`board_id`), 보안 `security_audit_logs`(로그인 성공·인증/인가 실패). 기존 행은 작업별로 옮김, 관리자 화면 4개(메뉴 권한 따로, 기존 감사 로그 권한자는 새 메뉴 권한도 받음), 대시보드 로그인 성공·실패는 보안 로그 기준, 공통 `AuditLogEntry`·`AuditLogReader`·`AuditLogScreen` (317개 중 300개 PASS, 17개 SKIP; 브라우저 16 PASS; PostgreSQL 마이그레이션 3 PASS)
- [x] 게시판 입력 보안 리뷰(SQL 인젝션·CSRF·XSS 모두 대응 확인)와 보완: 제목·내용·댓글의 제어 문자 거부(`@PlainText`, NUL이 PostgreSQL 오류로 500이 되던 문제), 게시판 쓰기 요청의 CSRF 토큰 누락·위조 403 테스트, 제목에 넣은 HTML·스크립트가 모든 화면에서 글자 그대로 보이는지 테스트, 테스트 도우미 `postForm` (321개 중 304개 PASS, 17개 SKIP)
- [x] 배너 관리(V12 `banner_groups`·`banners`·`banner_daily_stats`): 정해진 자리(홈 상단·사이드바 하단·게시판 상단)에 그룹 배치, 이미지(업로드·내용으로 형식 확인)·애드센스(ID만 저장, 태그는 사이트가 작성, 광고 있을 때만 구글 허용 CSP) 배너, 게시 기간·기기·순서, 일별 노출·클릭 통계 화면(클릭률), 메모리 묶음 집계(관리자가 정하는 반영 주기 5~3600초), 클릭 IP당 하루 1번·로봇 제외, 감사 `BANNER_GROUP_*`·`BANNER_*`, 공통 `Codes`·`SiteSettingDefinition.number`·`PageContentSecurityPolicy` (337개 중 320개 PASS, 17개 SKIP; 브라우저 포함 334 PASS; PostgreSQL 마이그레이션 3 PASS)
- [x] 회원 간 쪽지(V13 `messages`·`message_blocks`): 1대1 원칙에 여러 명(최대 10명) 발송은 받는 사람마다 1행, 닉네임으로만 지정(서버 확인 후 이름표), 서로 차단(양방향, 알리지 않음, 받을 수 없는 이유는 같은 문구), 쪽지 창(새 창 팝업·휴대폰은 새 탭, 탭 받은/보낸 쪽지함·쪽지 보내기·차단 목록), 헤더·사이드바 ✉ 안 읽은 수 뱃지(쪽지 창에서 읽으면 갱신), 글쓴이 옆 "쪽지", 양쪽 삭제 후 행 삭제, 남의 쪽지 403, 하루 발송 한도 `message.daily_send_limit`, 감사 `MESSAGE_SEND`·`MESSAGE_BLOCK`·`MESSAGE_UNBLOCK`, 완전 삭제 정리, 공통 `site-ui/common.js`·`layouts/popup.html`·`fragments/message.html` (346개 중 327개 PASS, 19개 SKIP; 브라우저 19 PASS; PostgreSQL 마이그레이션 3 PASS)
- [x] 금지어: 글·댓글·쪽지 금지어(닉네임에도 적용), 닉네임 전용 금지어(기본 admin·관리자·운영자 등, 글·쪽지에서는 허용), 허용어(예외), 포함만 돼도 걸림·띄어쓰기·특수문자·대소문자 무시, 걸리면 저장하지 않고 어떤 단어인지 알림(쓰던 글 유지), 관리자 화면 "금지어"(`/admin/word-filter`)·API, 사이트 설정 3개(`word_filter.*`, 스키마 변경 없음), 공통 `@NoBannedWords`·`WordFilter` (354개 중 334개 PASS, 20개 SKIP; 브라우저 20 PASS)
- [x] 현재 접속자(V14 `current_visitors`): 공개 사이드바에 "현재 접속자 N명"(합계만), 회원 id·비회원 IP+브라우저 기준 1명·로봇 제외, 허용시간 사이트 설정 `presence.window_minutes`(기본 5분, 1~60), 기본 DB·설정 `JAVABOARD_PRESENCE_STORE=redis`로 Redis 전환(`PresenceStore`), 해시 키만 저장, 쓰기 간격·수 캐시로 DB 부하 줄임, 공통 `service/visitor/VisitorAgent` (360개 중 340개 PASS, 20개 SKIP; 브라우저 20 PASS; PostgreSQL 마이그레이션 3 PASS)
- [x] 일별·월별 방문자 통계(V1 `visit_logs`·`daily_visit_stats` 사용, 스키마 변경 없음): 하루 처음 화면을 연 사람 1명(회원 계정·비회원 IP+브라우저, 로봇·관리자 화면 제외), 해시 키만 저장·31일 뒤 삭제, 관리자 "방문자 통계"(오늘·어제·이번 달·전체·최대, 일별·월별 표), 사이드바 표시 설정 `visit.show_in_sidebar`(기본 끔, 오늘·이번 달 숫자만), 공통 `service/visitor/VisitorIdentity` (367개 중 346개 PASS, 21개 SKIP; 브라우저 21 PASS)
- [x] 쪽지함 검색(제목+내용·제목·내용 선택, 자기 쪽지함에 남은 쪽지만)과 목록 검색 공통화(`dto/common/TextSearch`·`SearchField`, `repository/common/TextMatch`, `fragments/search.html`); 게시판 검색(글쓴이 포함)은 기존 기능을 공통 코드로 옮김 (368개 중 347개 PASS, 21개 SKIP; 브라우저 21 PASS)
- [x] 검색어 통계(V15 `search_logs`·`daily_search_stats`): 게시판 목록 검색만 기록(쪽지함 제외, 첫 페이지, 로봇 제외), 검색마다 원본 1줄(회원 id·IP 없음, `search.log_retention_days` 기본 90일 뒤 삭제) + 날짜·게시판·검색어별 검색한 사람 수(하루 1명 1번, 계속 보관), 관리자 "검색어 통계"(기간·게시판별 인기 검색어 50개·최근 검색 50건); 공통 `UpdateOrInsert`·`DateRange`·`SeenToday`·`admin/stats :: period` (373개 중 352개 PASS, 21개 SKIP; 브라우저 22 PASS; PostgreSQL 마이그레이션 3 PASS)
- [x] IP 차단(V1 `access_blocks` 사용, 스키마 변경 없음): 관리자 "IP 차단"에서 IPv4 주소·대역(/8~/32, 대역 첫 주소로 저장, 사유·종료일) 등록·수정·삭제, 공개 화면 전체 403(관리자 영역 제외, "내 IP 포함" 표시), 캐시 30초·저장 즉시 반영, `IP_BLOCK_*` 감사; 공통 `service/block/IpRange` (382개 중 359개 PASS, 23개 SKIP; 브라우저 23 PASS)
- [x] 게시글 추천·비추천(V16 `article_votes`, `boards.use_recommend`·`use_disrecommend`·`show_votes_in_list`, `articles.recommend_count`·`disrecommend_count`): 게시판 관리에서 게시판마다 추천·비추천 따로 켜기와 목록 추천 수 표시, 글보기 버튼(회원 1표, 다시 누르면 취소, 다른 버튼은 변경, 자기 글 불가), 누가 무엇을 눌렀는지 `article_votes`에 기록, 글 삭제·회원 완전 삭제 시 정리 (388개 중 365개 PASS, 23개 SKIP; 브라우저 23 PASS; PostgreSQL 마이그레이션 3 PASS)
- [x] 게시글·댓글 신고(V17 `board_reports`, `boards.use_report`): 게시판 관리에서 게시판마다 신고 사용, 관리자 "신고 관리"에서 신고 항목(사이트 설정 `report.reasons`, 한 줄에 하나) 편집과 신고 내역 목록(게시판별, 같은 대상 신고 수, 삭제된 글 표시), 회원은 다른 사람의 글·댓글을 한 번씩 신고(항목 또는 "기타"+사유 필수, 사유 500자), 글 삭제·회원 완전 삭제 후에도 신고는 남음 (395개 중 371개 PASS, 24개 SKIP; 브라우저 24 PASS; PostgreSQL 마이그레이션 3 PASS)
- [x] 알림(V18 `notifications`·`notification_channel_settings`): 쪽지 받음·내 글에 댓글·내 댓글에 답글·내 글에 답글 알림(자기 행동 제외, 한 사람에게 중복 없음, 게시판·쪽지 모듈은 이벤트만 발행), 알림 페이지(읽음·모두 읽음·개별/전체 삭제, 쪽지는 쪽지 창), 로그인 박스·마이페이지 안 읽은 수, 로그인 후 첫 화면 새 알림 창(회원이 끌 수 있음, 웹·앱 푸시는 이후); 공통 `domain/common/Summary` (401개 중 377개 PASS, 24개 SKIP; 브라우저 24 PASS; PostgreSQL 마이그레이션 3 PASS)
- [x] 로그인 실패 차단(비밀번호 대입 공격 방어, V19 `users.login_failed_since`): 관리자 사이트 설정 `login.*`(실패를 세는 시간·차단 시간·IP+아이디별·IP별·아이디별 실패 횟수)으로 3단 제한 — 같은 IP가 같은 아이디로 실패하면 그 IP에서 그 아이디만, 한 IP가 여러 아이디로 실패하면 그 IP, 여러 IP에서 한 아이디로 실패하면 그 계정(DB) 차단; 24시간 안에 다시 차단되면 두 배씩(최대 24시간), 로그인 화면에 "로그인 오류가 과도하게 발생하여 N분 동안 로그인이 차단되었습니다." (410개 중 386개 PASS, 24개 SKIP; 브라우저 24 PASS; PostgreSQL 마이그레이션 3 PASS)
- [x] 게시글 투표(V20 `polls`·`poll_options`·`poll_votes`·`poll_vote_options`, `boards.use_poll`): 게시판 관리에서 게시판마다 투표 사용, 글쓴이가 글당 투표 1개(제목·시작/마감 일시·항목 2~10개·1개 또는 최대 N개 선택·결과 즉시/참여 후/마감 후 공개), 회원 1번 무기명 투표(바꿀 수 없음, 회원 ID 유니크), 참여자가 생기면 마감 일시만 수정·지금 마감, 마감 후 수정 불가, 참여자 있는 투표·글은 글쓴이가 삭제 불가; 공통 `ArticleDeletingEvent`·`DisplayTime.fromInput`/`toInput` (416개 중 392개 PASS, 24개 SKIP; 브라우저 24 PASS; PostgreSQL 마이그레이션 3 PASS)
- [x] 봇 차단(User-Agent)·User-Agent 통계(V21 `user_agent_daily_stats`): 관리자 "봇 차단"에서 막을 User-Agent 문자열(사이트 설정 목록, 한 줄에 하나, 포함되면 대소문자 무시)·빈 User-Agent 차단·robots.txt 편집, 공개 화면 403·빈 본문(관리자 영역·/robots.txt 제외), 규칙별 차단 횟수(서버 메모리); 관리자 "User-Agent 통계"에서 일별·월별 요청·차단 수와 하루·한 달 상위 100개(봇 표시·걸리는 규칙); 공통 `Sha256`·`SettingLines`·`StatsMonth`·`AdminArea` (421개 중 397개 PASS, 24개 SKIP; 브라우저 24 PASS; PostgreSQL 마이그레이션 3 PASS)
- [x] 게시글 첨부 파일(V22 `article_attachments`·`attachment_downloads`·게시판 첨부 설정): 게시판별 사용·개수·크기·허용 확장자·이미지만·이미지 위치(위/아래)·표시 너비(넓은 이미지는 작은 사본)·원본 보기, 파일은 웹 밖 무작위 이름으로 저장하고 권한 확인 후 애플리케이션만 전송(nosniff·sandbox), 받기 권한 DOWNLOAD 분리(기존 READ 규칙 복사), 받기·원본 보기마다 회원·IP·브라우저 기록(관리자 "다운로드 기록", 보관 365일), 글 삭제 시 파일 삭제·기록 유지; 공통 `ImageType`·`LocalFiles`·`VisitorAgent.forStorage`·`admin/stats :: boardFilter` (426개 중 402개 PASS, 24개 SKIP; 브라우저 24 PASS; PostgreSQL 마이그레이션 3 PASS)
- [x] 관리자 왼쪽 메뉴 UX 수정: 화면 높이에 고정된 사이드바가 스크롤되지 않아 아래쪽 메뉴가 밝은 본문 배경 위로 넘쳐 흐리게 보이던 문제 — 사이드바 안에서 세로 스크롤(어두운 얇은 스크롤바, 끝에서 페이지까지 스크롤되지 않음), 현재 화면 메뉴가 안 보이면 열 때 가운데로 보이게(공통 `common-ui/nav.js`, 휴대폰 가로 메뉴도 같음) (427개 중 402개 PASS, 25개 SKIP; 관리자 브라우저 14 PASS)
- [x] 웹편집기(Tiptap, V23 `editor_images`·`boards.content_editor`·`articles.content_format`/`content_doc`): 게시판마다 텍스트만/웹편집기, 관리자 "웹편집기"에서 기능별 허용·금지와 언제나 금지되는 규칙 표시, 편집기 JSON을 서버가 검사해 허용한 것만 저장하고 화면 HTML은 서버가 만듦(볼 때도 다시 검사), 이미지는 내용 확인한 PNG·JPEG·GIF·WebP만(doc 등 거절)·그 글에 연결된 것만 표시, 유튜브는 영상 번호만 youtube-nocookie sandbox 플레이어, CSP `frame-src`에 그 주소만 추가 (442개 중 416개 PASS, 26개 SKIP — 브라우저 27개·PostgreSQL 3개 별도 PASS)
- [x] 약관·동의 정리(마이그레이션 없음, V1 `user_consents` 사용): 관리자 "약관·방침"에 개인정보 수집·이용 동의(필수)와 선택 항목 마케팅 정보 수신 동의·개인정보 제3자 제공 동의("사용" 체크, `policy.<id>.enabled`) 추가, 가입 화면은 이용약관·개인정보 수집·이용 동의 체크(개인정보처리방침은 "보기" 안내만)와 사용 중인 선택 항목, 회원 정보 "선택 동의"에서 비밀번호 없이 변경(`MEMBER_CONSENT_UPDATE`), 기존 회원은 그대로; 공통 `MemberLookup.requireActive`·`fragments/form :: policyView|optionalConsent` (445개 중 419개 PASS, 26개 SKIP; 회원·관리자 브라우저 16 PASS)
- [x] 나에게 쪽지 보내기 허용(메모장 용도): 다른 사람에게 보내는 쪽지와 같은 검사·금지어·하루 한도·감사, 받은·보낸 쪽지함 모두 표시, 자기 쪽지에는 차단 버튼 없음 (MessageWeb 12·Notification 6 PASS)
- [x] 쪽지함 목록 수 설정: 사이트 설정 `message.page_size`(기본 10, 5~50, 관리자 사이트 설정 화면), 쪽지 창(팝업)이 화면 내용 높이에 맞춰 커지거나 줄어듦; 메시지 테스트가 같은 컨텍스트의 브라우저 테스트가 남긴 쪽지에 걸리던 순서 문제도 정리 (MessageWeb 11·SiteSettingAdmin 23·CSP 3·쪽지 브라우저 2 PASS)
- [x] 새 글 표시 N 게시판별 설정(V24 `boards.new_mark_hours`): 게시판 관리 "새 글 표시(시간)"(쓴 뒤 몇 시간, 기본 24, 0이면 표시 안 함), 글 목록·홈 최근 글·위젯과 댓글(작성 시각 뒤)에 적용; 공통 `domain/board/NewMark`·`fragments/board :: newMark` (NewMark 1·BoardAdmin 7·BoardArticle 12·BoardComment 7·HomePageWeb 10·Flyway 5·AclQueryCount 3·CSP 3·필수 표시 1·관리자 브라우저 14·PostgreSQL 3 PASS)
- [x] 홈 "최근 게시글"의 새 글 표시 N을 제목 바로 뒤로 옮김(닉네임 앞에 있어 닉네임처럼 읽히던 문제) (BoardArticle 12·HomePageWeb 10·CSP 검사 3 PASS)
- [x] 금지어 수정: 글·댓글·쪽지 금지어가 닉네임에도 적용되던 것을 닉네임 금지어만 적용하도록 고침(관리자 화면 설명·문서도 수정) (WordFilterWeb 4·WordMatcher 3·SocialLoginWeb 15 PASS)
- [x] 관리자 "약관·방침" 화면 안내 문구 줄이기: 머리말 설명·"본문" 라벨·입력 도움말·"사용" 설명 삭제, 저장 버튼은 "저장"(입력칸 이름은 aria로 유지) (PolicyDocument·PolicyConsent 웹 7, 관리자 브라우저 14 PASS)
- [x] README.md 반영: 테스트 실행 방법 절 추가(관련 테스트만 기본, 전체·브라우저·PostgreSQL 테스트는 필요할 때), 문서 안내에 `docs/FEATURES.md`·`docs/COMMON_CODE.md` 역할 나눠 적음 (문서만 변경)
- [x] 토큰 사용 줄이기: 매 요청에 읽히는 `CLAUDE.md`(46KB→11KB)·`AGENTS.md`(24KB→5KB)에는 늘 지킬 규칙만 남기고, 기능별 상세는 `docs/FEATURES.md`, 공통 코드 목록은 `docs/COMMON_CODE.md`로 옮김(내용 삭제 없음, 코드 변경 없음). 테스트 범위 규칙(관련 테스트만)도 `CLAUDE.md`에 추가
- [x] 테스트 DB 안전장치 `TestDatabaseGuard`: `.env`를 읽은 셸에서 테스트가 실제 개발 DB에 붙어 `create-drop`으로 테이블을 지운 사고 후, H2(와 PostgreSQL 마이그레이션 테스트 임시 스키마)가 아니면 테스트 컨텍스트를 멈춤. 개발 DB는 빈 DB로 다시 만듦(V1~V12, 기존 데이터·관리자 계정 없음)

- [x] DB 파티셔닝(DB 생성 규칙): PostgreSQL에서 게시글·댓글·추천·첨부는 게시판별(LIST `board_id`, 게시판을 만들고 지울 때 서버가 파티션 생성·삭제), 감사 로그 4개·방문·검색·다운로드 기록은 월별(RANGE, 12개월 앞까지 미리 생성). V25(공통: 글에 딸린 행의 `board_id`, 묶음 외래 키), V26(`db/vendor/postgresql`: 파티션 전환), `service/partition` (FlywayMigration PASS, PostgresFlywayMigration 5 PASS, 전체 451개 중 422 통과·28 SKIP·1 실패(NewMarkTest, 수정 후 관련 33 PASS))
- [x] 관리자 회원 정보 수정·등록 검사 통일: 회원 목록 "정보 수정"(아이디 제외 닉네임·이메일·새 비밀번호, `PUT /api/admin/members/{id}`, 감사 `MEMBER_INFO_UPDATE`), 관리자 등록도 회원가입과 같은 규칙(`MemberAccountRules`: 중복 + 닉네임 금지어, 같은 필드 애너테이션). 중복 검사는 원래 있었음 (MemberManagement 25·MemberSelfServiceWeb 12·관리자 브라우저 14 등 PASS)
- [x] 환경설정 그룹·순서: 시스템 설정은 값만 수정·삭제 불가, 관리자가 추가한 설정은 수정·삭제 가능. 관리자가 그룹 추가·이름 변경·이동·삭제, 설정 ▲▼ 순서·그룹 변경, 처음엔 모듈별 그룹으로 자동 묶음. V27(`site_setting_groups`, `site_settings.group_id`·`sort_order`), `SiteSettingLayoutService`·`SiteSettingPlacement`·`MoveDirection` (SiteSettingLayout 4·SiteSettingAdminController 23 PASS, PostgresFlywayMigration 5 PASS, AdminScreensBrowser 14 PASS, 전체 457개 중 426 통과·28 SKIP·3 실패(수정 후 관련 테스트 PASS))
- [x] 관리자 메뉴 그룹·순서·메뉴 권한 화면: 사이드바를 그룹으로 나눠 표시(처음엔 기능별 자동 배치), 슈퍼 관리자 전용 "메뉴 관리"에서 그룹 추가·이름 변경·이동·삭제와 메뉴 ▲▼·그룹 변경, "관리자 관리"의 관리자별 "메뉴 권한" 창(그룹별 없음·보기·관리). V28(`admin_menu_groups`, `admin_menu_positions`), 메뉴 이름·아이콘·처음 자리는 `@AdminMenu`, 설정 그룹과 공통 코드 분리(`GroupedLayout`·`GroupedLayoutApi`·`admin/groups`·`groups.js`) (AdminMenuLayout 4 PASS, AdminScreensBrowser 15 PASS, PostgresFlywayMigration 5 PASS, 전체 462개 중 433 통과·29 SKIP·실패 0)
- [x] 포인트: 사이트 설정 "포인트"(사용 여부·로그인 하루 1회·쪽지·하루 쪽지 적립 한도·유효기간), 게시판별 포인트(글쓰기·읽기·댓글·글 삭제·댓글 삭제, 사용 여부), 읽기 음수 점수는 잔액 부족 시 차단, 작성자 삭제 시 회수+삭제 점수(관리자 삭제는 미회수), 관리자 지급(1명씩, 음수는 차감, 사유·알림·감사), 만료 작업, 회원 `/my/points`. V29(`point_once`·`board_point_settings`·`remaining_points`), V30(`point_histories` 월별 파티션). `PointLedger`·`ArticleReading` (PointTest 9·AdminScreensBrowser 16·PostgresFlywayMigration 6 PASS, 전체 473개 중 442 통과·31 SKIP·실패 0)
- [x] 작성 제한(도배 방지): 사이트 설정 "작성 제한"에서 글·댓글 각각 여러 시간 창 규칙(회원·새 회원·비회원 IP·비회원 전체 합계), 새 회원 기간, 가입 후 글·댓글·쪽지 대기 기간, 새 회원 쪽지 한도. 지운 글도 세는 `board_audit_logs` 기준, 게시판 관리자·관리자 제외, 거부 시 남은 시간 안내·쓰던 내용 유지. V31(감사 기록 인덱스), `service/posting`(`PostingLimits`·`RateRule`·`DurationText`) (PostingLimit 7·RateRule 3·PostgresFlywayMigration 6 PASS, 전체 483개 중 452 통과·31 SKIP·실패 0)
- [x] 닉네임 변경 제한: 사이트 설정 `member.nickname_change_wait`(그룹 "회원", 예: 30일·12시간, 기본 0)로 마지막 닉네임 변경 뒤 그 기간 동안 회원이 다시 바꿀 수 없게 함(가입 후 첫 변경은 바로, 관리자 수정은 제한 없음). `NicknameChangeLimit`, `DurationText`를 `service/settings`로 옮기고 `setting`·`subject` 추가 (MemberSelfServiceWebTest 13·SiteSettingAdminControllerTest 23·PostingLimitTest 7·RateRuleTest 3 PASS)
- [x] 게시글 복사·이동(게시판 관리자, 그누보드5 방식): 관리하는 게시판으로만, 복사는 작성자·본문·시각·조회수·추천·댓글·첨부·편집기 이미지·설문까지, 이동은 복사 후 원글 삭제(답글 있으면 거부, 포인트 회수 없음), 흔적 댓글은 설정 `board.copy_move_comment`. `ArticleCopyService`, `ArticleCopiedEvent`로 모듈별 복사, 감사 `ARTICLE_COPY`·`ARTICLE_MOVE` (ArticleCopyTest 3 PASS, 전체 487개 중 455 통과·31 SKIP·실패 1 → V11SplitAuditLogsTest 고친 뒤 1 PASS)
- [x] 회원 레벨: 레벨 1~최고 레벨(기본 10, 관리자가 2~100), 비회원 = 레벨 1, 새 회원·기존 회원 = 레벨 2, 관리자 계정은 항상 최고. 레벨 1 회원은 비회원과 같음(그룹·개인 권한 무시, 쪽지·추천·투표·신고 불가). 게시판 권한에 목록(LIST)을 읽기와 분리, "모든 방문자"·"모든 회원" → 레벨 1·2 규칙(권한 표는 "레벨 n 이상" 선택), 관리자 "회원 레벨"(이름·아이콘·최고 레벨, 위 레벨 사용 시 낮추기 거부), 회원 관리 레벨 열·필터·변경·"레벨 n 이상 → m" 일괄 변경, 닉네임 옆 레벨 표시(`member.show_level`). V32(`member_levels`, ACL LEVEL·LIST), `service/member/level`, 공용 `PublicImageStore` (MemberLevelAdmin 3·MemberLevelBoard 3·V32MemberLevels 1 PASS, 전체 496개 중 463 PASS·33 SKIP, 브라우저 29+`AdminScreensBrowserTest` 17 PASS, PostgreSQL 7 PASS)
- [x] 게시판 스킨·갤러리 스킨(V33 `boards.skin`): 코드에 든 스킨 빈(`BoardSkin`, 레지스트리 `BoardSkins`) 중 관리자가 게시판마다 선택, 스킨은 목록 모양만 바꿈(기본 `basic`·갤러리 `gallery`), 없는 값은 기본 스킨. 갤러리는 공지 줄 + 2/3/4칸 카드, 그림은 첫 이미지 첨부 → 첫 편집기 이미지 → 빈 그림(`ArticleThumbnails`·모듈별 `ArticleThumbnailSource`), 읽기 권한 없으면 빈 그림 (2026-12-07-board-skins.txt)
- [x] 관리자 공지 지정: 게시판 관리 → 게시판 행 "공지" 화면(`/admin/boards/{id}/notices`)에서 첫 글을 공지로 정하거나 해제(`PUT /api/admin/boards/{id}/articles/{articleId}/notice`, 감사 `BOARD_NOTICE_UPDATE`). 게시판 관리 권한(MANAGE) 회원의 기존 공지 지정은 그대로 (2026-12-07-admin-notices.txt)
- [x] 설치 매뉴얼 `INSTALL.md`(준비물, DB 준비, `.env`, 실행, 첫 슈퍼 관리자 만들기, 첫 설정, jar·systemd·nginx HTTPS 배포, 백업, 업데이트, 문제 해결), README "설치" 절, 설치 사항이 바뀌면 INSTALL.md를 고치는 규칙(CLAUDE.md·AGENTS.md) (2026-12-07-install-manual.txt)
- [x] 검색 1단계: 사이트 전체 검색(`/search`, 헤더 검색창, 읽기 권한 게시판만, 한 목록 + 게시판 탭, 정확도순·최신순, 검색어 표시, 댓글에서 찾음), 게시판 검색에 댓글·여러 단어 포함, V34 검색 대상 CHECK 확장, V35 PostgreSQL pg_trgm 인덱스, 사이트 검색도 검색어 통계에 기록 (2026-12-07-site-search.txt)
- [x] 최신글 스킨: 홈 화면 게시판 위젯 모양을 게시판마다 목록 스킨과 따로 선택(게시판 관리 "최신글 스킨"), 기본(제목·날짜 5줄)·갤러리(그림 카드 2칸 4개, 읽기 권한이 없으면 빈 그림). V36 `boards.latest_skin`, 공통 `Skin`·`SkinRegistry`(게시판 스킨과 공유)·`BoardSkinChoices`·`fragments/board :: picture` (GallerySkin 3·BoardAdmin 8·Flyway 5 PASS, 브라우저 33 PASS, PostgresFlywayMigration 9 PASS, 전체 511개 중 474 통과·37 SKIP·실패 0)
- [x] 권한 관리 메뉴(`/admin/acl`, 메뉴 `acl`): 게시판 그룹·게시판 권한을 한 표로(상위 따름·예외 표시), 레벨·회원그룹·회원별 허용·거부와 결정한 규칙, 수정은 기존 권한 표 창. `AclOverviewService`, `AclResourceType.entries()`·`label()`, `AclDecision.deciding`, `MemberAclService.subjectsOfMember` (AclOverview 3·AdminScreensBrowser 18 PASS, 전체 514개 중 477 통과·37 SKIP·실패 0)
- [x] Cloudflare Turnstile(사람 확인): 봇 차단 화면에서 사용·사이트 키·비밀 키·확인할 곳(사이트 첫 방문·회원가입·회원 로그인·관리자 로그인·글·댓글·쪽지 쓰기)·다시 확인 시간·첫 방문 예외 User-Agent 설정, 확인 화면 `/challenge`(이 화면만 CSP에 Cloudflare 허용), 통과 기록은 IP+브라우저 서명 쿠키(테이블 없음), Cloudflare 장애 땐 통과시키고 보안 로그, 비상 끄기 `JAVABOARD_TURNSTILE_DISABLED`, 비밀 설정 유형 `SECRET`(가려 보임) (Turnstile 4·TurnstilePass 3 PASS, 전체 521개 중 484 통과·37 SKIP·실패 0, AdminScreensBrowser 19·BoardScreensBrowser 2 PASS)
- [x] 아이디·비밀번호 찾기: SMTP 메일(`JAVABOARD_MAIL_*`, 링크 주소 `JAVABOARD_SITE_URL`, 설정 전에는 "준비 중"), 아이디는 가입 이메일로만 안내, 비밀번호는 1시간 한 번 쓰는 재설정 링크(토큰 SHA-256만 저장, 다른 세션 종료·잠김 해제·`MEMBER_PASSWORD_RESET`), 가입 여부가 드러나지 않는 같은 안내, 계정별 1분 1회, Turnstile 확인할 곳 `FIND_ACCOUNT`, 스키마 변경 없음(`email_verifications`), 테스트 힙 1GB·컨텍스트 캐시 16 (AccountRecovery 3·AccountRecoveryOff 1·MailSettings 2·Turnstile 4 PASS, 전체 528개 중 490 통과·38 SKIP·실패 0, Home·Member·Social 브라우저 7 PASS)
- [x] 출석체크(V37 `attendance_checks`): 달력과 하루 한 번 덕담 출석, 범위 안 무작위 포인트 × 배수(쓴 글자 수 = 서버가 뽑은 글자 수일 때), 선착순 등수별 보너스(기본 10명), N일마다 연속 출석 보너스, 이번 주 랭킹(출석 포인트 합계), 덕담 목록(본인 삭제 시 포인트 회수·그날 다시 출석 불가), 관리자 출석체크 메뉴(설정·날짜별 목록·삭제). 설정 저장 공통 `SettingChanges` 분리
- [x] 회원가입 중복·제출 제한: 아이디·이메일 중복은 어느 쪽인지 밝히지 않는 메시지(응답 시간도 맞춤), IP별 가입 제출 제한 `member.signup_limits`(기본 1분 3·1시간 10, 환경설정 "회원")
- [x] 내 글·내 댓글: 마이페이지 `/my/articles`·`/my/comments`(읽을 수 있는 게시판의 본인 글·지우지 않은 댓글, 최신순, 게시판별 탭), 게시판 탭 공통 조각 `boardTabs`(사이트 검색과 함께)
- [x] 출석체크 포인트 안내: 출석 화면에 "포인트 받는 방법"(기본·글자수 맞히기·선착순·연속 출석·합산·회수, 포인트를 켰을 때만, 출석 전에는 펼쳐서)
- [x] 출석체크와 포인트: 포인트 기능이 꺼져 있으면 출석할 수 없고 회원 화면에 "관리자에게 포인트 설정을 요청하세요" 안내, 덕담 금지어 검사 테스트·관리자 목록 이름 "글·댓글·쪽지·덕담 금지어"
- [x] 스크랩: 게시판 설정 "스크랩 가능"(V38 `boards.use_scrap`·`article_scraps`), 글 화면 스크랩·스크랩 취소, 마이페이지 `/my/scraps`(최신순·게시판 탭·삭제), 글 삭제·회원 완전 삭제 때 정리
- [x] 비밀글: 게시판 설정 비밀글 안 씀·작성자 선택·항상 비밀글(V39 `boards.secret_mode`, `articles.is_secret`, `article_comments.is_secret`), "내 것만 본다"(작성자·관리자·게시판 관리자만, 답글·답댓글은 따르지 않음, 원글 작성자도 남의 비밀 댓글 못 봄), 목록 🔒·403, 검색·첨부·편집기 이미지·추천·투표·스크랩·신고 제외, 징계용 전환(게시판 관리자는 글·댓글에서, 관리자는 게시판 관리 → 공지 목록), 공지도 비밀글 가능
- [x] 관리자 계정의 게시판 글쓰기와 1:1 문의: 관리자 계정이 사이트 게시판에서 글·답글·댓글을 쓰고 모든 게시판의 모든 권한을 가짐, 목록 범위 설정(V40 `boards.list_scope` 전체·본인 글만), 1:1 문의 스킨(답변 대기·완료, 고르면 항상 비밀글·본인 글만 등 제안), 답변은 댓글(비밀 아님), 답변 뒤 수정 잠금, 홈·검색·이전/다음 글에서 남의 문의 제외
- [x] 관리자 계정의 포인트·출석: 관리자 계정도 로그인·글·댓글·출석 포인트를 받고, 로그인 상자에서 포인트를 보고 `/my/points` 내역을 봄, 출석체크도 회원처럼
- [x] 팝업 공지: 새 창·레이어(막히거나 휴대폰이면 레이어), 게시 기간, 보일 곳(메인·모든 페이지)·보일 사람(모두·비회원·회원), 크기·위치(px, 비우면 가운데)·배경 이미지, 텍스트·웹편집기 본문, 링크, "N일 동안 보지 않기"(0이면 없음, 고치면 다시 보임), 미리보기, 일별 노출·클릭·다시 보지 않기 통계(V41 `popups`·`popup_images`·`popup_daily_stats`), 배너와 공용 집계 `DailyCounter`
- [x] 이메일 도메인 차단: 관리자 "이메일 도메인 차단" 메뉴에서 회원이 쓸 수 없는 도메인을 여러 개 한 번에 등록(하위 도메인까지, 점 없는 값은 최상위 도메인 전체, 한글 도메인), 가입·SNS 가입·내 정보에서 새 이메일 거부(관리자 회원 관리는 예외, 기존 이메일 유지), 새 마이그레이션 없음(`access_blocks` EMAIL_DOMAIN), IP 차단과 공용 `AccessBlockStore`·`CachedBlocks` (EmailDomainBlock 6·IpBlock 4·회원 관련 161개 중 151 통과·10 SKIP·실패 0, 브라우저 AdminScreens 22·MemberScreens 2 PASS)
- [x] 검색 금지어: 관리자 "금지어 관리"에 글쓰기와 따로 "검색 금지어" 목록(`word_filter.search`), 게시판 검색·전체 검색에서 걸리면 검색하지 않고 알림·통계 미기록, 검색어에는 검색 금지어(+허용어)만 적용, 공통 `SearchQueries`·`fragments/search :: refused` (WordFilterWeb 6·SiteSettingAdminController 23·SiteSearch 3·SearchStats 4 PASS, 브라우저 AdminScreens 22·BoardScreens 2 PASS)
- [x] 검색 기록 분석·DB 파티션 관리: 검색 기록에 결과 건수(V42 `search_logs.result_count`), 관리자 검색어 통계에 결과가 없는 검색어·최근 검색 결과 열, 슈퍼 관리자 "DB 파티션" 메뉴(파티션 테이블·파티션별 행 수 추정·크기, 지난 달 월별 파티션 삭제, 남은 포인트가 있는 포인트 내역 달은 보호 `PartitionDropGuard`, 감사 `PARTITION_DROP`), 공통 `ByteSizes` (PartitionAdmin 3·SearchStats 5·PostgresFlywayMigration 10 PASS, 브라우저 AdminScreens 23·BoardScreens 2 PASS, 전체 572개 중 528 통과·43 SKIP·실패 1(AdminMenuLayoutTest 기대값, 수정 후 4 PASS))
- [x] 인기글: 게시판마다 인기글 선정(게시판 관리 "인기글": 사용·추천 수·조회 수, 0이면 그 기준 안 씀, 켜면 하나 이상 필수), 조회·추천이 기준에 닿는 즉시 인기글 표(V43 `popular_articles`)에 등록(커밋 뒤 별도 트랜잭션, 게시판 저장 때 이미 넘은 글도 등록), 비밀글·공지글·1:1 문의 게시판 글 제외(답글은 포함), 관리자 "인기글" 메뉴(게시판·상태별 목록, 삭제 = 차단으로 다시 등록되지 않음, 차단 해제로 되돌림, 감사 `POPULAR_ARTICLE_BLOCK`·`UNBLOCK`), 글 삭제 때 함께 지우고 이동 때 차단 상태까지 따라감, 공통 `admin/stats :: boardFilterKeeping` (PopularArticle 4·관련 68개 중 58 통과·10 SKIP, PostgresFlywayMigration 11·AdminScreensBrowser 24 PASS, 전체 575개 중 529 통과·45 SKIP·실패 1(PopupTest 테스트 아이디 겹침, 수정 후 PopularArticle 4·Popup 4 PASS))
- [x] 가입 이메일 인증·메일 설정: 최고 관리자 "메일 설정" 메뉴(SMTP 서버 주소·포트·아이디·연결 보안·보내는 주소·사이트 주소, 비우면 환경설정, 비밀번호는 `.env`의 `JAVABOARD_MAIL_PASSWORD`만, 테스트 메일, 인증 메일 제목·본문 텍스트 양식(치환어 {사이트이름} {인증링크} {유효시간}), 링크 유효 시간, 사이트 하루 발송 한도), 인증을 켜면 새 회원(폼·SNS)은 레벨 1, 메일 링크의 "인증하기"(POST)로 레벨 2, 내 정보 이메일 변경 때 레벨 2 → 1 후 재인증(관리자가 묶은 레벨 1은 오르지 않음), 재발송 1분에 한 번·회원당 하루 5통, 감사 `MEMBER_EMAIL_VERIFY`·`MAIL_TEST`, 새 마이그레이션 없음, 공통 `EmailTokens`·`MailTransport`·`RecordingMail`/`@WithRecordedMail`, 가입 이벤트 `MemberRegisteredEvent` (EmailVerification 4·MailAdmin 4·MailSettings 3·AccountRecovery 3 PASS, 관련 94개 중 93 통과(설정 키 목록 수정 후 PASS), AdminScreensBrowser 25·MemberScreens/SocialScreens 5 PASS, 전체 588개 중 541 통과·46 SKIP·실패 1(RequiredFieldMarkTest, 수정 후 PASS))
- [x] 등록하지 못한 글 지키기: 글쓰기·답글·수정 폼을 보낼 때 이 탭(sessionStorage)에 제목·본문·웹편집기 문서·비밀글/공지 선택을 보관, Turnstile·로그인 만료로 등록되지 않고 돌아오면 되살림("이어서 쓰기" 링크, 등록되면·6시간 뒤·탭을 닫으면 지움, 첨부 파일은 다시 넣기), 바꾼 글쓰기 화면을 벗어날 때 확인, 세션이 끝난 뒤 보낸 화면 폼은 영문 403 대신 `/login?expired`(`ExpiredSignInFormHandler`), 서버 임시 저장 버튼은 만들지 않음(사용자 결정), 공통 `site-ui/post-keep.js`(`data-keep-post`) (BoardArticle 등 36 PASS, 브라우저 BoardScreens 3·Editor 2 PASS, 전체 590개 중 541 통과·47 SKIP·실패 2(방문자 폼 403 기대값, 수정 후 Attendance·ArticleScrap 6 PASS))
- [x] 스킨 여분 칸: 장터·Q&A·구인처럼 글마다 값을 저장하는 스킨용으로 V44 `articles.extra_1`~`extra_5`(글자)·`extra_num_1`·`extra_num_2`(정수)·`extra_date_1`(날짜), `boards.skin_options`, 스킨이 `BoardSkin.fields()`에 `SkinField`로 칸을 선언하면 글쓰기 폼·검사·저장·글 화면이 따라옴(`SkinFields`, `fragments/skin`), 다른 스킨 게시판으로 복사·이동하면 비움, "여분 칸 먼저, 칸 추가는 최소" 규칙(AGENTS.md) (SkinField 3·SkinFieldDeclaration 2·PostgresFlywayMigration 12 PASS, 브라우저 BoardScreens 3·Editor 2·Gallery 2 PASS, 전체 596개 중 548 통과·48 SKIP·실패 0)
- [x] 한줄 게시판 스킨(`oneline`): 목록 위 입력 칸에서 한 줄(100자 이하, 제목=내용)로 쓰고, 그 줄 안에서 작성자가 수정("수정"이 줄 아래 입력 칸을 엶)·작성자나 게시판 관리자가 삭제, 글 화면 없음(`BoardSkin.postPages()` false: 글쓰기·답글·수정 화면 404, 글 주소는 목록 `#line-<id>`로), 거부된 줄은 이유와 입력값과 함께 목록으로(`OneLineController`), 휴대폰은 글 아래 글쓴이·날짜 (OneLineBoard 4·BoardArticle 13·TemplateContentSecurityPolicy 등 관련 PASS, 브라우저 BoardScreens 5 PASS)
- [x] 스킨 설정·Q&A 게시판 스킨(`qna`): 게시판 단위 스킨 값은 `bo_*` 칸 대신 `boards.skin_options`에 스킨이 선언한 설정(`SkinOption`, 관리자 게시판 화면 "스킨 설정" 창, API `/api/admin/boards/{id}/skin-options`, 감사 `BOARD_SKIN_OPTIONS_UPDATE`), Q&A는 포인트가 켜져 있으면 질문에 포인트를 걸어 올릴 때 묶고(`QNA_HOLD`, 모자라면 거부), 작성자가 다른 회원 댓글을 한 번 채택하면 수수료(게시판 설정, 기본 10%)를 뺀 만큼 지급(`QNA_REWARD`, 감사 `QNA_ANSWER_CHOOSE`), 답변 뒤 지급액 변경·채택 글/댓글 삭제 불가, 채택 안 한 글 삭제 때 돌려줌, 복사는 비우고 이동은 옮김, 목록에 "300P"/"채택 완료", 새 마이그레이션 없음 (QnaBoard 5 등 관련 73 PASS, 브라우저 AdminScreens 25·BoardScreens 6·Editor 2·Gallery 2 PASS)
- [x] 상담 문의 게시판 스킨(`guest_inquiry`): 비회원(레벨 1)·회원이 문의 폼(`/boards/<code>/contact`, 로그인 없이)에서 제목·이름·연락처·내용·개인정보 수집·이용 동의로 접수, 이름·연락처·동의 기록은 글 여분 칸(`extra_1`~`extra_3`, 새 마이그레이션 없음), 접수 뒤 문구만 보이고 비회원은 다시 볼 수 없음, 목록·글은 게시판 관리자(회원은 본인 글), 동의서는 새 정책 문서 `inquiry`(작성 전에는 문의 받지 않음), 숨은 칸·비회원 작성 제한·Turnstile, 감사 기록에 개인정보 없음, 보관 일수(스킨 설정) 지나면 자동 삭제, 글 본문 칸 공통 조각 `fragments/board :: contentBox` (전체 614개: 564 PASS·50 SKIP·실패 0, 브라우저 AdminScreens 25·BoardScreens 6·Editor 2·Gallery 2 PASS)
- [x] 게시판 글쓰기 양식·안내문(V45): 관리자 게시판 화면 "양식" 창에서 게시판마다 글쓰기 양식(사용 여부, 새 글 본문에 미리 채움, 그대로 올리면 거부)과 안내문(사용 안 함·글 위·글 아래·위·아래, 글에 저장하지 않고 글 화면에 표시, 링크 자동 연결) 설정, API `/api/admin/boards/{id}/write-texts`·감사 `BOARD_WRITE_TEXTS_UPDATE`(글 내용 제외), 관리자 설정 창 공통 코드 `adminDialogs.loaded` (전체 618개: 568 PASS·50 SKIP·실패 0, PostgreSQL 12 PASS, 브라우저 AdminScreens 25·BoardScreens 6·Editor 2·Gallery 2 PASS)
- [x] 중고장터 게시판 스킨(`market`): 상태는 여분 칸 `extra_1`(판매중·보류·완료·미판매, 새 마이그레이션 없음), 작성자·게시판 관리자가 글 화면 버튼으로 변경, 완료·미판매는 마감(비밀글로 바뀌어 작성자·관리자·마감 전 댓글 단 회원만 보기, 되돌릴 수 없음, 글쓰기에 쓴 포인트의 스킨 설정 비율만큼 한 번 환급 `MARKET_REFUND`), 보류는 공개 유지·판매중으로 되돌림, 마감 글 수정해도 비밀 유지·삭제 때 환급 회수, 감사 `MARKET_STATUS_CHANGE`, 비밀글 열람 검사 공통화 `SecretReaders`·`BoardSkin.showsSecretTo` (전체 623개: 572 PASS·51 SKIP·실패 0, 브라우저 BoardScreens 7·AdminScreens 25·Editor 2·Gallery 2 PASS)
- [x] 구인 게시판 스킨(`jobs`): 필수 마감일(`extra_date_1`, 새 글은 오늘 + 기본 구인 기간 스킨 설정 `defaultDays` 기본 28일로 시작, 오늘 이후·365일 안), 작성자·게시판 관리자가 "마감"으로 바로 마감(`extra_1` CLOSED, 감사 `JOB_CLOSE`), 마감되었거나 기간이 지난 공고는 작성자·관리자·댓글 단 회원만 내용, 다른 사람은 "마감된 공고입니다."/"기간이 지난 공고입니다."만(첨부·댓글·검색 요약도 닫힘, `BoardSkin.closedNotice`·`ClosedPostException`·`board/closed.html`), 목록에 `~M.d`·마감·기간 만료 (전체 627개: 575 PASS·52 SKIP·실패 0, 브라우저 BoardScreens 8·Editor 2·Gallery 2 PASS)
- [x] 배포용 환경 설정 샘플 `.env.bak`(git에 올림, 가짜 값만): DB 세 줄과 앱이 읽는 선택 환경변수 전부(주석, 기본값·가짜 키), INSTALL.md는 `cp .env.bak .env`로 시작, 환경변수가 생기거나 없어지면 `.env.bak`도 고치는 규칙(CLAUDE.md·AGENTS.md), `EnvSampleTest`가 `application*.yml`의 `${변수}`가 샘플에 모두 있는지 검사 (EnvSampleTest 2 PASS)
- [x] 관리자 OTP(TOTP): 사이트 설정 `security.admin_otp_required`(설치 때 꺼짐, 키와 본인 OTP가 있어야 켜짐)로 모든 관리자에게 강제, 등록한 관리자는 늘 OTP, 비밀번호 뒤 `/admin/login/otp`(코드 한 번만, 복구 코드 10개, 틀린 코드는 로그인 실패·5번이면 처음부터), 미등록이면 로그인 때 등록, 비밀값은 AES-256-GCM 암호문을 DB에·키는 `JAVABOARD_OTP_ENCRYPTION_KEY`에만, HTTP Basic 거부, 본인 화면 `/admin/otp`, 슈퍼 관리자 OTP 초기화, 비상 끄기 `JAVABOARD_OTP_DISABLED`, V46(`users.totp_last_step`, `user_recovery_codes`), 설정 저장 확장점 `SiteSettingChangeCheck` (전체 641개: 588 PASS·53 SKIP·실패 0, PostgreSQL 12 PASS, 브라우저 47 PASS)
- [x] 관리자 OTP 설치·운영 안내: INSTALL.md "7.1 관리자 OTP"(키 만들기·재시작·본인 등록·강제·로그인·휴대폰 분실·비상 끄기·키 교체·서버 시계·기록), README "관리자 OTP 설정"과 환경변수 표, 키가 바뀌어 풀리지 않는 비밀값은 500 대신 틀린 코드로 처리 (AdminOtpTest 5·OtpSecretCipherTest 3·TotpCodesTest 3 PASS)
- [x] 사용자 화면 분리(custom 폴더): 배포 파일은 그대로 두고 `custom/`(`JAVABOARD_CUSTOM_DIR`, git 제외)에 같은 경로로 넣은 사이트 템플릿·`/site-ui` 파일이 우선(파일 단위, 나머지는 기본), `custom.css`·`custom.js` 자동 포함, 관리자 템플릿·관리자가 쓰는 조각·파일은 덮어쓰기 불가(`ProtectedTemplates` 자동 탐지), 시작 로그, 업데이트 때 바뀐 원본 확인 `scripts/custom-changes.sh`, 받아서 쓰는 사람용 개발 매뉴얼 `DEVELOPMENT.md` (전체 645개: 592 PASS·53 SKIP·실패 0, 브라우저 47 PASS)
- [x] INSTALL.md 보완: 목차·빠른 순서, psql 기록에 비밀번호 남기지 않기(`\password`, `PSQL_HISTORY=/dev/null`)와 남은 기록 지우기, `.env` 값 규칙(bootRun·systemd·셸이 다르게 읽음, 이름만 찾는 점검 명령), 운영 `.env`·JVM 메모리·방화벽·로그, 백업 스크립트와 복원 순서, 서버 여러 대(미검증), 운영 전환(Live) 절차와 보안 점검표, 업데이트 전 확인·기동 실패 처리·되돌리기, OTP를 부록 A로
- [x] README.md 정리와 Apache-2.0 라이선스: 소개(완성형 커뮤니티 사이트)·목차·기술 스택 전체·DB 이관 주의점, 환경변수는 DB 3개만 두고 전체는 INSTALL 4.2로, "주요 기능"(회원·게시판 스킨 8종·사이트 운영·보안)을 새로 묶고 흩어진 기능 문단 정리, 관리자 화면(메뉴 권한 화면 반영)·API 절, 문서 안내 표, 기여·보안 문제 신고·라이선스 절, `LICENSE`(Apache License 2.0 원문)
- [x] AGENTS.md·CLAUDE.md 정리: 규칙 원본을 한국어 `AGENTS.md` 하나로 합침(역할·핵심 제약·코드 구조·보안과 화면·명령과 테스트·함께 고칠 문서·작업 기록), `CLAUDE.md`는 `@AGENTS.md`와 Claude Code 전용 몇 줄만, 겹치던 규칙(시간대·마이그레이션·문서 규칙) 하나로, 로그인·정적 파일·CSP·감사 로그의 자세한 클래스·주소는 docs/FEATURES.md "Cross-cutting"으로, 비밀값 기록 금지 규칙 추가, 작업 기록은 메인테이너용으로 명시
- [x] docs 문서 정리: 문서마다 역할 머리말(FEATURES=구현·영어, DOMAIN_RULES=정책·한국어, ARCHITECTURE=패키지·연결, DB_DESIGN=테이블·마이그레이션), WORK_GUIDE.md를 AGENTS.md 완료 기준으로 합치고 삭제, ARCHITECTURE의 기술 스택·운영 원칙(중복) 정리와 실행 구조(보안 체인 3개, 예약 작업)·실제 패키지 목록·빠진 모듈(OTP·Turnstile·메일·작성 제한·포인트·스킨·custom)·모듈 연결 방식, DB_DESIGN 테이블 수(40→56)·V45·이관 체크리스트(pg_trgm), DOMAIN_RULES에 관리자 OTP·게시판 스킨 8종·인기글·글쓰기 양식과 안내문 절, 섞인 절 나눔
- [x] 기능 문서 하나로: DOMAIN_RULES.md(한국어 정책)와 FEATURES.md(영어 구현)를 한국어 FEATURES.md 하나로 합침(10개 장, 기능 절마다 정책+구현, 절 제목 괄호에 코드 주석이 가리키는 영어 이름 유지), ARCHITECTURE의 기능별 클래스 목록은 FEATURES 각 절의 "구성" 줄로 옮기고 패키지 기준·실행 구조·모듈 연결만 남김, DOMAIN_RULES.md 삭제
- [x] 다음 작업 목록 정리: 3절의 미결 항목 147개에서 끝난 항목·규칙으로 옮겨진 항목을 지우고 같은 일을 합쳐 44개로, 바로 할 수 있는 것 / 결정이 먼저 필요한 것 / 직접 하셔야 하는 것 / 운영 서버가 있어야 하는 것 네 갈래로 나눔
- [x] 관리자 매뉴얼: `manual/`(Jekyll, just-the-docs) 10쪽에 관리자 메뉴 36개의 사용법과 화면 사진 43장, `.github/workflows/manual.yml`로 GitHub Pages 배포(`manual/`만 공개), 사진은 `scripts/manual-screenshots.sh`(`AdminManualScreenshots`, 예시 데이터·OTP 비밀값 가림)로 다시 찍음
- [x] 전체 테스트 다시 실행(2026-12-09): `./gradlew test` 647개 중 592 PASS·55 SKIP·실패 0, 브라우저 테스트 47 PASS, Total Quality Gate 갱신
- [x] 오류 기록: 서버 오류(500)를 서버 로그와 DB(`error_logs`)에, 없는 주소(404)는 IP·달마다 한 행의 횟수(`not_found_logs`)로 남기고(V47, PostgreSQL은 V48로 둘 다 월별 파티션 — "DB 파티션"에서 지난 달 삭제), 로그인하지 않은 사람의 없는 주소는 로그인 화면 대신 404, 관리자 "오류 기록" 메뉴(서버 오류·없는 주소 탭, IP별 "차단" 버튼), 401·403은 보안 로그 그대로
- [x] 사이트 403·404·500 오류 화면을 한국어로(3.1의 항목): 사용자 결정으로 화면은 바꾸지 않고 오류 기록(위 항목)으로 대신해 완료 처리
- [x] 공통 코드 정리: 새 트랜잭션(`REQUIRES_NEW`) 반복 7곳을 `repository/common/NewTransaction`으로, 테스트 가입 폼 값(`PolicyConsentWebTest`·`WordFilterWebTest`)을 `signUpFields`로, 회원그룹 등록·수정 대화상자를 `adminDialogs.editor` 하나로
- [x] 관리자 화면 보강: 보기 권한만 있는 메뉴에서 추가·수정·삭제 버튼 숨김(`data-manage`)·설정 폼 잠금, 메뉴 권한 대화상자에 숨은 규칙 수, 감사 로그 4화면에 아이디·IP·작업 검색과 기간, 보안 로그 성공만·실패만, 게시판 감사 로그에 게시판 이름
- [x] 브라우저 테스트 추가(10개): 게시글 투표·첨부 파일·비밀글·1:1 문의·상담 문의 폼(휴대폰 폭, 동의 보기)(`BoardFeaturesBrowserTest`), 새 창·레이어 팝업·출석체크·관리자 세션 만료 때 대화상자 안내(`SiteFeaturesBrowserTest`), 관리자 스킨 선택·보기 권한 화면(`AdminScreensBrowserTest`)
- [x] 알림에 어느 글인지 글 제목 보이기: 댓글·대댓글은 그 글, 게시글 답글은 답한 내 글(화면을 그릴 때 찾음, 스키마 변경 없음, 모듈별 `NotificationPosts` 빈)
- [x] README "설치" 앞부분 다듬기: 설치할 프로그램(JDK 25, PostgreSQL, git)과 필요 없는 것(Node.js, Gradle)을 나누고, DB 계정·빈 DB 만들기와 `.env` DB 세 줄 바꾸기를 두 단계로
- [x] README "설치"를 빠른 설치 6단계(INSTALL.md 절 링크와 명령) + INSTALL·DEVELOPMENT·관리자 매뉴얼 안내로 다시 씀, GitHub에서 별표가 보이던 굵은 링크 정리
- [x] README "설치" 끝 안내(INSTALL·DEVELOPMENT·관리자 매뉴얼)를 한 문단에서 목록 세 항목으로 나눔
- [x] 비밀값 넣는 곳 문구 정리: README "환경변수"에서 "서버 환경변수"를 없애고 운영은 chmod 600 `.env`를 systemd `EnvironmentFile`로, INSTALL 8.3에 넣으면 안 되는 곳(서비스 파일 `Environment=`, `/etc/environment`, 명령줄 `-D`) 경고
- [x] 업로드 파일 저장 위치 문서화: INSTALL "4.3 업로드 파일이 저장되는 곳"(종류별 폴더·운영 예·환경변수·누가 받을 수 있나 표, 백업·권한), README "환경변수"에 한 줄
- [x] FAQ.md(설치·비밀값·업로드 파일·백업 자주 묻는 질문 11개, INSTALL 절 링크), INSTALL 8.7에 바뀐 파일만 백업(rsync --link-dest) 예시, AGENTS.md 6절에 FAQ 규칙
- [x] AI 코딩 도구로 고칠 때 주의할 점: DEVELOPMENT.md 9절(DB 삭제 위험, `.env` 읽기 막기, `custom/`·fork 먼저 말하기, 메인테이너 전용 규칙, Node.js·사용량), FAQ.md 질문 하나로 링크
- [x] DEVELOPMENT.md 9절을 도구별(9.1 Claude Code, 9.2 Codex, 9.3 Gemini)로 각각 읽고 끝낼 수 있게 나눔, FAQ 답은 도구별 링크로
- [x] 웹 채팅으로 고치는 것은 권하지 않는다고 DEVELOPMENT.md 9절·FAQ에 적음
- [x] FAQ.md "보안" 묶음 8개 질문(로그인 공격, XSS·CSRF, 웹편집기, SQL 인젝션, 악성 파일, 스팸·봇, 감사 로그·오류 기록·IP 차단, 서버)
- [x] javaboard 아이콘({ java board }): 사이트 화면 파비콘·홈 화면 아이콘(`static/site-ui/icons`, `fragments/head`), 프로필 이미지 `docs/images/logo` (테스트 미실행, Java 25 없음)

- [x] 회원 앱 API 1단계(`/api/v1`): 토큰 로그인·갱신·로그아웃(세션·CSRF 없음, 토큰 해시만 저장, 비밀번호 변경·차단·탈퇴 때 끊김), 환경 설정 "앱" 그룹(로그인 유지 기간·토큰 시간·최소/최신 버전·점검 안내), 점검 503·강제 업데이트 426, 게시판·글·댓글 API (V49 `app_sessions`, `AppApiTest` 9 PASS)
- [x] 회원 앱 API 2단계: 앱 회원가입(웹 가입 규칙 + 만 14세 이상 확인, 가입 후 바로 로그인), SNS 로그인·가입(앱 안 브라우저에서 웹과 같은 단계, 끝나면 1회용 코드를 앱 주소로 넘기고 PKCE로 교환, 설정 `app.sign_in_callback`), 아이디·비밀번호 찾기, 탈퇴, 앱 시작 정보에 SNS 목록 (V50 `app_sign_in_codes`, `AppSocialSignInTest` 6·`AppAccountTest` 4 PASS)
- [x] 회원 앱 API 3단계: 첨부(multipart, 웹과 같은 규칙, 파일 받기는 `/api/v1` 주소), 업로드 사진의 촬영 위치(EXIF GPS·XMP) 지우기(웹·앱 모두), 신고, 알림 목록·열기(앱 화면 값), 푸시(FCM HTTP v1, 기기 토큰, 알림 방법 `APP_PUSH`, `JAVABOARD_FCM_CREDENTIALS_FILE`) (V51, `AppContentTest` 4·`AppPushTest` 2·`PhotoLocationTest` 4·`FcmPushSenderTest` 2 PASS)
- [x] 회원 앱 API 4단계(관리자 보호): 관리자 주소 비밀 경로 `JAVABOARD_ADMIN_PATH`(화면·API, 원래 `/admin`은 404), 허용 IP `JAVABOARD_ADMIN_ALLOWED_IPS`(밖은 404), 관리자 화면·API의 HTTP Basic 기본 끔 `JAVABOARD_ADMIN_HTTP_BASIC`, INSTALL 부록 B·FAQ·매뉴얼 (`AdminAccessTest` 4·`AdminSecretPathTest` 4·`AdminAllowedIpsTest` 1 PASS)
- [x] 회원 앱 API 쪽지: `/api/v1/messages`(쪽지함·읽기·쓰기 화면 값·보내기·지우기·안 읽은 수·받는 사람 확인), 쪽지 차단 `/api/v1/messages/blocks`, 웹 쪽지 규칙 그대로 (`AppMessageTest` 3 PASS)
- [x] Turnstile 장애 때 경로별 동작: 회원가입·관리자 로그인은 "잠시 후 다시 시도"(통과 없음), 나머지는 짧은 통과 쿠키(기본 10분, 엄격한 곳에서는 안 받음), 봇 차단 화면에서 곳과 시간을 바꿈 (설정 `turnstile.fail_open_places`·`fail_open_minutes`, `TurnstileTest` 5·`TurnstilePassTest` 4 PASS, JDK 21 preview로 실행)
- [x] 앱 시작 정보에 `minSearchWordLength`(검색어 낱말 최소 글자 수, 두 글자 검색이 준비되면 2, 아니면 3) (`AppApiTest` 9 PASS)
- [x] 앱 닉네임 아이콘 API: `GET·POST(multipart file)·DELETE /api/v1/me/icon`(웹 규칙 그대로, 관리자가 아이콘을 꺼 두면 404) (`AppIconTest` 2·`MemberIconTest` 3·`AppRateLimitTest` 4 PASS)
- [x] 앱 프로필 API도 관리자 "회원 프로필 사용"(`member.bio_enabled`)이 꺼져 있으면 404 (`AppBioTest` 2·`MemberBioTest` 4 PASS)
- [x] 앱 회원 프로필 API: `GET·PUT /api/v1/me/bio`, `GET /api/v1/members/{공개 ID}/profile`(누구나), `SocialLoginWebTest`의 직접 INSERT에 `bio_shown` 추가(V60 뒤 6개 실패) (`AppBioTest` 1·`MemberBioTest` 3·`SocialLoginWebTest` 15 PASS, 전체 816개 중 실패는 고친 6개뿐)
- [x] 앱 포인트 정책 API `GET /api/v1/points/policy`(웹 정책 페이지와 같은 절, 누구나, 포인트 꺼지면 404) (`PointPolicyPageTest` 3 PASS, 전체 758개 중 691 PASS·67 SKIP·실패 0)
- [x] 앱 시작 정보에 글 공유용 `siteUrl`·`sharePath` (`AppApiTest` 9 PASS)
- [x] 앱 시작 정보 `GET /api/v1/app`에 글 본문 최대 글자 수 `maxContentLength`(사이트 설정 `article.max_content_length`) (`AppApiTest` 9 PASS)
- [x] 회원 앱 API 공개 ID: 글·댓글 `authorKey`, 작성글 보기 `?author=<공개 ID>`, 쪽지 쓰기 `compose?toKey=<공개 ID>`, 응답에 다른 회원 아이디·숫자 id 없음 (`AppMemberKeyTest` 1 PASS)
- [x] 회원 앱 API 요청 한도(쓰로틀링): 설정 "앱" 그룹 `app.rate_limits`·`app.write_rate_limits`(기간 개수)·`app.rate_block_minutes`, 회원은 계정마다·비회원은 IP마다, 넘으면 429 + `Retry-After` (`AppRateLimitTest` 4 PASS, 전체 730개 중 663 PASS·67 SKIP·실패 0)
- [x] 회원 앱 API 추가 기능: 추천·스크랩·투표, 편집기 이미지·`contentDoc`, 내 정보(별명·이메일·비밀번호·아이디·선택 동의·인증 메일), SNS 연동·해제(앱 브라우저 + 1회용 티켓), 포인트·내 글·댓글·스크랩 (`AppBoardActionsTest` 3·`AppMyPageTest` 3·`AppSocialSignInTest` 7 PASS, 전체 724개 중 657 PASS·67 SKIP·실패 0)
- [x] 회원 공개 ID와 회원 메뉴: 회원마다 무작위 공개 ID(V52 `users.public_id`), 글쓴이·댓글·목록의 닉네임을 누르면 "쪽지 보내기"·"작성글 보기" 메뉴(공개 ID로만 가리킴), 쪽지 차단 목록·풀기(웹·앱)에서 숫자 회원 id를 공개 ID로, FAQ "화면에서 다른 회원의 아이디나 회원 번호를 알아낼 수 있나요?" (`MemberMenuTest` 2 PASS, 전체 721개 중 654 PASS·67 SKIP)
- [x] 안 읽은 알림·쪽지 수 카운터: 화면마다 COUNT 대신 회원 행의 숫자(V53 `users.unread_notifications`·`unread_messages`·`unread_synced_at`, 쪽지 안 읽음 인덱스), 도착 +1·읽음/삭제 −, 로그인 때 `member.unread_sync_hours`(기본 24)가 지났으면·알림함/쪽지함을 열 때 다시 맞춤(`service/member/unread`), 오래된 알림 자동 정리 `notification.retention_days`(기본 90일), FAQ 추가 (`UnreadCountersTest` 3·`MessageWebTest` 12 PASS, 전체 735개 중 668 PASS·67 SKIP·실패 0)
- [x] 방문자·User-Agent 통계 쓰기 줄이기: 일별 방문자 합계는 메모리에 모아 10초마다·종료 때(`visit_logs` 중복 방지는 그대로, 사이드바는 쓰기 전 수 포함), User-Agent 통계는 200개 묶음 한 트랜잭션·실패한 묶음만 다시(`UpdateOrInsert.applyAll`) (VisitStats 7·BotBlock 5·UserAgentCounterBatch 1·HomePageWeb 10 PASS)
- [x] 썸네일 축소 디코딩·동시 실행 제한: 작은 사본은 원본을 통째로 풀지 않고 약 2배 너비로 줄여 읽음(`ImageReaders.readScaled`), 동시 사본 수 `attachment.thumbnail_concurrency`(기본 CPU 수, `ThumbnailSlots`, 넘치면 30초 기다린 뒤 사본 없이 저장) (ImageReaders 2·ThumbnailSlots 2·Attachment 5·Editor 7·SiteSettingAdminController 23 PASS)
- [x] 사이트 검색 건수 재사용·검색 기록 묶음 저장: 게시판별 수를 같은 단어·게시판 묶음·보는 사람이면 2분 재사용(`RecentCache`, 비회원 공유), 검색 기록은 메모리 큐(1만, 넘치면 버림)에서 5초마다 200개씩 저장 (RecentCache 2·SearchStats 5·SiteSearch 3·WordFilterWeb 6 PASS)
- [x] 댓글·추천·첨부 조회에 게시판 파티션 키: 글 단위 쿼리 모두 `board_id` 조건(PostgreSQL 한 파티션만, EXPLAIN 50→1), 추천은 `@PartitionKey`, `ArticleCopiedEvent.sourceBoardId` (전체 744개 중 677 PASS·67 SKIP·실패 0, PostgresFlywayMigration 13 PASS)
- [x] 글 상세 댓글 페이지: 답글 아닌 댓글을 `comment.page_size`(기본 50)개씩 그 답글과 함께, 페이지 번호, 댓글 주소 `?comment=<id>#comment-<id>`(`PostLinks`), 앱 `comments?page=` (전체 745개 중 실패 4 → 고친 뒤 관련 PASS)
- [x] 홈 최신글 캐시: 위젯·최근 글을 서버 메모리에 `home.cache_minutes`(기본 10분), 그 게시판 글·댓글·공지·비밀·설정이 바뀌면 바로 비움(`HomeCache`, `ArticleFlagsChangedEvent`), 다시 만들 때 작성자·댓글 수 묶어 조회 (전체 746개 중 679 PASS·67 SKIP·실패 0)
- [x] 관리자 오류 목록: 요약 칸만 조회, 스택 트레이스는 펼칠 때 API로 한 건만(`ErrorLogApiController`) (ErrorLog 4·AdminMenuPermission 7·TemplateContentSecurityPolicy 3 PASS)
- [x] 회원별 하루 업로드 한도: 파일 수 `attachment.daily_upload_count`(기본 100)·용량 `attachment.daily_upload_mb`(기본 200MB), 편집기 이미지·첨부·앱 업로드 합산(글에서 지워도 셈, V54 `upload_usage`, `UploadQuota`), 넘으면 429 안내, 관리자 "업로드 사용량"(`/admin/upload-usage`, 최근 30일), FAQ 추가 (UploadQuotaTest 3 PASS, 전체 749개 중 682 PASS·67 SKIP·실패 0, PostgresFlywayMigration 13 PASS)
- [x] 게시글 본문 글자 수 한도: 사이트 설정 `article.max_content_length`(기본 20,000자 = 한 줄 100자로 약 200줄, 1,000~200,000), 웹·앱 폼 검사 `@WithinContentLimit`(편집기 문서는 15배), 이미지 제외, 쓰기 화면 안내에 값 표시, FAQ 추가 (ArticleContentLimitTest 3 PASS, 전체 752개 중 685 PASS·67 SKIP·실패 0)
- [x] 게시글 공유: 웹은 "URL 복사"만(SNS·폰 공유창 없음, 사용자 결정), 링크 미리보기 Open Graph(비밀글은 "비밀글입니다"만, 비회원이 못 읽는 글은 제목만), 공유 방식은 `ShareTarget` 빈으로 추가 (PostShareTest 3 PASS, 전체 755개 중 실패 2 → 테스트 수정 후 PASS)
- [x] 포인트 정책 페이지: 포인트가 켜졌을 때만 바닥글 "포인트 정책" 링크와 `/policies/points`(꺼지면 404), 내용은 지금 설정에서 자동 생성(기본·볼 수 있는 게시판·출석체크, `PointPolicySection` 빈), 바닥글 링크는 `FooterLinkSource` 빈 (PointPolicyPageTest 2 PASS)
- [x] 알림 "전체 / 안 읽음" 탭: `/notifications?filter=unread`, 앱 `GET /api/v1/notifications?filter=unread`(응답 `filter`), `NotificationFilter` (NotificationTest 7·AppContentTest 4 PASS)
- [x] 첨부 파일 하나씩 빼기·사진 미리보기: "첨부 파일 n/최대", 파일마다 사진·이름·크기·[×], "파일 추가"(더 고르면 더함), 새 파일 사진은 브라우저에서 data:로, 저장된 이미지는 글 사진 주소 (AttachmentTest 5·BoardFeaturesBrowserTest 5 PASS)
- [x] 댓글·쪽지 글자 수 한도 설정(`comment.max_length` 기본 2,000, `message.max_length` 기본 5,000)과 글·댓글·쪽지 입력창 글자 수 표시("n / 한도자", 90% 주황·넘으면 빨강, 웹편집기는 보이는 글자), 공통 `TextLengthLimit`, 앱 정보 `maxCommentLength`·`maxMessageLength` (TextLengthLimitTest 4 PASS, 전체 763개 중 실패 2 → 테스트 수정 후 PASS)
- [x] 스크랩 제목 검색: `/my/scraps?q=`(낱말 모두, 게시판 탭 수도 검색 기준, 탭·쪽·삭제 뒤 유지), `ArticleScrapSearch`(그 회원 스크랩만), 앱 `GET /api/v1/me/scraps?q=` (ArticleScrapTest 3 PASS)

- [x] 신고 처리: 상태 미처리·처리 완료·조치 불필요·보류(V55 `board_reports.status`·`handled_by`·`handled_at`), 같은 글·댓글의 신고는 함께 처리, 관리자 `/admin/reports` 상태 탭(기본 미처리)·`PUT /api/admin/reports/{id}/status`, 게시판 관리자 `/boards/{code}/reports`(자기 게시판만), 감사 `REPORT_STATUS_UPDATE`·`REPORT_HANDLE` (ReportHandlingTest 3 PASS, 전체 767개 PASS)
- [x] 아이디·비밀번호 찾기는 인증한 이메일로만(발급·링크 사용 양쪽, `AccountRecoveryService.recoversWith`), 가입 이메일 인증을 켜야 찾기가 열림, 관리자 메일 설정·매뉴얼 안내 (AccountRecoveryTest 5 PASS)
- [x] 비밀번호 없는 SNS 계정의 이메일 변경·첫 비밀번호·탈퇴에 본인 재확인(SNS 재로그인 → 이메일 코드 → 관리자 문의), 웹·앱 API (2026-12-14-sns-reauth)
- [x] 부하 테스트로 찾은 사이트·게시판 검색 느림 고침(댓글 포함 검색을 UNION으로, 게시판 조인 제거; 18.8초 → 1.7초) (2026-12-14-search-speed)
- [x] 글 보기에 세션을 만들지 않고 조회수는 하루 한 번·10초마다 묶어 저장, 검색 로봇 제외, 웹·앱 공통 `ArticleViews` (2026-12-14-view-count-batch)
- [x] 글 화면 이전·다음 글 쿼리에 thread_no 경계 추가(게시판 인덱스 전체를 읽던 것, 0.14초 → 0.05ms) (2026-12-14-neighbour-posts-query)
- [x] 현재 접속자 기록의 동시 삽입 경합을 공통 `UpdateOrInsert`로, DB 연결 수 환경변수 `JAVABOARD_DB_POOL_SIZE`(기본 10)와 INSTALL 안내 (2026-12-14-presence-race-db-pool)
- [x] 사이트 검색 결과 쪽(글 id)도 건수처럼 2분 기억, 보일 때 권한·비밀글 다시 확인 (2026-12-14-search-page-cache)
- [x] 홈 최근 글을 게시판마다 읽어 합침(여러 게시판 한 번에 정렬하던 것, 95ms → 0.2ms×게시판 수) (2026-12-14-home-recent-query)
- [x] 정적 파일 해시 주소 변환을 확장자 있는 링크에만(링크마다 jar를 뒤지던 것, 앱 CPU 64%; 초당 46 → 77요청) (2026-12-14-static-link-lookup)
- [x] 게시판 목록 글 수를 메모리에 1분 보관, 글 변경 때 지움(목록마다 61ms·DB 시간 85%였음), 글 보기는 `ArticleViewQuery`로 분리 (2026-12-14-board-count-cache)
- [x] 게시판 목록 글 수: 새 글 +1·삭제 -1, 다시 세는 간격 사이트 설정 `board.count_cache_minutes`(기본 60분) (2026-12-14-board-count-setting)
- [x] 하루 방문자: 서버 재시작 전에 센 방문자를 페이지마다 다시 쓰고 경고하던 것 고침(중복 예외 변환) (2026-12-14-visit-duplicate)
- [x] 부하 테스트 스크립트(k6, `scripts/loadtest`)와 결과(검색 제외 초당 4.4 → 103요청, PR #34~#43) (2026-12-14-load-test)
- [x] 두 글자 검색어용 pg_bigm 색인(V56, 설치된 서버만; 검색 포함 부하 초당 12 → 86요청) (2026-12-14-search-bigm)
- [x] 관리자 "시스템 상태": 메모리 큐(대기·버림·실패)·예약 작업(마지막 실행·결과·다음)·DB 연결 등 바쁜 정도 (2026-12-14-system-status)
- [x] 목록은 보여 주는 칸만 읽기(2026-12-14): 게시판 목록·공지·검색, 이전·다음 글, 홈 최신글, 내 글·댓글·스크랩은 본문 없는 `ArticleSummary`, 쪽지함은 `MessageSummary`, 본문 검색은 `MatchingIds` 하위 쿼리, AGENTS 3절 규칙 추가 (`docs/prompts/2026-12-14-list-columns.txt`)
- [x] 글 표에 댓글 수 저장(2026-12-14): V57 `articles.comment_count`, 댓글 쓰기 +1·삭제 -1·복사 때 다시 셈, 목록의 댓글 세기 쿼리 없앰 (`docs/prompts/2026-12-14-comment-count.txt`)
- [x] 사이트 검색 결과 수 상한(2026-12-14): 사이트 설정 `search.count_limit`(기본 1000), 게시판마다 상한+1까지 세고 넘으면 "1000+" (`docs/prompts/2026-12-14-search-count-limit.txt`)
- [x] 글 하나는 게시판과 함께 찾기, 글 화면에서 글 한 번만 읽기(2026-12-14): `ArticleRepository.findOnBoard`, `ArticleViewQuery.view(board, article, …)` (`docs/prompts/2026-12-14-post-lookup.txt`)
- [x] 권한 규칙 메모리 캐시(2026-12-14): `AclRuleStore`(대상마다 60초, 규칙 바꾸면 바로 잊음, 쓰기는 이 클래스만 `AclRuleWritesTest`) (`docs/prompts/2026-12-14-acl-rule-cache.txt`)
- [x] 캐시 헤더(2026-12-14): 사이트 정적 파일 `public, immutable` 1년(CDN), 글 사진·편집기 그림 브라우저 30일(예전 매번 다시 받음), 원본·다운로드는 no-store (`docs/prompts/2026-12-14-cache-headers.txt`)
- [x] 요청당 쿼리 수 줄이기: 게시판 목록 메모리 보관(BoardDirectory·EntityChanges), 회원 계정 쿼리 7→3(CheckedAccount·ActiveGroups), IN 목록 채우기, 댓글 한 쪽이면 세지 않기 (2026-12-14)
- [x] 관리자 화면 쿼리 줄이기: 사이트 설정 18→3, 약관 9→2, 게시판 이름 메모리, 인기글·신고 본문 안 읽기, 대시보드 로그인 수 한 쿼리, 회원 목록 전체 수 30초 보관 (2026-12-14)
- [x] 쓰는 칸만 읽기(엔티티 전체 = select * 줄이기): 스킨 목록 배지·본문 이미지·다운로드 기록은 글 요약, 앱 요청 회원 읽기 4→1, 포인트·출석·감사 로그는 필요한 칸만, 팝업 통계 (2026-12-14)
- [x] JVM 실행 옵션 권장(2026-12-14): INSTALL 8.3에 메모리 고정·UseCompactObjectHeaders·ExitOnOutOfMemoryError, FAQ 추가, 가상 스레드는 켜지 않음
- [x] 미뤄 둔 사진 사본 DB 큐(2026-12-15, V58 `thumbnail_jobs`, `ThumbnailQueue`): 업로드가 몰려 못 만든 사본을 나중에 만듦, 업로드 대기 5초
- [x] WebP·아주 큰 사진도 작은 사본(2026-12-15, TwelveMonkeys imageio-webp, PNG·JPEG·GIF 2억 5천만·WebP 1,600만 화소까지)
- [x] 사진 사본 WebP·400px 작은 사본(2026-12-15): `?size=small`, 갤러리·홈 위젯·글 그림 srcset
- [x] 회원·탈퇴 회원 목록 키셋 페이징(2026-12-15, `KeyedPage`, 이전·다음·첫·마지막 쪽은 OFFSET 없음)
- [x] INSTALL 3.3 PostgreSQL 권장 설정(2026-12-15, 메모리·연결·SSD·WAL·autovacuum·느린 쿼리 로그)
- [x] 메일·푸시 DB 보낼 함(2026-12-15, V59 `outbox_jobs`, `OutboxQueue`): 커밋 뒤 보내고 실패하면 1·2·4·8분 뒤 다시
- [x] 방문자 공개 화면 ETag·304(2026-12-15, `VisitorPageEtags`), 바닥글 시각은 브라우저가 채움, 압축 종류 추가·nginx brotli 안내
- [x] 하루 다운로드 한도(2026-12-15, `DownloadQuota`, 설정 `attachment.daily_download_count`·`_mb`, 기본 꺼짐)
- [x] 봇 차단 추천 목록 넣기 버튼(AI 수집·SEO 분석 봇, 기본 차단 아님) — 2026-12-15-bot-block-recommended.txt
- [x] 회원 프로필(마이페이지 작성·공개, 글 아래 표시, 이름 메뉴 "프로필 보기" 창, 글자 수 설정 기본 200자, V60) — 2026-12-15-member-bio.txt
- [x] 회원 프로필 사용 설정(member.bio_enabled, 기본 끔; 관리자 켬 + 회원 공개여야 보임) — 2026-12-15-member-bio-switch.txt
- [x] 닉네임 아이콘: 관리자 설정 member.icon_enabled(기본 끔)·높이 20px·최대 너비 80px·50KB, 마이페이지에서 PNG·GIF·WebP 올리기, 글쓴이 이름 자리에 아이콘(추가 쿼리 0), V61 user_profiles.icon_file (2026-12-15-member-icon.txt)
- [x] 설치 매뉴얼: Java 25 설치(1.1)·Gradle 안내(1.2)를 PostgreSQL 앞에, 저장소·매뉴얼 주소를 javaboard로 (2026-12-15-install-java.txt)
- [x] README: 설치 절에 Java 25·gradlew 안내, 주요 기능에 최근 기능(프로필, 닉네임 아이콘, 한도·캐시 설정 등) (2026-12-15-readme-update.txt)
- [x] 설치 문서: git 설치를 README·INSTALL 맨 앞에(INSTALL 1.1, Java는 1.2) (2026-12-15-install-git.txt)
- [x] 설치 문서를 Ubuntu 26.04 LTS 기준으로(PostgreSQL 18, pg_bigm 소스 빌드), 다른 OS는 맞게 바꿔 쓰라고 안내 (2026-12-15-ubuntu-2604-docs.txt)
- [x] README 설치 절에 pg_bigm 설치(선택) 단계, INSTALL 3.2 DB 이름을 app_db로 (2026-12-15-readme-pgbigm.txt)
- [x] AGENTS.md: 하위 문서를 고치면 README도 함께 맞추는 규칙 (2026-12-15-agents-readme-sync.txt)
- [x] 설치 문서: 앱 전용 사용자 javaboard 만들기(INSTALL 1.1), 단계마다 [관리자]/[javaboard] 실행 계정 표시(INSTALL·README), FAQ (2026-12-15-install-accounts.txt)
- [x] INSTALL 3.2: pg_bigm은 소스 설치만, PGDG 패키지 언급 뺌 (2026-12-15-no-pgdg.txt)
- [x] 두 글자 검색은 pg_bigm 있을 때만: 설정 search.bigram_enabled(기본 끔) + 서버 확인, 아니면 검색어 3글자 이상(웹·앱), 시스템 상태에 확인 결과, INSTALL 부록 C (2026-12-15-bigram-search-switch.txt)
- [x] INSTALL 3.2: PostgreSQL 추천 설정 서버 메모리 16GB·32GB 두 가지(앱 -Xmx 포함) (2026-12-15-pg-memory-presets.txt)
- [x] SSL 없는 시험 서버: prod가 아니면 HTTP로 로그인(테스트로 고정), INSTALL 8.4 "시험 서버" nginx HTTP 예·README·FAQ (2026-12-15)
- [x] 시험 서버는 nginx 없이 http://<서버 IP>:8080으로도: INSTALL 5·8.4·8.5·9.3, README, FAQ (2026-12-15)
- [x] 관리자 주소 /admin(비밀 경로면 /<값>/admin)이 로그인 화면 또는 대시보드로 감, 문서에 로그인 주소 명시 (2026-12-15)
- [x] 관리자 API 화면 전용: HTTP Basic 옵션(`JAVABOARD_ADMIN_HTTP_BASIC`)·Swagger(springdoc) 제거, 테스트는 로그인 세션, 부하 테스트 setup.sh는 관리자 로그인 화면으로, 문서 정리 (2026-12-15)
- [x] 감사 로그 "더보기": 줄마다 펼치면 User-Agent·상세(관리자 로그는 HTTP 방식·대상) (2026-12-15)
- [x] 감사 로그 작업 구분 선택·배지 클릭 거르기, 대시보드 24시간 카드 → 보안 로그 걸러 열기 (2026-12-15)
- [x] 관리자 헤더 OTP 미설정 표시(가운뎃줄 + "미설정", 추가 쿼리 없음) — `2026-12-15-otp-header-state.txt`
- [x] 커뮤니티용 약관·개인정보처리방침·수집 동의 견본 `docs/policies/` — `2026-12-15-policy-templates.txt`
- [x] 감사 로그 더보기를 그 행 아래 넓은 칸(작업 구분~실행 일시 합침)에 표시 — `2026-12-15-audit-more-wide-row.txt`
- [x] 감사 로그 더보기를 펼쳐도 열 폭 그대로(긴 값 줄바꿈) — `2026-12-15-audit-more-fixed-columns.txt`
- [x] 관리자 금지어 화면 검색 금지어 설명 한 줄로 — `2026-12-15-word-filter-search-text.txt`
- [x] 관리자 사이드바 메뉴 그룹 이름 글자색 밝게 — `2026-12-15-admin-nav-group-color.txt`
- [x] 관리자 화면 폭 규칙 통일(왼쪽 정렬, 1400px·폼 900px, `AdminPageWidthTest`) — `2026-12-15-admin-page-width.txt`
- [x] 관리자 화면 최소 폭(내용 960px 아래로 안 줄고 가로 스크롤) — `2026-12-15-admin-page-min-width.txt`
- [x] 쪽지 창을 브라우저 창 왼쪽 위에 열기 — `2026-12-15-message-window-position.txt`
- [x] 쪽지 창을 마지막 맞춘 높이로 바로 열기 — `2026-12-15-message-window-height.txt`
- [x] 마이페이지 요약 화면, 회원 정보 수정·탈퇴는 버튼 + 본인 확인 한 번 더(비밀번호 또는 SNS·메일 코드, 10분), 계정 변경 POST 서버 검사 `@ReauthRequired` (2026-12-15-my-page-reauth.txt)
- [x] FAQ: 쪽지 새 창에 주소 줄이 보이는 이유(브라우저 피싱 방지, 끌 수 없음) (2026-12-15-faq-message-window-address-bar.txt)
- [x] 마이페이지 최근 로그인 기록(성공과 내 계정 로그인 실패, 90일 중 10개, V62 색인, 실패 기록에 시도한 계정) (2026-12-15-my-sign-in-history.txt)
- [x] 관리자 사이트 아이콘(파비콘) 올리기: 사이트 설정 맨 위 카드, 192px PNG로 다시 그림, 모든 화면·링크 미리보기 (2026-12-15-admin-site-icon.txt)
- [x] 약관·개인정보처리방침 견본에 게시글 AI 활용(검색·AI 답변·학습) 조항, FAQ (2026-12-15-policy-ai-use.txt)
- [x] 외부 사이트 이미지 차단(핫링크): Sec-Fetch-Site 403 + CORP, 설정 image.hotlink_block 기본 켬·허용 사이트 (2026-12-15-image-hotlink-block.txt)
- [x] AI 연결(MCP) 읽기 전용: /mcp/guest·/mcp/member(OAuth, CIMD·DCR), 게시판별 허용, 한도, 월별 통계(PostgreSQL 월 파티션), 회원 AI 제외·연결 관리, 관리자 강제 끊기, 허용할 AI 앱, 대시보드 현재 접속 회원·MCP 사용 중 (2026-12-15-mcp-connector.txt)
- [x] MCP 문서 보강: DEVELOPMENT(공유 조각 copy-text.js), INSTALL 파티션·서버 여러 대, README (2026-12-15-mcp-docs.txt)

## 2. 현재 상태 (Current Architecture State)
- DB: PostgreSQL (`app_db`), Flyway V56까지(V56(PostgreSQL): pg_bigm이 있으면 두 글자 검색 색인, V55: 신고 처리 상태, V54: 하루 업로드 사용량 `upload_usage`, V53: 안 읽은 수 카운터 `users.unread_notifications`·`unread_messages`·`unread_synced_at`, V52: 회원 공개 ID `users.public_id`, V51: 앱 푸시 `app_sessions.push_token`·알림 방법 `APP_PUSH`, V50: 앱 SNS 로그인 코드 `app_sign_in_codes`, V49: 회원 앱 로그인 `app_sessions`; V45: 게시판 글쓰기 양식·안내문 `boards.write_template`·`write_template_enabled`·`post_notice`·`post_notice_position`, V44: 스킨 여분 칸 `articles.extra_1`~`extra_5`·`extra_num_1`·`extra_num_2`·`extra_date_1`·`boards.skin_options`, V43: 인기글 `popular_articles`·`boards.popular_enabled`·`popular_min_recommends`·`popular_min_views`, V42: 검색 결과 건수 `search_logs.result_count`, V41: 팝업 공지 `popups`·`popup_images`·`popup_daily_stats`, V40: 목록 범위 `boards.list_scope`(1:1 문의), V39: 비밀글 `boards.secret_mode`·`articles.is_secret`·`article_comments.is_secret`, V38: 스크랩, V37: 출석체크, V36: 최신글 스킨 `boards.latest_skin` 기본 'basic', V35(PostgreSQL): 검색용 pg_trgm GIN 인덱스, V34: `search_logs` 검색 대상 확장(ALL·COMMENT·SITE), V33: 게시판 스킨 `boards.skin` 기본 'basic', V32: 회원 레벨 `member_levels`·`users.member_level` 2·ACL 주체 LEVEL·권한 LIST, V31: `board_audit_logs` 작성 제한용 인덱스, V29: 포인트 `point_once`·`board_point_settings`·`point_histories.remaining_points`·`board_id`, V30(PostgreSQL): `point_histories` 월별 파티션, V2: `users.last_login_ip`, V3: `users.password_hash` NULL 허용·`users.username_generated`, V4: `users.terms_agreed_at`·`privacy_agreed_at`, V5: 기존 일반 관리자의 관리자 메뉴 권한 시드(Java 마이그레이션, 스키마 변경 없음), V6: `acl_policies` 주체 기준 인덱스, V7: `acl_policies` 값 CHECK 제약·삭제된 관리자 규칙 정리, V8: `board_groups`·`boards`, ACL 작업 `REPLY`·`COMMENT`, V9: `articles`, V10: `article_comments`, V11: 감사 로그 목적별 4개 테이블, V12: `banner_groups`·`banners`·`banner_daily_stats`, V13: `messages`·`message_blocks`, V14: `current_visitors`, V15: `search_logs`·`daily_search_stats`, V16: `article_votes`·게시판 추천 설정·글 추천 수, V17: `board_reports`·게시판 신고 설정, V18: `notifications`·`notification_channel_settings`, V19: `users.login_failed_since`, V20: `polls`·`poll_options`·`poll_votes`·`poll_vote_options`·게시판 투표 설정, V21: `user_agent_daily_stats`, V22: `article_attachments`·`attachment_downloads`·게시판 첨부 설정·DOWNLOAD 규칙 복사, V23: `editor_images`·게시판 본문 입력 방식·글 문서 형식, V24: `boards.new_mark_hours`, V25: 글에 딸린 행의 `board_id`·묶음 외래 키, V26(PostgreSQL만, `db/vendor/postgresql`): 게시판별·월별 파티션 — `docs/DB_DESIGN.md` "DB 생성 규칙: 파티셔닝", V27: `site_setting_groups`·설정 그룹·순서, V28: `admin_menu_groups`·`admin_menu_positions`). 테스트는 H2 + Hibernate 스키마 생성으로 실행, 단 `FlywayMigrationTest`는 H2(PostgreSQL 모드)에 실제 마이그레이션을 적용하고 엔티티 검증(validate)
- Security: 로그인 화면 분리 — 회원 `/login`(성공 시 홈 `/`), 관리자 `/admin/login`(성공 시 `/admin/dashboard`), 각 화면은 다른 종류 계정 거부, 실패 시 각 화면 `?error=true`. 관리자 화면(`/admin/**`)은 별도 보안 체인. `/`·`/register`·게시판 읽기 `/boards/**`는 누구나(게시판 쓰기는 로그인 회원), `/my/**`·쪽지 `/messages/**`는 회원만(관리자 제외). SNS 로그인(네이버·카카오·구글·애플)은 `JAVABOARD_OAUTH_*` 키가 설정되고 관리자 사이트 설정 `social.<id>.enabled`(기본 true)가 켜진 SNS만 동작(관리자는 SNS 로그인 불가). 회원 `POST /logout` 후 `/login?logout`, 관리자 `POST /admin/logout` 후 `/admin/login?logout`. 로그인 실패 차단은 관리자 사이트 설정 `login.*`(IP+아이디·IP·계정 3단, 다시 차단되면 두 배). 세션은 Spring Session JDBC로 PostgreSQL `SPRING_SESSION`에 저장(쿠키 `SESSION`, 30분 유휴 만료, 서버 재시작 후에도 유지)
- 권한(ACL): `acl_policies` 하나로 회원 대상 권한(게시판 그룹·게시판)과 관리자 메뉴 권한을 관리. 관리자 메뉴는 슈퍼 관리자 전체, 일반 관리자는 부여받은 메뉴만(보기=조회, 관리=변경, 대시보드는 모두). 대상에 규칙이 하나도 없을 때만 상위를 따르고, 관리자 화면은 기본 우선순위 허용 규칙만 바꿈(DENY 등은 유지). 관리자 세션은 회원 ACL에서 "모든 방문자"로만 판정. 관리자 메뉴 권한은 "관리자 관리"의 관리자별 "메뉴 권한" 창에서 사이드바 그룹별로 설정, 회원 대상 권한은 게시판·게시판 그룹 화면의 권한 표
- Network: 서버는 IPv4 전용으로 기동(`JavaboardApplication.main`에서 `java.net.preferIPv4Stack=true`), 감사 로그 IP는 IPv4
- Audit: 목적별 4개 테이블(V11, `AuditLogKind`) — 관리자 작업 `admin_audit_logs`·회원 본인 계정 작업 `member_audit_logs`·회원의 글·댓글 `board_audit_logs`는 업무와 같은 트랜잭션(`MANDATORY`), 로그인 성공과 인증·인가 실패 `security_audit_logs`는 별도 트랜잭션(`REQUIRES_NEW`). 관리자 화면 `/admin/audit-logs`·`/admin/member-audit-logs`·`/admin/board-audit-logs`·`/admin/security-logs`
- Web UI: `/admin/*` Thymeleaf 공통 레이아웃(헤더 + 좌측 사이드바) + Tailwind CSS(직접 빌드, `scripts/build-admin-css.sh`, CSP로 외부·인라인 스크립트/스타일 차단). 성공 알림은 헤더 로고 오른쪽 공통 알림 영역(알림이 있을 때만 표시)(`adminNotice.show`/`reloadWith`)으로 표시, 입력 오류는 각 폼 안에 표시. 사이드바: 대시보드 아래 그룹(사이트·차단·회원·게시판·통계·배너·관리자·감사 기록)으로 나눠 표시, 슈퍼 관리자가 "메뉴 관리"에서 그룹·순서 변경(V28), 메뉴 이름·아이콘·처음 자리는 `@AdminMenu`. 목록 건수는 `admin.page_size` 설정, 페이지 이동은 공통 조각 `admin/pagination.html` + `PageNavigation` 사용
- Admin 계정: 추가·수정·삭제는 SUPER_ADMIN만 가능, SUPER_ADMIN 계정은 삭제 불가·본인만 수정(보호됨). 수정은 이메일·비밀번호만. 삭제는 소프트 삭제(WITHDRAWN, 아이디 재사용 불가)
- 게시판: 관리자 화면에서 게시판 그룹·게시판 관리와 권한 표(그룹 따름·게시판 권한) 완료. 공개 게시판 목록·글 보기·글쓰기·답글·수정·삭제·공지·댓글(2단계, 삭제 표시 설정)·추천·비추천·신고·투표(게시판별 설정) 완료(일반 텍스트). 첨부 파일은 다음 작업
- 공개 화면: 홈(`/`, 최근 글·그룹별 게시판 위젯)과 공통 레이아웃·조각, 사이드바 로그인/프로필 카드·게시판 메뉴, 게시판 화면(`/boards/**`)
- 배너: 관리자 "배너 그룹"·"배너 관리"·"배너 통계", 자리 홈 상단·사이드바 하단·게시판 상단, 이미지·애드센스, 일별 노출·클릭(메모리 묶음 → `banner.stats_flush_seconds`마다 반영), 이미지는 `JAVABOARD_BANNER_UPLOAD_DIR`(기본 `./data/banners`)
- 사이트 설정: 그룹별 표시(관리자가 그룹 추가·이름 변경·이동·삭제, 그룹 없는 설정은 "미분류"), 설정 ▲▼ 순서, 시스템 설정은 값만 수정·삭제 불가, 관리자가 추가한 설정은 삭제 가능
- 쪽지: 회원 간 1대1(여러 명 발송은 받는 사람마다 1통), 닉네임 지정, 서로 차단, 쪽지 창(`layouts/popup.html`)에서 받은/보낸 쪽지함(제목·내용 검색)·보내기·차단 목록, 헤더·사이드바 ✉ 뱃지, 하루 발송 한도 `message.daily_send_limit`(기본 100), 쪽지함 목록 수 `message.page_size`(기본 10)
- 금지어: 글·댓글·쪽지 제목·본문과 닉네임 검사(`service/wordfilter`), 관리자 "금지어" 화면에서 금지어·닉네임 금지어·허용어 관리
- 현재 접속자: 공개 사이드바 합계, 허용시간 `presence.window_minutes`, 저장소 DB(기본)/Redis(`JAVABOARD_PRESENCE_STORE`)
- 방문자 통계: 관리자 "방문자 통계"(일별·월별), 공개 사이드바 오늘·이번 달 방문자는 `visit.show_in_sidebar`로 켤 때만
- 검색어 통계: 게시판 검색 기록(`search_logs`, 기본 90일 보관)·날짜별 검색어 집계(`daily_search_stats`), 관리자 "검색어 통계"에서 인기 검색어·최근 검색 확인(공개 화면 표시는 아직 없음)
- IP 차단: 관리자 "IP 차단"에서 IPv4 주소·대역 관리, 공개 화면만 차단(관리자 영역 제외)
- 첨부 파일: 게시판 관리에서 게시판별 첨부 규칙, 관리자 "다운로드 기록"에서 받기·원본 보기 기록 확인
- 웹편집기: 게시판 관리 "본문 입력"에서 텍스트만/웹편집기, 관리자 "웹편집기"에서 기능별 허용·금지(`editor.features`), 편집기 번들은 `scripts/build-editor.sh`로 빌드해 커밋
- 봇 차단: 관리자 "봇 차단"에서 User-Agent 차단 규칙(기본 없음)·빈 User-Agent 차단·robots.txt, "User-Agent 통계"에서 일별·월별·상위 User-Agent 확인
- 회원: 회원가입(`/register`, 이용약관·개인정보 수집·이용 필수 동의와 관리자가 켠 선택 동의, SNS 가입도 같음, 회원 정보에서 선택 동의 변경)·마이페이지(정보 수정·탈퇴) 제공. `users`+`user_profiles`, 그룹은 관리자가 정의하는 `user_groups`(기본·고정 그룹 없음)+`user_group_members`. 관리자 계정은 회원 목록에서 제외, 차단(BLOCKED) 회원은 로그인 불가
- Total Quality Gate (2026-12-15, AI 연결 MCP): 880개 테스트(opt-in SKIP 포함: PostgreSQL·브라우저·관리자 매뉴얼 사진), 실패 0 (`./gradlew test`)
- 시간대: 화면에 보이는 시각은 서비스 시간대(사이트 설정 `site.time_zone`, 기본 Asia/Seoul) 기준. DB 저장은 시간대 없는 TIMESTAMP로 저장 시간대(환경변수 `JAVABOARD_STORAGE_TIME_ZONE`, 기본 Asia/Seoul) 기준이며 서버 시간대와 무관. 모든 작업에서 서버 시간대 API는 쓰지 않음(`ServerTimeZoneUsageTest`)
- 문서 언어: 모든 페이지의 `<html lang>`은 사이트 설정 `site.language`(기본 ko). 화면 문구는 한국어만 있음
- 작업 규칙: 모든 개발·수정에 `AGENTS.md` "코드 구조와 재사용"(확장성·모듈화·중복 방지) 적용. 기능별 규칙은 `docs/FEATURES.md`, 공통 코드 목록은 `docs/COMMON_CODE.md`(작업하는 기능만 읽고 갱신)
- 개발 환경: 작업 프롬프트는 Gemini에서 작성, 구현은 Claude Code (Claude Opus 5.5)

## 3. 다음 진행 작업 (Next Step Prompt)
2026-12-09에 정리함: 끝난 항목과 규칙으로 옮겨진 항목은 지우고, 같은 일은 하나로 합쳐 누가·언제 할 수 있는지에 따라 네 갈래로 나눔. 갈래 안에서는 위가 먼저입니다. 새 항목도 맞는 갈래의 맨 위에 더합니다.

### 3.1 바로 할 수 있는 것 (Claude가 이어서)
- [ ] AI 연결(MCP) 이어서: 인터넷에 열린 사이트에서 실제 Claude·ChatGPT 연결 확인, 쓰기 도구(글·댓글)는 사용자가 정할 때, 서버 여러 대면 "지금 MCP 사용 중"·호출 한도를 공유 저장소로
- 실제 PostgreSQL + pg_bigm에서 BigramSearch 확인 쿼리(파티션 표 색인) 확인, 매뉴얼 시스템 상태 사진 다시 찍기
- Ubuntu 26.04 + PostgreSQL 18에서 기동·마이그레이션·pg_bigm 빌드 확인(사용자 설치 테스트 결과 반영)
- Gradle 9.1 이상으로 올릴지 검토(공식 Java 25 지원), 관리자 매뉴얼 새 Pages 주소 확인
- 닉네임 아이콘: 관리자가 다른 회원의 아이콘을 지우는 화면, 매뉴얼 사진 다시 찍기
- [ ] 회원 프로필 이어서: 앱 API로 내 프로필 쓰기·다른 회원 프로필 읽기(API 스레드), 관리자가 회원 프로필을 보고 지우는 기능이 필요한지, 관리자 매뉴얼 사이트 설정 사진 다시 찍기
- [ ] 회원 메뉴 이어서: 앱 API의 글·댓글 글쓴이에 공개 ID(`authorKey`) 싣기와 공개 ID로 쪽지·작성글(API 스레드), 브라우저 테스트로 메뉴 열기·닫기·키보드 확인, 다른 스킨(한줄·문의)과 통합 검색 결과의 글쓴이에도 메뉴를 넣을지, 사이트 전체 "작성글 보기"(지금은 그 게시판만)
- [ ] Turnstile 장애 규칙 이어서: Java 25로 `TurnstileTest`·`TurnstilePassTest` 다시 확인, 봇 차단 화면 브라우저 테스트, 관리자 매뉴얼 봇 차단 사진 다시 찍기. 앱 API 가입에는 Turnstile이 없음(필요하면 방식 결정)
- [ ] 회원 앱 API 이어서: 비밀 관리자 경로를 켠 실제 서버에서 관리자 화면 전체 확인(브라우저 테스트를 비밀 경로로도), 실제 Firebase로 푸시 확인, 앱 글 보기 본문(`contentHtml`)의 편집기 이미지 주소를 앱 주소로, 앱에서 로그인 알림 설정(지금은 웹만), 관리자 매뉴얼 "앱" 설정 사진에 요청 한도 칸, 서버 여러 대일 때 요청 한도를 공유 저장소(Redis)로. 관리자 매뉴얼 설정 사진("앱" 그룹) 다시 찍기, 실제 PostgreSQL로 V49~V51 마이그레이션 확인(`PostgresFlywayMigrationTest`), 실제 SNS(카카오 등)에서 앱 주소로 돌아가기 확인(개발 앱 필요)
- [ ] DDoS 대응 문서: INSTALL 8.4에 nginx `limit_req`·`limit_conn` 예시, Cloudflare 프록시 뒤에서 실제 방문자 IP(`CF-Connecting-IP`) 넘기기(IP 차단·로그인 제한·감사 로그가 맞게), FAQ 질문 추가(앱 API 요청 한도는 있음, 웹 화면에는 IP별 요청 수 제한이 없음)
- [ ] 검사 테스트 추가: 게시판 목록·홈 화면 쿼리 수 고정(`AclQueryCountTest`처럼), 템플릿이 참조하는 정적 파일(`th:src`·`th:href`)이 실제로 있는지, 관리자 화면의 변경 버튼(`edit-`·`delete-`·`open-` 등)에 `data-manage`가 빠지지 않았는지
- [ ] 배너 대화상자에서 올리고 저장하지 않은 이미지 파일을 주기적으로 지우기
- [ ] `@PlainText`를 다른 입력 폼(닉네임, 관리자 약관·설정 등)에도 적용 검토
- [ ] custom 폴더 도구: custom 템플릿의 CSP 위반을 미리 찾는 검사 명령, custom 템플릿용 Tailwind 빌드(지금은 `custom.css`에 직접), Windows에서 `scripts/custom-changes.sh` 대체 방법
- [ ] 문서: README와 INSTALL에 겹친 관리자 OTP 설명 정리(README는 링크만), 의존 라이브러리 라이선스 목록(배포 jar 포함분)

### 3.2 결정이 먼저 필요한 것 (Gemini 프롬프트에 방향을 적어 주면 진행)
- [ ] 관리자 세션이 끝난 뒤 저장하면 지금은 CSRF 검사가 먼저 걸려 "요청에 대한 접근이 거부되었습니다."(403)가 나옴: "다시 로그인하세요"(401)로 바꿀지(보안 설정·보안 로그 기록이 바뀜)
- [ ] 오류 기록 이어서: 없는 주소(404)를 많이 찌른 IP의 자동 차단 기준(지금은 화면에서 눌러 차단), 오류 기록 자동 삭제·보관 기간(지금은 PostgreSQL "DB 파티션"에서 달 단위로 지움; H2·MariaDB는 지울 방법 없음), 서버 오류가 날 때 관리자 알림
- [ ] 새 알림 종류(모두 `ck_notifications_type`을 넓히는 마이그레이션): Q&A 채택된 답변 작성자, 상담 문의 새 문의(관리자), 중고장터 거래 마감(댓글 단 회원), 구인 마감일 전, 투표 마감(참여자·글쓴이), 새 신고(대시보드 카드 포함)
- [ ] 인기글 사이트 노출과 그 스킨, 인기글이 된 뒤 비밀글·공지로 바뀐 글을 뺄지, 글 복사 때 인기글을 따라가게 할지
- [ ] 게시판 관리자 OTP: 별도 설정 `security.board_manager_otp_required`(설치 때 꺼짐), 게시판 MANAGE 회원의 회원·SNS 로그인에 OTP 단계(`OtpSignIn.gate(MEMBER, …)`), 회원 본인 OTP 화면, 회원 완전 삭제 때 복구 코드 처리
- [ ] 관리자 로그인 보강: 복구 코드 다시 만들기, 메일 인증 코드 예비 수단, 예전 주소 `/login`으로 온 관리자 안내(지금은 일반 실패 문구), 지금 차단된 IP·계정 목록과 해제 화면, 로그인 차단 직전 CAPTCHA(외부 CDN 없이)
- [ ] 검색 2단계: pgvector 벡터 검색 + 키워드(pg_trgm)를 RRF로 합친 하이브리드. 임베딩 방식(서버 안 로컬 모델 / 외부 API / 둘 다) 결정, PostgreSQL 서버에 pgvector 설치(sudo) 필요
- [ ] 비회원 글쓰기(클레임 접수 등: 이름·연락처·비밀번호, 동의, 비밀글, honeypot·제출 시간 검사, 관리자 알림) — 스키마 협의. 상담 문의 스킨으로 충분한지 먼저 판단
- [ ] 약관: 이전 버전·시행일 보관과 변경 고지, 바뀐 약관 기존 회원 재동의(개인정보 수집·이용 동의가 없는 회원 포함, 버전별 동의 기록), 마케팅 수신 동의 회원에게 2년마다 알림(법적 의무), 관리자 회원 상세에 동의 내역·일시, 관리자가 등록한 회원(동의 시각 NULL) 처리
- [ ] 배너 자리 추가: 글 위·아래(기간·기기·통계, 게시판별 지정 여부), 글 보기 본문 아래·모바일 전용, 모바일에서 사이드바 하단 배너가 본문 위에 보이는 점
- [ ] 게시판 스킨·양식: 글이 있는 게시판의 스킨 변경을 막을지 경고만 할지, 사이트 검색에 여분 칸 포함, 갤러리 카드용 작은 썸네일과 편집기 "첫 그림"을 문서 순서로, 홈 위젯에 보일 게시판·순서 선택(지금은 메뉴 앞 12개), 한 게시판 여러 양식·공용 양식(별도 테이블), 목록·글쓰기 화면에도 안내문
- [ ] 스킨별 세부: 구인(직접 마감한 공고 다시 열기, 게시판 관리자 회원에게 닫힌 글 검색 요약), 중고장터(마감 글을 댓글 단 회원의 사이트 검색에 보일지, 마감 글 이동·복사 때 상태), Q&A(채택하지 않은 질문의 묶인 포인트를 기간 뒤 돌려줄지, 채택된 질문 이동 때 채택 표시 유지, 답글의 포인트 칸 막기), 상담 문의(접수한 문의 수정·취소), 한줄(글 주소로 열 때 그 글이 있는 페이지로, 공지로 올리는 방법, 삭제 뒤 보던 페이지 유지), 1:1 문의(관리자 화면의 답변 대기 목록)
- [ ] 게시판 세부: 비밀글을 누가 잠갔는지 기록하는 칸(작성자 선택 게시판에서 작성자가 풀 수 있음), 관리자 계정의 비밀 댓글 전환 화면, 글 이동 때 스크랩이 따라가게, 이동한 글의 옛 주소 안내, 댓글이 아주 많은 글의 댓글 페이지 나누기, 서버 임시 저장(다른 PC에서 이어 쓰기)
- [ ] 회원: 로그인 뒤 보던 글·글쓰기 화면으로 돌아가기, 레벨 1 회원의 받은 쪽지 열람, 조건에 따른 자동 레벨 변경·그룹에 레벨 적용, 탈퇴 복구·여러 회원 한꺼번에 삭제·오래된 탈퇴 회원 자동 완전 삭제, 같은 IP 회원 찾기, 마이페이지 비밀번호 확인 실패 횟수 제한, 회원 검색·필터(아이디·그룹·상태)와 그룹 정렬, 관리자 회원 상세(로그인 기록·연동된 SNS·이메일 인증 상태 직접 변경·SNS 연동 해제), 닉네임 다음 변경 시각 미리 표시, 관리자 활성/비활성·역할 변경
- [ ] 회원 가입·메일·SNS: 메일이 끊긴 동안 가입한 회원과 오래 인증하지 않은 회원 처리, 회원정보 수정·SNS 가입의 이메일 중복 안내를 확인 메일 방식으로 바꿀지, IP별 메일 발송 제한·메일 제목에 사이트 제목, 개발용 가짜 메일함(`bootRunFakeSns`처럼), SNS를 끌 때 그 SNS로만 로그인하는 회원 수 경고, SNS 가입 대기 정보가 세션에 10분 남는 점, 탈퇴 때 SNS 연동을 바로 지울지, 관리자 API DTO(`MemberCreateRequest`, `AdminUserCreateRequest`/`UpdateRequest`) 검증 애너테이션을 `@UsernameField` 등으로(오류 메시지가 바뀜)
- [ ] 쪽지·알림: 기본 하루 한도(100통) 하향, 보낸·받는 사람 닉네임 검색, 쪽지를 열었다 돌아올 때 검색 유지, 쪽지함 검색에 검색 금지어 적용, 새 쪽지·알림 실시간 갱신, 쪽지 신고, 오래된 쪽지·알림 자동 삭제, 회원그룹별 쪽지 권한, 웹 푸시·앱 푸시(`NotificationChannel` 상수 + CHECK 확장 마이그레이션 + `NotificationCreatedEvent` 수신 빈), 모바일 헤더에 알림 아이콘
- [ ] 금지어·신고·추천: 기본 욕설 목록 제공, 숫자 섞기("병1신")·초성·비슷한 글자 변형, 이미 저장된 글·닉네임 중 금지어 찾기, 회원 아이디·관리자 입력에도 적용; 신고 처리 상태(접수·완료·기각)·N회 이상 자동 숨김; 추천한 회원 목록·추천 포인트·새로고침 없이 누르기·관리자 투표 기록 화면
- [ ] 첨부·편집기·투표: 한도를 넘는 업로드가 CSRF 403으로 보이는 문제, WebP 작은 사본(ImageIO가 못 읽음), 게시판 너비를 바꿔도 작은 사본을 다시 만들지 않음, 바이러스 검사 연동; 편집기 표·글자 크기·이미지 크기 조절, 이미지 하루 업로드 한도(100개) 설정화; 글 목록에 투표 아이콘, 글쓰기 화면에서 바로 투표 만들기
- [ ] 통계: 공개 화면 인기 검색어(관리자 켜기)·욕설·광고 검색어 숨김·CSV, 방문 페이지뷰·유입 경로·기기별·대시보드 카드, 현재 접속자 회원/비회원 구분·일별 최대 동시접속, 배너 통계 CSV·대시보드 카드, 출석 통계(일별 출석자)·주간 랭킹 캐시, DB 파티션 정확한 행 수, 오래된 로그를 월 파티션째 지우는 보관 정리, 막힌 이메일 도메인을 쓰는 기존 회원 수, 팝업 통계 반영 주기 설정 화면
- [ ] 봇 차단·Turnstile: 추천 차단 목록(AI 수집기·SEO 봇·스크립트) 버튼, 통계에서 바로 "차단 목록에 추가", IP별 접속 횟수 제한(위장 봇), 검색 로봇 진위 확인(역방향 DNS, Turnstile 예외 User-Agent 위조 대비), 쓰는 도중 Turnstile 통과 기록이 만료될 때(남은 시간 확인 등)
- [ ] 권한: DENY 규칙·우선순위를 관리자 화면에서 지정할지, 회원 ACL 규칙 캐시, 게시판에 묶이지 않는 "회원 활동" 권한 표준 방식(`FixedKeysResourceType`), 게시판별 관리자·관리자 역할 묶음, 권한 관리 화면 페이지 나누기·검색, 동시 요청 때 그룹 삭제와 부여 경합
- [ ] 설정·화면: 사용자가 직접 더한 설정의 값 검증, 기존 개발 DB의 포인트 설정을 "포인트" 그룹으로 옮길지, 관리자 포인트 내역 닉네임 검색, 관리자 CSS에도 `[hidden]` 우선 규칙, 다국어 화면 문구(메시지 번들), 로그아웃 감사 기록·로그아웃 안내 문구
- [ ] 개발 방식: 토큰 절감(작업마다 새 세션, 이 README 67KB 요약, 작은 작업은 가벼운 모델), CI에서 브라우저 테스트·PostgreSQL 마이그레이션 테스트(Testcontainers 등)를 돌릴지, 배포용 jar(릴리스) 만들기, 이름 붙인 테마 여러 개·코드 없이 더하는 스킨(플러그인), 첫 관리자를 SQL 대신 명령으로 만들기

### 3.3 직접 하셔야 하는 것
- [x] 관리자 매뉴얼 첫 배포(2026-12-09, Pages Source를 GitHub Actions로, 10쪽·사진·장 안 링크 확인): GitHub 저장소 Settings → Pages → Source를 "GitHub Actions"로 한 번 바꾸고, Actions의 "Admin manual"을 다시 실행해 https://2cpu-kr.github.io/javaboard/ 가 열리는지(메뉴·검색·사진·장 안 링크) 확인
- [ ] 개발 DB 준비: 빈 DB로 다시 만든 뒤 관리자 계정을 직접 등록(비밀번호는 문서에 남기지 않음)하고 필요한 게시판·설정 다시 만들기, 개발 DB 정기 백업(pg_dump) 여부
- [ ] 기존 일반 관리자에게 새 메뉴 권한 부여(슈퍼 관리자, 관리자 관리 → 메뉴 권한): 게시판 그룹·게시판 관리, 배너 3개, 권한 관리(`acl`), 회원 레벨, 웹편집기, 신고 관리, 다운로드 기록, 봇 차단, User-Agent 통계
- [ ] 개발 서버에서 브라우저로 화면 확인(휴대폰 폭 포함; WSL에는 Noto Sans KR을 `~/.local/share/fonts`에 넣어 자동 스크린샷도 한글이 보임):
  - 회원: 가입·SNS 가입 약관 동의와 "보기" 팝업(긴 본문, iOS Safari), 가입 제한, 마이페이지(닉네임 변경 제한, 내 글·내 댓글, 스크랩, 선택 동의), 포인트(`/my/points`, 로그인 상자, 읽기 차단), 출석(포인트 안내·꺼짐 안내), 회원 레벨 표시
  - 게시판: 글쓰기·답글·공지·검색·댓글·삭제, 비밀글, 추천, 신고, 투표(날짜 입력칸·결과 막대), 첨부(업로드·이미지·받기·원본), 웹편집기(한글 입력 중 도구, 이미지 붙여넣기·끌어다 놓기, 유튜브), 복사·이동, 스킨 8종(갤러리·최신글 스킨, 구인 마감·다른 회원으로 열기, 중고장터 환급, Q&A 채택, 상담 문의 비회원 문의, 한줄 쓰기·수정, 1:1 문의), 양식·안내문, 등록하지 못한 글(Turnstile 만료 뒤, 휴대폰)
  - 사이트: 쪽지 창(새 창·휴대폰 새 탭·✉ 뱃지), 알림 창, 팝업(새 창이 막히면 레이어, 배경 이미지 위 글자), 배너, 현재 접속자·방문자 사이드바, 사이트 검색
  - 관리자: 로그인 화면, 대시보드, 회원·회원그룹·관리자 관리 대화상자와 차단·삭제·완전 삭제, 회원 정보 수정, 관리자 메뉴 배치·메뉴 권한, 환경설정 그룹 이동, `site.time_zone`·`site.language` 변경, 게시판 그룹·게시판·권한 표, 공지 지정, 권한 관리, 금지어, IP·이메일 도메인·봇 차단과 `/robots.txt`, 로그인 차단 설정과 문구, 네 감사 로그, 검색어 통계, 방문자 통계, DB 파티션(지난 달 삭제), 인기글, 다운로드 기록, 웹편집기 설정
  - 세션: 로그인 뒤 `spring_session` 행, 재시작 뒤 로그인 유지, 로그아웃 때 행 삭제
- [ ] 관리자 OTP: 개발 서버 `.env`에 `JAVABOARD_OTP_ENCRYPTION_KEY`(직접 생성)를 넣고 실제 휴대폰 인증 앱(iPhone 암호 앱·Google Authenticator)으로 QR 등록·로그인
- [ ] custom 폴더를 실제 사이트 화면으로 써 보기(개발 서버에 `custom/` 만들고 머리글·바닥글·`custom.css`)
- [ ] 개발 서버에서 외부 서비스 시험: Cloudflare Turnstile 테스트 키, 실제 SMTP(예: Gmail 앱 비밀번호)로 테스트 메일·찾기·가입 인증, 실제 Redis로 `JAVABOARD_PRESENCE_STORE=redis`
- [ ] GitHub 저장소: Security 탭에서 비공개 보안 신고 켜기, `NOTICE` 파일과 소스 파일 머리 라이선스 표기 여부 결정

### 3.4 운영 서버가 있어야 하는 것
- [ ] INSTALL 8.7 "바뀐 파일만 백업"(rsync --link-dest) 예시를 실제 서버에서 돌려 보고 복원까지 확인
- [ ] 새 서버에서 INSTALL.md 순서대로 실제 설치: systemd·nginx·ufw·백업 스크립트 예시 실행, `SPRING_PROFILES_ACTIVE=prod`와 프록시의 `X-Forwarded-Proto`·`X-Forwarded-For`, 프록시 업로드 한도(`client_max_body_size`), 업로드 폴더 백업, 운영 DB 계정의 파티션 생성 권한, 서버 사양 측정
- [ ] 복원을 처음부터 끝까지(`DROP/CREATE DATABASE` → `pg_restore --role`) 임시 DB에서 실행해 보기(개발 계정은 DB 생성 권한이 없어 백업·목록 확인만 함)
- [ ] 실제 키로 확인(live): SNS 4종(개발자 콘솔에 앱·콜백 등록, `JAVABOARD_OAUTH_*`; 애플은 https와 Services ID·키 .p8, 카카오 이메일은 비즈 앱 동의 항목), SNS 공식 로고·문구 가이드, Turnstile 실제 키, 운영 SMTP와 도메인 SPF·DKIM·DMARC, 애드센스 광고와 광고용 CSP 허용 주소
- [ ] 서버 여러 대: 예약 작업 13개가 함께 돌아도 되는지(필요하면 한 대만), 로그인 차단의 메모리 부분을 Redis 등 공용 저장소로, 배너 이미지 저장소(공유 디스크·오브젝트 스토리지)와 클릭 중복 제거·집계, 세션 공유와 만료 세션 행 정리, 봇 차단 규칙별 차단 횟수를 DB에 남길지
- [ ] 운영하면서: 작성 제한·가입 제한 기본값 조정(같은 IP를 쓰는 곳), 글이 많을 때 내 글·쪽지 검색 조회 속도, 선착순 출석 순번 충돌을 실제 동시 요청으로, Tiptap·esbuild 보안 업데이트 때 다시 빌드
- [ ] DB 바꾸기·시간대: 저장 시간대를 바꿔야 할 때(예: UTC) 기존 행 시각 변환 절차, MariaDB/MySQL로 옮길 때 같은 저장 시간대로 시각이 그대로 읽히는지
- [ ] 안 읽은 수 카운터: 실제 PostgreSQL로 V53 확인, 관리자 매뉴얼 사이트 설정 사진 다시 찍기
- [ ] 배너·팝업 일별 통계와 404 기록(`NotFoundCounter`)도 `UpdateOrInsert.applyAll` 묶음 쓰기로 바꿀지, User-Agent를 브라우저·OS로 줄여 저장할지(사용자 결정)
- [ ] 썸네일: 실제 큰 사진(수천만 화소)으로 메모리 사용량 측정
- [ ] 검색: 게시판 목록 안 검색 건수 캐시 검토, "1000+" 끊어 세기(하지 않음, 필요하면), 검색 기록 큐가 넘치는 상황 확인
- [ ] 파티션 키: 글(`articles`) 조회도 `board_id`와 함께(findById 등), 신고 목록 댓글·알림 댓글 제목·댓글 수정 UPDATE
- [ ] 댓글 페이지: 브라우저 테스트(BoardScreensBrowserTest)와 예전 `#comment-` 주소를 다시 여는 board.js 확인
- [ ] 홈 캐시: 서버 여러 대에서 즉시 반영이 필요하면 공용 캐시(Redis)로
- [ ] 오류 목록: 스택 트레이스 펼치기 브라우저 테스트(AdminScreensBrowserTest) 확인
- [ ] 업로드 사용량: 매뉴얼 화면 사진(`scripts/manual-screenshots.sh`)과 관리자 브라우저 테스트
- [ ] 본문 한도: 설정을 아주 크게 하면 편집기 문서 노드 5,000개 한도에 먼저 걸림(필요하면 함께 늘리기), 브라우저 테스트
- [ ] 공유: URL 복사 브라우저 테스트, 앱의 SNS 공유(앱 작업)
- [ ] 포인트 정책: 앱 API(필요하면 같은 절을 JSON으로), 브라우저 테스트
- [ ] 첨부 미리보기: 실제 휴대폰 브라우저(Safari 등) 확인
- [ ] 글자 수: 앱 화면 표시, 숫자 설정 클래스(CommentPageSize 등) 공통 기반 정리
- [ ] 신고 처리: 게시판 관리자 신고 화면 브라우저 테스트, 매뉴얼 예시 데이터에 신고 넣기, 처리 결과를 신고자에게 알릴지(미정)
- [ ] 찾기: 인증 켜기 전 가입 회원 안내, 매뉴얼 메일 설정 사진 다시 찍기
- [ ] 실제 SNS로 본인 재확인(재로그인) 확인, Flutter 앱에 본인 확인 흐름 넣기
- [x] ~~두 글자 검색어는 pg_trgm 인덱스를 못 써 수 초 걸림~~ → pg_bigm(V56). 운영 DB에 pg_bigm 설치 필요(INSTALL 3.2)
- [ ] 서버를 여러 대로 띄우면 목록 글 수가 서버마다 조금 어긋날 수 있음(`BoardPostCounts`, 다음 셀 때 맞춰짐)
- [ ] 감사 로그 등 다른 큰 관리자 목록도 키셋 페이징(필요하면)
- [ ] 예전 그림의 WebP·작은 사본 일괄 만들기(필요하면)
- [ ] 시스템 상태 매뉴얼 사진 다시 찍기("미뤄 둔 사진 사본"·"보낼 메일·푸시" 줄)
- [ ] 운영 서버(Java 25)에서 `-XX:+UseCompactObjectHeaders`로 기동·메모리 확인
- [ ] 부하 테스트를 실제 운영 사양 서버에서 다시 재기(k6는 다른 컴퓨터에서, `scripts/loadtest/README.md`)
