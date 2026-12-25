# 페이지 언어와 네트워크

- 전체 페이지 템플릿은 설정 `site.language`(기본 `ko`, BCP 47 태그만 표준 표기로 저장, 60초 캐시이고 저장하면 바로 반영)를 `<html lang="ko" th:lang="${@siteLanguage.tag()}">`로 넣습니다(`TemplateLanguageTest`). 관리자 화면은 `admin/layout.html`이 넣습니다.
- 서버는 IPv4 전용입니다(`JavaboardApplication.main`이 기동 전에 `java.net.preferIPv4Stack=true`), 감사 로그 IP가 IPv4로 남습니다. 협의 없이 바꾸지 않습니다.
- 접속 IP는 서버가 받은 주소(`getRemoteAddr`)이고, 프록시가 보낸 `X-Forwarded-For`를 늘 읽습니다. `prod`가 아니면 모든 주소에서 받으므로 같은 컴퓨터(`127.0.0.0/8`)의 프록시만 믿습니다(`application.yml` 끝, 다른 컴퓨터면 `SERVER_TOMCAT_REMOTEIP_INTERNALPROXIES`). 운영 프로필은 내부망 프록시가 보낸 `X-Forwarded-For`만 믿어 실제 접속 주소를 씁니다(`forward-headers-strategy: native`). 운영 프로필은 `127.0.0.1`에서만 받고(`server.address`, nginx가 다른 컴퓨터면 `SERVER_ADDRESS`), `JAVABOARD_PROXY_SECRET`을 넣으면 nginx가 `X-Javaboard-Proxy`로 같은 값을 보낸 요청의 `X-Forwarded-*`만 믿습니다(`config/ProxySecret`, Spring Boot가 넣은 `RemoteIpValve` 자리에 들어가며, 값이 없거나 다르면 실제 접속 주소로 셈).
