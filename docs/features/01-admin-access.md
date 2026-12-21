# 관리자 주소 보호 (Admin access)

- `security/admin`. 서버 설정(환경변수, 기동 때 한 번 읽음, 틀린 값이면 기동 실패)이라 관리자 화면에서 바꿀 수 없습니다(`AdminAccess`).
  - `JAVABOARD_ADMIN_PATH`(`javaboard.security.admin.path`, 영문·숫자·`-`·`_` 8~64자, `admin`·`api` 불가): 관리자 영역이 `/<값>/admin/**`, `/<값>/api/admin/**`에서만 열리고, 원래 `/admin/**`·`/api/admin/**`는 404.
  - `JAVABOARD_ADMIN_ALLOWED_IPS`(`...allowed-ips`, IPv4 주소·대역 쉼표 구분, `IpRange` 재사용): 목록 밖 `getRemoteAddr()`는 관리자 영역에서 404. 비우면 모든 주소.
- 관리자 API는 공개하지 않습니다(사용자 결정 2026-12-15): `/api/admin/**`는 관리자 화면 스크립트 전용으로 폼 로그인(+OTP) 세션과 CSRF 토큰만 받고, `/admin/**`·`/api/**` 체인에 HTTP Basic이 없으며 401에 `WWW-Authenticate`도 보내지 않습니다. Swagger·OpenAPI 문서(springdoc)도 없습니다(애너테이션 `swagger-annotations`만 설명으로 남김). 테스트는 `WebIntegrationTest.request(path, 아이디, 비밀번호)`가 그 경로들에서 로그인 폼으로 세션을 얻어 붙입니다(사이트 화면도 2026-12-19부터 같음: 어느 체인에도 HTTP Basic이 없고, 화면이 아닌 요청의 401에 `WWW-Authenticate`를 보내지 않음).
- `AdminGateFilter`(Spring Security와 `IpBlockFilter`보다 앞, `DEFAULT_FILTER_ORDER - 20`): 디코딩·정규화된 경로(`getServletPath`+`getPathInfo`)로 판단해 `/%61dmin`, `/x/../admin`으로 돌아가지 못합니다. 비밀 경로로 온 요청은 `AdminPathRequest`가 `/admin/...`으로 보이게 해서 보안 체인·컨트롤러·로그인 후 되돌아가기가 원래 주소 그대로 동작합니다. 404는 `sendError`(사이트 오류 화면, 관리자 영역이 있다는 표시 없음).
- 주소 쓰기: 템플릿 링크 `@{/admin/...}`는 `AdminLinkBuilder`(Thymeleaf 링크 빌더; Spring Security가 `encodeURL`을 끄고 내용 해시 주소 변환이 그 뒤를 부르지 않기 때문), 리다이렉트·`Location` 헤더는 `AdminLinks`(응답 래퍼)가 비밀 경로를 붙입니다. 관리자 스크립트의 상대 주소 `../api/admin/...`은 그대로 비밀 경로 아래로 갑니다. 사이트 헤더의 "관리자 포털" 링크도 비밀 경로(관리자에게만 보임). 감사 로그·보안 체인은 원래 주소(`/admin/...`)를 봅니다.
