# 페이지 언어와 네트워크

- 전체 페이지 템플릿은 설정 `site.language`(기본 `ko`, BCP 47 태그만 표준 표기로 저장, 60초 캐시이고 저장하면 바로 반영)를 `<html lang="ko" th:lang="${@siteLanguage.tag()}">`로 넣습니다(`TemplateLanguageTest`). 관리자 화면은 `admin/layout.html`이 넣습니다.
- 서버는 IPv4 전용입니다(`JavaboardApplication.main`이 기동 전에 `java.net.preferIPv4Stack=true`), 감사 로그 IP가 IPv4로 남습니다. 협의 없이 바꾸지 않습니다.
- 접속 IP는 서버가 받은 주소(`getRemoteAddr`) 그대로입니다. 운영 프로필은 내부망 프록시가 보낸 `X-Forwarded-For`만 믿어 실제 접속 주소를 씁니다(`forward-headers-strategy: native`).
