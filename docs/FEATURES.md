# javaboard 기능 상세 (목차)

기능마다 정책(어떻게 동작해야 하는지)과 구현(테이블·주소·클래스)을 `docs/features/`의 파일 하나에 적습니다. 이 목차에서 그 기능 파일만 찾아 읽고, 기능이 바뀌면 같은 작업에서 그 파일을 고칩니다. 새 기능은 새 파일을 만들고 이 목차에 한 줄 더합니다(파일 이름은 `절 번호-영어 이름.md`). 괄호 안 영어 이름은 코드 주석과 다른 문서가 `FEATURES "이름"`으로 가리키는 이름입니다.

- 패키지와 모듈 연결은 `docs/ARCHITECTURE.md`, 테이블은 `docs/DB_DESIGN.md`, 마이그레이션 이력은 `docs/DB_MIGRATIONS.md`, 재사용할 공통 코드는 `docs/COMMON_CODE.md`.
- 표기: "감사"는 감사 로그 기록, "메뉴"는 관리자 메뉴 권한 키, "설정"은 사이트 설정(`site_settings`) 키, 속성(`javaboard.*`)은 `application.yml` 값.

## 1. 공통 규칙 (Cross-cutting)

규칙 자체는 `AGENTS.md`에 있고, 여기는 그 뒤의 자세한 내용입니다.

- [사이트 스로틀링 (Web request limits)](features/01-web-request-limits.md)
- [트래픽이 몰릴 때 (Busy times)](features/01-busy-times.md)
- [이용 제한: 가입 중단, 읽기 전용, 회원 로그인 막기 (Site restrictions)](features/01-site-restrictions.md)
- [예약 작업 스레드 (Scheduler threads)](features/01-scheduler-threads.md)
- [로그인 화면 (Sign-in pages)](features/01-sign-in-pages.md)
- [관리자 주소 보호 (Admin access)](features/01-admin-access.md)
- [사이트 저장소의 공개 주소 (Site public pages)](features/01-site-public-pages.md)
- [DB 설정 확인 (Database settings)](features/01-database-settings.md)
- [정적 파일, CSP, 운영 프로필](features/01-static-files-csp.md)
- [빠른 첫 반응 (Prefetch, Warm-up, Start-up cache, Prepared beans)](features/01-first-response.md)
- [시각 (Time zone)](features/01-time-zone.md)
- [페이지 언어와 네트워크](features/01-language-network.md)
- [감사 로그 (Audit Logging)](features/01-audit-logging.md)
- [로그 보관 기간 (Log retention)](features/01-log-retention.md)
- [스로틀링 기록 (Rate limit logs)](features/01-rate-limit-logs.md)
- [오류 기록 (Error records)](features/01-error-records.md)
- [모듈이 따로 남기는 기록 (Module logs)](features/01-module-logs.md)
- [느린 쿼리 기록 (Slow query records)](features/01-slow-query-records.md)
- [메일 요청 기록 (Mail request records)](features/01-mail-request-records.md)

## 2. 회원

- [계정과 가입 (Sign-up)](features/02-sign-up.md)
- [가입 동의와 약관 문서 (Sign-up consent, Policy pages)](features/02-sign-up-consent.md)
- [SNS 로그인 (SNS sign-in)](features/02-sns-sign-in.md)
- [아이디·비밀번호 찾기 (Account recovery)](features/02-account-recovery.md)
- [메일 설정 (Mail settings)](features/02-mail-settings.md)
- [가입 이메일 인증 (Email verification)](features/02-email-verification.md)
- [로그인 시도 제한과 세션 (Sign-in attempt limits)](features/02-sign-in-attempt-limits.md)
- [옮겨 온 비밀번호 (Migrated passwords)](features/02-migrated-passwords.md)
- [관리자 OTP (Administrator OTP)](features/02-administrator-otp.md)
- [사이트 화면 (Site pages)](features/02-site-pages.md)
- [휴대폰 화면 (Phone pages)](features/02-phone-pages.md)
- [내 정보와 탈퇴](features/02-my-account.md)
- [회원 공개 ID와 회원 메뉴 (Member public ids)](features/02-member-public-ids.md)
- [회원 프로필 (Member bio)](features/02-member-bio.md)
- [닉네임 아이콘 (Member icon)](features/02-member-icon.md)
- [회원 레벨 (Member levels)](features/02-member-levels.md)
- [회원그룹과 회원 관리 (Member management)](features/02-member-management.md)
- [오래 안 온 회원 정리 (Idle members)](features/02-idle-members.md)
- [내 글·내 댓글 (My posts)](features/02-my-posts.md)
- [내 글 모음 (Post collection)](features/02-post-collection.md)
- [모음 (Site collection)](features/02-site-collection.md)
- [스크랩 (Scraps)](features/02-scraps.md)

## 3. 권한(ACL)과 관리자 메뉴 (Permissions (ACL), Admin menus)

- [규칙과 판정 (ACL)](features/03-acl.md)
- [회원 대상 권한](features/03-member-permissions.md)
- [권한 관리 화면 (Permission overview)](features/03-permission-overview.md)
- [관리자 메뉴 권한 (Admin menus)](features/03-admin-menus.md)

## 4. 사이트 기능

- [배너 (Banners)](features/04-banners.md)
- [배너 관리 화면 (Banner admin screens)](features/04-banner-admin.md)
- [배너 노출·클릭 세기와 통계 (Banner statistics)](features/04-banner-statistics.md)
- [애드센스와 광고 차단기 (AdSense and ad blockers)](features/04-banner-adsense.md)
- [사이트 머리와 구글 애널리틱스 코드 (Site head)](features/04-site-head.md)
- [팝업 (Popup notices)](features/04-popup-notices.md)
- [기간마다 바뀌는 로고 (Site logos)](features/04-site-logos.md)
- [명절 장식 (Site decorations)](features/04-site-decorations.md)
- [쪽지 (Messages)](features/04-messages.md)
- [회원 차단 (Member blocks)](features/04-member-blocks.md)
- [알림 (Notifications)](features/04-notifications.md)
- [마케팅·공지 발송 (Marketing mailings)](features/04-marketing-mailings.md)
- [안 읽은 수 카운터 (Unread counts)](features/04-unread-counts.md)
- [금지어 (Banned words)](features/04-banned-words.md)
- [현재 접속자 (Current visitors)](features/04-current-visitors.md)
- [일별 방문자 (Daily visitors)](features/04-daily-visitors.md)
- [앱 통계 (App statistics)](features/04-app-traffic.md)
- [구글 애널리틱스 화면 (Google Analytics)](features/04-google-analytics.md)
- [검색어 통계 (Search statistics)](features/04-search-statistics.md)
- [IP 차단 (IP blocks)](features/04-ip-blocks.md)
- [공격 시도 (Attack logs)](features/04-attack-logs.md)
- [이메일 도메인 차단 (Email domain blocks)](features/04-email-domain-blocks.md)
- [봇 차단 (Bot block)](features/04-bot-block.md)
- [사이트맵 (Sitemap)](features/04-sitemap.md)
- [Cloudflare Turnstile (사람 확인)](features/04-turnstile.md)
- [User-Agent 통계 (User-Agent statistics)](features/04-user-agent-statistics.md)

## 5. 게시판 (Boards)

- [게시판과 그룹 (Boards)](features/05-boards.md)
- [게시판 권한 (Board permissions)](features/05-board-permissions.md)
- [목록 검색과 사이트 검색 (List searches, Search)](features/05-list-searches.md)
- [글 (Posts)](features/05-posts.md)
- [글쓰기 화면과 글자 수 (Post writing)](features/05-post-writing.md)
- [조회수, 글 읽기 쿼리, 목록 글 수와 캐시 (Post views and speed)](features/05-post-views.md)
- [글 공유와 링크 미리보기 (Post sharing)](features/05-post-sharing.md)
- [추천·비추천 (Votes)](features/05-votes.md)
- [글 속 링크: 핵심 주소만 저장, AI 요약 (Links in posts)](features/05-link-summaries.md)
- [오늘의 링크: 글에 올라온 링크 모아 보기 (Links of the day)](features/05-today-links.md)
- [최근 게시글과 읽은 글 (Recent posts, Read posts)](features/05-recent-and-read-posts.md)
- [등록하지 못한 글 (Unsent posts)](features/05-unsent-posts.md)
- [게시판 카테고리 (Categories)](features/05-categories.md)
- [사진 글만 보기 (Photo posts)](features/05-photo-posts.md)
- [공지 (Notices)](features/05-notices.md)
- [비밀글 (Secret posts)](features/05-secret-posts.md)
- [복사·이동 (Copy and move)](features/05-copy-and-move.md)
- [인기글 (Popular posts)](features/05-popular-posts.md)
- [신고 (Reports)](features/05-reports.md)
- [AI로 광고 글 찾기 (Ad check)](features/05-ad-check.md)
- [AI 답 보기 (AI answers)](features/05-ai-answers.md)
- [투표 (Polls)](features/05-polls.md)
- [추첨 (Giveaways)](features/05-giveaways.md)
- [첨부 파일 (Attachments)](features/05-attachments.md)
- [사진 정보 지우기 (Photo metadata)](features/05-photo-metadata.md)
- [첨부 고르기와 올리기 (Attachment form)](features/05-attachment-form.md)
- [웹편집기 (Web editor)](features/05-web-editor.md)
- [웹편집기의 사진 (Editor pictures)](features/05-editor-pictures.md)
- [댓글 (Comments)](features/05-comments.md)
- [댓글 칸과 댓글 모양 (Comment screen)](features/05-comment-screen.md)
- [댓글 사진·동영상 (Comment photos and videos)](features/05-comment-media.md)
- [게시판 스킨 (Skins)](features/05-skins.md)
- [스킨 여분 칸 (Skin fields)](features/05-skin-fields.md)
- [스킨 설정 (Skin settings)](features/05-skin-settings.md)
- [Q&A 게시판 (Q&A boards)](features/05-qna-boards.md)
- [1:1 문의 게시판 (1:1 문의 boards)](features/05-inquiry-boards.md)
- [상담 문의 게시판 (상담 문의 boards)](features/05-consultation-boards.md)
- [중고장터 게시판 (중고장터 boards)](features/05-market-boards.md)
- [구인 게시판 (구인 boards)](features/05-job-boards.md)
- [한줄 게시판 (한줄 boards)](features/05-oneline-boards.md)
- [글쓰기 양식과 안내문 (Write templates and post notices)](features/05-write-templates-and-post-notices.md)
- [최신글 스킨 (Latest-post skins)](features/05-latest-post-skins.md)

## 6. 작성 제한 (Writing limits)

- [작성 제한 (Writing limits)](features/06-writing-limits.md)

## 7. 포인트와 출석, 미니 게임

- [포인트 (Points)](features/07-points.md)
- [출석체크 (Attendance)](features/07-attendance.md)
- [회원순위 (Member rankings)](features/07-member-rankings.md)
- [미니 게임 (Mini games)](features/07-mini-games.md)
- [A vs B (Daily vote)](features/07-daily-vote.md)

## 8. DB 파티션 (Database partitions)

- [DB 파티션 (Database partitions)](features/08-database-partitions.md)
- [DB 테이블 (Database tables)](features/08-database-tables.md)
- [시스템 상태 (System status)](features/08-system-status.md)

## 9. 사용자 화면 폴더 (Custom screens)

- [사용자 화면 폴더 (Custom screens)](features/09-custom-screens.md)

## 10. 사이트 설정 (Site settings screen)

- [사이트 설정 (Site settings screen)](features/10-site-settings-screen.md)

## 11. 회원 앱 API (Member app API)

- [회원 앱 API: 공통 규칙 (Member app API)](features/11-member-app-api.md)
- [앱 로그인, 가입, 내 정보 (App accounts)](features/11-app-accounts.md)
- [앱 글, 댓글, 스킨 동작 (App posts)](features/11-app-posts.md)
- [앱 쪽지, 알림, 푸시 (App messages and push)](features/11-app-messages.md)
- [앱 첫 화면, 검색, 출석, 내 활동 (App site pages)](features/11-app-site-pages.md)

## 12. AI 연결 (MCP connector)

- [AI 연결 (MCP connector)](features/12-mcp-connector.md)
