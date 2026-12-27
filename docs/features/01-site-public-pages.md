# 사이트 저장소의 공개 주소 (Site public pages)

- 사이트 체인은 코어가 모르는 주소를 로그인한 회원에게만 엽니다(방문자는 로그인 화면으로 가고, 로그인하면 그 화면으로 돌아옴). 방문자에게 열 GET 주소는 `security/SitePublicPages` 빈(주소 패턴 목록; 코어 기능은 그 컨트롤러가 구현: 검색·최근 게시글·출석·미니 게임·약관·신고 정책·robots.txt·상태 확인·바닥글, 사이트 저장소는 빈으로; `/`로 시작, 아니면 기동 실패)으로 더하고, `SecurityConfig.securityFilterChain`이 코어 규칙 뒤·`anyRequest` 앞에 `permitAll`로 붙입니다(코어의 회원·쪽지·글쓰기 규칙이 먼저라 그 주소는 열 수 없음, POST 등은 그대로 로그인 필요). 빈이 없으면 아무 주소도 맞지 않습니다(`SitePublicPagesWebTest`).
