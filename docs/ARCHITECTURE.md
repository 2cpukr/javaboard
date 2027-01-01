# javaboard 아키텍처 기준

코드가 어느 패키지에 있고 모듈끼리 어떻게 연결되는지 적은 문서입니다. 기술 스택은 README "기술 스택", 작업 규칙은 `AGENTS.md`, 기능별 정책과 클래스는 `docs/FEATURES.md`에 있습니다.

## 실행 구조
- 하나의 Spring Boot 애플리케이션이 사이트 화면, 관리자 화면(과 화면이 쓰는 `/api/admin` 요청), 회원 앱 API를 모두 서버에서 처리합니다(Thymeleaf 서버 렌더링, 화면 스크립트는 `static/*-ui`의 작은 JS 파일).
- DB 스키마: 기동할 때 Flyway가 `classpath:db/migration`(공통)과 `classpath:db/vendor/{vendor}`(PostgreSQL 전용: 파티션, `pg_trgm`)를 적용한 뒤 Hibernate가 매핑을 검증합니다(`ddl-auto=validate`, `spring.sql.init.mode=never`).
- 보안 체인 네 개(`config/SecurityConfig`): `/api/v1/**` 회원 앱 API `appSecurityFilterChain`(세션 없음, Bearer 토큰), `/admin/**` 관리자 화면 `adminSecurityFilterChain`, 그 밖의 `/api/**` `apiSecurityFilterChain`, 나머지 사이트 `securityFilterChain`. 그 앞에서 관리자 문(`security/admin/AdminGateFilter`: 비밀 경로·허용 IP, 관리자 영역만), IP 차단(`IpBlockFilter`)·봇 차단(`UserAgentFilter`) 필터가 돕니다(뒤의 둘은 관리자 영역 제외).
- 예약 작업(`config/SchedulingConfig`, `@Scheduled` 17개): 통계 반영, 오래된 기록 정리, 월별 파티션 만들기, 포인트 소멸. 서버마다 따로 돕니다.

## 패키지 기준
- 루트 패키지: `com.javaboard`
- 레이어별 패키지는 같은 기능 이름을 씁니다: `domain`·`repository`(엔티티·저장소), `dto`, `service`, `controller`(사이트·회원 화면), `controller/admin`(관리자 화면·API), `security`(로그인·권한·OTP·SNS·Turnstile), `config`(설정, `config/custom` 사용자 화면 폴더)
- 도메인 엔티티: `com.javaboard.domain.{analytics,app,attachment,attendance,audit,banner,board,common,editor,errorlog,logo,member,menu,message,minigame,notification,point,poll,popular,popup,presence,report,search,security,settings}`
  - 회원그룹(`UserGroup`, `UserGroupMember`)은 회원 기능이므로 `domain.member`(저장소는 `repository.member`)
  - `domain.security`에는 관리자 계정·역할·접근 정책(`AdminUser`, `AdminRole`, `AclPolicy`, `AccessBlock`)
- 상태·역할 값은 enum으로 저장(`@Enumerated(EnumType.STRING)`, 컬럼은 VARCHAR 그대로): `users.status` → `MemberStatus`, `admin_users.admin_role` → `AdminRole`. enum에 없는 값이 DB에 있으면 그 행을 읽을 때 오류가 나므로, 새 값은 enum에 먼저 추가
- 관리자 화면·API 컨트롤러: `com.javaboard.controller.admin.{account,acl,analytics,attachment,attendance,audit,banner,block,board,dashboard,editor,errorlog,login,logo,mail,member,menu,partition,point,policy,popular,popup,report,search,settings,wordfilter}` 기능별 패키지
  - 공통(`@AdminPage`, `AdminLayoutAdvice`, `AdminListPage`)은 `controller.admin`, 관리자 로그인 화면은 `controller.admin.login`
- 회원 앱 JSON API(`/api/v1/**`, 토큰 로그인): 컨트롤러 `com.javaboard.controller.app` 아래 기능 폴더(`member`, `board`, `message` 등), 토큰·버전·점검 필터와 앱 로그인 `com.javaboard.security.app`, 서비스 `service.app`(푸시 `service.app.push`), 엔티티 `domain.app`(FEATURES "회원 앱 API")
- 공개 화면 공통(`@SitePage`, `SiteLayoutAdvice`, 홈 `/`): `com.javaboard.controller.site`. 템플릿은 `layouts/`(default·narrow)와 `fragments/`(head·header·sidebar·footer·form)로 나눔
- 회원 로그인 화면(`/login`, `templates/login.html`, 사이트 레이아웃 사용): `controller.site.LoginPageController`
- 관리자 로그인 화면(`/admin/login`, `templates/admin/login.html`, 사이트 레이아웃·SNS 없음): `controller.admin.login.AdminLoginPageController`. 보안 체인은 위 "실행 구조"의 네 개이며 로그인 폼 설정은 `security.SignInForms`·`security.AccountKind`가 공통으로 만듦
- 회원 화면 컨트롤러(회원가입 `/register`, SNS 가입·연동 화면 `/register/social`·`/register/social/member`·`/login/social/link`, 마이페이지 `/my/**`): `com.javaboard.controller.member`. 서버 렌더링 폼 공통(`FormErrors`)은 `controller`
- 화면 자원: 관리자 `static/admin/*-ui`(로그인 필요), 공개·회원 화면 `static/site-ui`(누구나), 각각 Tailwind로 따로 빌드(`admin.css`, `site.css`)
- 권한(ACL): 판정 규칙·주체 값(`AclDecision`, `AclSubject`)은 `com.javaboard.security.acl`(회원 ACL·관리자 메뉴 공용, 의존 방향은 서비스 → 보안 한쪽). 회원 대상 권한은 `com.javaboard.service.acl` — 주체 종류마다 `service.acl.subject.AclSubjectSource` 빈(모든 방문자·모든 회원·그룹·회원, `@Order` 순서가 권한 표 행 순서), 메서드 보안 연결 `AclPermissionEvaluator`, 회원 완전 삭제·그룹 삭제(`MemberGroupDeletedEvent`) 때 규칙 정리 `AclSubjectCleaner`. 대상 종류마다 `AclResourceType` 구현 빈(종류 이름, 관리하는 관리자 메뉴, 줄 수 있는 권한, 존재 확인, 상위 대상)을 추가하면 `AclResourceTypes`에 연결. 판정은 `MemberAclService.hasPermission`·목록용 `allowedKeys`(상속 단계마다 규칙 쿼리 1번, 회원 주체는 요청당 1번 계산 `security.RequestMemo`, 메서드 보안 `@PreAuthorize("hasPermission(#id, 'BOARD', 'READ')")`은 `service.acl.AclPermissionEvaluator`가 연결), 규칙 계산은 `AclDecision`, 관리자 화면용 표 조회·저장은 `AclRuleService`(API `GET/PUT /api/admin/acl/{resourceType}/{resourceKey}`). 관리자 메뉴 권한은 `com.javaboard.security.menu` — 관리자 컨트롤러마다 `@AdminMenu(키, 라벨)`(메뉴 목록 `AdminMenuRegistry`), 요청 검사 `AdminMenuInterceptor`(GET·HEAD는 보기, 나머지는 관리), 판정·사이드바 숨김 `AdminMenuAccess`(관리자 규칙은 요청당 쿼리 1번), 관리자별 부여 `service.admin.AdminPermissionService`
- 서비스: `com.javaboard.service.{acl,admin,analytics,app,attachment,attendance,audit,auditlog,banner,block,board,common,editor,errorlog,logo,mail,market,marketing,member,message,minigame,notification,partition,point,policy,poll,popular,popup,post,posting,presence,qna,report,search,settings,storage,visitor,wordfilter}` 기능별 패키지(게시판: 그룹·게시판 관리 `BoardGroupAdminService`·`BoardAdminService`, ACL 대상 종류 `BoardGroupAclType`·`BoardAclType`, 이름·권한 목록 `BoardAcl`, 공개 화면용 게시판 열기·권한·메뉴 `BoardAccess`, 글 조회 `ArticleQueryService`·변경 `ArticleService`, 댓글 조회 `CommentQueryService`·변경 `CommentService`(하위 패키지 `service.board.comment`), 홈·메뉴 `BoardHomeService`·`HomeLayout`·`SiteMenu`(`service.board.home`), 그룹·전체 공지 `GlobalNotices`(`service.board.notice`); 글쓴이 이름은 `service.member.MemberDisplayNames`), 조회(`*QueryService`)와 변경 서비스를 나눔. 포인트처럼 다른 기능을 쓰는 게시판 스킨은 자기 패키지에 둠(`service.qna`, `service.market`). 글 보기 화면처럼 여러 기능(게시판·투표·추첨·첨부)을 모아 보이는 것은 그것들을 쓰기만 하는 패키지에 둠(`service.post`: 웹 `BoardReadController`와 앱 `AppArticleViewer`가 같이 씀). 감사 로그는 기록(`service.audit`, 모든 기능이 씀)과 관리자 화면 조회(`service.auditlog`)를 나눔. 서비스 패키지끼리 서로 import하지 않음(`ModuleBoundaryTest`, 고리는 몇 단계든). 새 파일은 처음부터 맞는 하위 패키지에 둠
- 세션 테이블(`SPRING_SESSION`, `SPRING_SESSION_ATTRIBUTES`): V1 마이그레이션이 만들고 Spring Session JDBC가 사용하며(쿠키 이름 `SESSION`, 30분 유휴 만료), 별도 JPA 엔티티를 두지 않음. 세션이 DB에 있으므로 재시작 후에도 로그인이 유지되고 여러 서버가 세션을 공유함

- 기능마다의 패키지·클래스는 `docs/features/`의 그 기능 파일("구성" 줄)에 있습니다(목차 `docs/FEATURES.md`).

## 모듈 연결 방식
- 다른 기능은 공개된 서비스 메서드로만 부르고, 내부 저장소를 직접 쓰지 않습니다.
- 한 기능의 변경에 다른 기능이 반응해야 하면 이벤트로 연결합니다(예: `ArticleSavedEvent`·`ArticleDeletingEvent`를 첨부·편집기·투표·인기글이 받음, `MessageSentEvent`·`CommentWrittenEvent`를 알림이 받음). 같은 트랜잭션이 필요하면 `@EventListener`, 커밋 뒤면 `@TransactionalEventListener`.
- 새 종류(SNS, ACL 대상, 스킨, 편집기 요소, 관리자 메뉴, 회원 완전 삭제 처리 등)는 인터페이스 구현 빈이나 애너테이션을 더하면 레지스트리가 모아 연결합니다(중앙 `if`/`switch` 없음).
- 회원 완전 삭제처럼 여러 모듈 데이터를 지우는 작업은 모듈마다 자기 정리 빈을 둡니다(`MemberDataCleanerCoverageTest`).
