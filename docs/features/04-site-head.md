# 사이트 머리와 구글 애널리틱스 코드 (Site head)

- 사이트 머리(`controller/site/SiteHeadAdvice`, `@SitePage` 화면만, 사용자 요청 2026-12-19): `site.description`(`GeneralSiteSettings`, 300자까지, 비우면 없음)을 `<meta name="description">`으로(글 화면은 글의 미리보기 설명을 쓰므로 넣지 않음).
- 검색엔진 소유 확인(사용자 요청 2026-12-28): 설정 `seo.naver_verification`(네이버 서치어드바이저), `seo.google_verification`(구글 서치 콘솔). 받은 태그를 통째로 붙여도 코드만 골라 저장하고(`service/settings/SiteOwnership`), 태그는 사이트가 첫 화면(`/`)의 머리에만 씀. 그 검색엔진의 태그가 아니거나 코드 모양이 아니면 저장하지 않음.
  - 구글 애널리틱스 `analytics.script`(`service/analytics/SiteAnalytics`): 구글 코드를 그대로 붙이거나 측정 ID만 넣으면 `G-…` ID만 저장(없으면 저장 거부), 머리에 구글 `gtag.js`(async)와 인라인 부분을 옮긴 `site-ui/analytics.js`(`data-id`)를 넣고, 그 화면의 CSP에 `https://*.googletagmanager.com`(script)·`*.google-analytics.com`·`*.analytics.google.com`(connect·img)을 더합니다(`PageContentSecurityPolicy.allowAnalytics`, 인라인 스크립트는 여전히 막음).
  - 공개 화면에만(설계 검토 04 S10, 사용자 결정 2026-12-20): 핸들러나 컨트롤러에 `@AnalyticsPage`(`controller/site/AnalyticsPage`)가 붙은 화면 — 첫 화면, 게시판 목록·글 보기, 약관·방침·포인트 정책·신고 정책 — 에만 넣고, 로그인·가입·찾기·재설정·인증, 마이페이지·쪽지·알림·스크랩, 검색, 입력 화면, 오류 화면, 관리자 화면·`/challenge`에는 넣지 않습니다(`SiteHeadTest`).
  - `analytics.js`는 `page_location`·`page_referrer`에서 `?`·`#` 뒤를 빼고 보냅니다(검색어·링크 토큰이 Google로 가지 않게).
  - 글 제목은 설정 `analytics.public_titles`(비회원이 읽는 게시판, 기본 켬)·`analytics.member_titles`(비회원이 못 읽는 게시판 `access.permissions(null, board).read()` 거짓, 기본 끔)이 꺼져 있거나 비밀글이면 보내지 않고 게시판 이름을 `page_title`로 보냅니다(`BoardReadController`의 `analyticsBoard`·`analyticsPost` → `SiteAnalytics.sendsTitle` → `analytics.js`의 `data-title`; 사용자 결정 2026-12-20).
  - 사이트 저장소는 자기 공개 화면에 같은 애너테이션을 붙입니다.
  - 앱(사용자 결정 2026-12-28): 설정 `analytics.app_enabled`(기본 끔, `SiteAnalytics.app()`)를 `/api/v1/app`의 `analytics`로, 글마다 보낼 이름을 글 보기의 `analyticsTitle`로 알립니다(`service/app/AppAnalytics`: 제목은 웹과 같은 두 설정, 비밀글과 `ListScope.OWN` 게시판은 null = 보내지 않음). 회원 전용 게시판의 목록·글도 셉니다(웹과 같음). 구글로는 앱이 바로 보내고 서버는 거치지 않습니다(`AppAnalyticsSecurityTest`).
