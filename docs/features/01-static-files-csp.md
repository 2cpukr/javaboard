# 정적 파일, CSP, 운영 프로필

- 로그인하지 않은 방문자의 공개 화면(홈, 게시판 목록·글, 사이트 검색, 약관 등 `/legal/*`)은 ETag(화면 MD5)와 `Cache-Control: private, no-cache`를 붙이고, `If-None-Match`가 같으면 304로 본문 없이 답합니다.
  - ETag는 약한 값(`W/"..."`): 강한 ETag가 붙은 응답은 Tomcat이 압축하지 않기 때문이고, 비교도 약한 비교(`VisitorPageEtags.matches`, `W/` 유무·목록·`*`)(`config/VisitorPageEtags`, 보안 필터 안쪽에서 돌아 로그인 여부를 알고, 보안 헤더가 쓰이기 전에 캐시 헤더를 정함).
  - 화면은 늘 새로 만들므로(조회수·권한 그대로) 줄어드는 것은 전송량뿐입니다.
  - 회원 화면은 `no-store` 그대로.
  - 그래서 화면에 요청마다 바뀌는 값을 넣지 않습니다: 바닥글의 현재 시각은 서버가 아니라 `site-ui/common.js`가 서비스 시간대(`data-zone`)로 채웁니다.
  - 압축은 `server.compression`(1KB 넘는 HTML·CSS·JS·JSON·SVG·XML·텍스트 gzip), brotli는 nginx에서(INSTALL 8.4).
- 정적 파일은 내용 해시 주소(`admin-<md5>.css`)로 1년 캐시: 사이트 파일(`/site-ui/**`)은 `public, immutable`(CDN도 보관, 새로 고침에도 다시 묻지 않음), 관리자 파일은 `private`.
  - 화면과 API 응답은 `no-store`.
  - 글의 사진(첨부 미리보기·썸네일 `/files/{id}/image`, 편집기 그림)은 `private, max-age` 30일(브라우저만, 볼 권한은 요청마다 확인하므로 CDN 안 됨, `FileResponses.shown`), 원본·다운로드는 기록하므로 `no-store`.
  - 그래서 꼭 Thymeleaf `th:src`/`th:href`로 참조합니다.
  - 주소 변환(`ResourceUrlEncodingFilter`)은 마지막 부분에 확장자가 있는 링크에만 합니다(`config/StaticAssetLinks`, Spring Boot 필터 대신): 글·게시판 링크마다 jar의 모든 정적 폴더에서 같은 이름의 파일을 찾고 없는 결과는 기억하지 않아, 부하 테스트에서 서버 CPU의 3분의 2를 썼습니다(바꾼 뒤 같은 부하에서 초당 46 → 77요청).
  - `GET /admin/*-ui/**`는 로그인만 확인(요청마다 관리자 확인 없음), `GET /site-ui/**`는 누구나.
  - 이 파일들과 공개 이미지(배너·팝업·레벨·사이트 아이콘)는 로그인한 브라우저가 요청해도 세션·계정 확인 쿼리를 하지 않습니다(`SessionAccountGuard`).
- 엄격한 CSP(`script-src 'self'; style-src 'self'`, 편집기·댓글 동영상용 `frame-src 'self' https://www.youtube-nocookie.com https://www.tiktok.com https://www.instagram.com`): 인라인 `<script>`·`<style>`, `style=""`·`on*=""`, 외부 CDN 없음. 예외는 `/challenge`(Turnstile)만 `https://challenges.cloudflare.com` 허용(`PageContentSecurityPolicy.allowTurnstile`), 애드센스 배너가 게시 중일 때 공개 화면(`@AnalyticsPage`, 아래 "배너"), 구글 애널리틱스를 켠 사이트 화면(아래 "사이트 머리"). `TemplateContentSecurityPolicyTest`가 템플릿과 관리자 스크립트를 검사합니다.
- CSS: 관리자는 Tailwind 클래스를 `static/admin/common-ui/admin.css`로(소스: 관리자 템플릿·스크립트·`*Badges.java`), 사이트는 `static/site-ui/site.css`로(소스: 관리자 외 템플릿·`static/site-ui` 스크립트, `tailwind.site.config.js`) 빌드합니다. 사이트 CSS는 `hidden` 속성이 display 클래스를 이기게 하지만, 관리자 화면에서 숨기는 요소에는 display 클래스를 붙이지 않습니다. 클래스를 더하거나 바꾸면 `scripts/build-admin-css.sh`(둘 다 빌드)로 만들고 CSS를 함께 커밋합니다.
- 운영: `SPRING_PROFILES_ACTIVE=prod`(`application-prod.yml`): Secure 세션 쿠키, 내부 프록시의 forwarded 헤더.
- 입력 폼(로그인 화면 제외)의 필수 항목은 라벨 옆 작은 빨간 `*`(화면 낭독기에는 "필수")와 폼 아래 "* 표시는 필수 입력 항목입니다."(모든 화면에서 저장 버튼 줄 왼쪽, 폭 가득한 버튼은 그 바로 위, 회원가입 화면만 폼 위 제목 줄, PC에서는 입력칸 왼쪽 선에 맞춤)로 표시합니다. 한눈에 보여야 하는 쪽지 쓰기와 글쓰기 화면에는 `*`만 있고 그 설명은 없습니다(사용자 결정 2026-12-26). 선택 항목은 표시 없음. 도움말은 입력칸 바로 아래, 오류는 그 아래. 회원가입 화면은 PC에서 한 줄에 하나씩 라벨, 입력칸, 도움말 순서로 옆에 놓습니다(폼에 `form-rows`).
- 아직 없는 기능은 링크 없이 "준비 중"으로 표시합니다(깨진 링크를 두지 않음).
