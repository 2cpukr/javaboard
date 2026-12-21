# 빠른 첫 반응 (Prefetch, Warm-up, Start-up cache)

글을 누르기 전, 서버를 켠 직후, 업데이트 직후에 기다리는 시간을 줄이는 세 가지입니다.

## 글 미리 받기
- 사이트 설정 `site.prefetch_posts`(그룹 "화면 구성", 기본 켬, `controller/site/PrefetchRules`). 켜져 있으면 모든 사이트 화면(`@SitePage`)이 `Speculation-Rules` 헤더로 규칙 파일을 알리고(`PrefetchAdvice`), 브라우저가 글 링크(`/boards/<코드>/<번호>`)를 미리 받습니다. 크롬·엣지만 하고 다른 브라우저는 헤더를 무시합니다. 인라인 스크립트를 막는 CSP 때문에 규칙은 화면 안이 아니라 파일에 둡니다.
- 규칙 파일은 두 가지(누구나, 하루 캐시): PC `/prefetch-rules/pointer.json`은 링크에 마우스를 0.2초 올리면(`moderate`), 휴대폰 `/prefetch-rules/touch.json`은 링크를 누르는 순간(`conservative`). 휴대폰의 `moderate`는 화면에 보이는 글을 모두 받아 데이터를 쓰므로 나눴습니다. 글쓰기 링크는 빠지고, 다른 링크를 빼려면 `data-no-prefetch`를 붙입니다.
- 미리 받는 요청(`Sec-Purpose: prefetch`, `PrefetchRequest`)은 아무것도 바꾸지 않습니다.
  - 조회수를 세지 않습니다. 대신 화면의 `board.js`에 `data-seen` 주소가 붙고, 화면이 실제로 보이면 스크립트가 `POST /boards/{code}/{id}/seen`(204, `sendBeacon`, CSRF 토큰 없음)으로 알려 그때 평소 규칙(하루 한 번, 로봇·글쓴이 제외)대로 셉니다. 이 주소도 글을 볼 권한을 확인하고, 쓰기 요청 한도에는 세지 않습니다.
  - 읽을 때 포인트가 오가는 게시판은 미리 주지 않습니다(503, 본문 없음; 브라우저가 버리고 누를 때 다시 요청). 글을 열 때 무언가 바꾸는 모듈(`ArticleOpeningEvent`를 받아)은 `service/board/OpeningCharge` 빈으로 어느 게시판인지 알립니다(`PostReader.fetchableAhead`).
  - 볼 수 없는 글(403·404)도 503으로 답해, 링크에 마우스를 올린 것만으로 없는 주소 한도에 걸리지 않습니다. 누르면 이유를 보이는 화면이 나옵니다.
- 미리 받은 요청도 사이트 요청 한도(`web.rate_limits`)에는 셉니다.
- 효과(왕복 80ms를 흉내 낸 크롬, 글 15만 개): 누른 뒤 글이 보일 때까지 약 170ms에서 약 60ms로.

## 켜진 직후 예열
- `config/WarmUp`: 서버가 켜지면 뒤에서 스스로 첫 화면, 로그인, 첫 화면에 링크된 게시판 3개와 그 글을 6개씩 한 번 엽니다(약 3초, 그동안에도 방문자 요청은 받음). 화면을 처음 열 때 드는 준비를 방문자 대신 합니다.
- User-Agent `javaboard-warm-up-bot`은 로봇이라 방문자·조회수·배너에 세지 않습니다. User-Agent 통계에는 켤 때마다 20여 번 보입니다.
- 실패하면 로그 한 줄만 남기고 그만둡니다. 끄기: `javaboard.warm-up.enabled=false`. 포트를 정하지 않은 실행(테스트, `--create-admin`)에서는 하지 않습니다.
- 효과: 켠 직후 첫 화면 0.78초에서 0.07초로, 첫 목록 0.25초에서 0.05초로.

## 기동 캐시 미리 만들기
- `deploy/javaboard-start.sh --prepare <새 jar>`: 사이트가 켜져 있는 동안 새 jar의 Java AOT 캐시를 `app.next/`에 만들고, 새 jar의 첫 기동이 그것을 씁니다(INSTALL 10.1). 빈 메모리 DB로 포트를 열기 직전까지만 켜 보므로 운영 DB·파일은 건드리지 않습니다.
- 효과: 업데이트 뒤 첫 기동 26초에서 11초로(만드는 데 약 40초). 실패하면 `app.next/`를 남기지 않고, 업데이트는 예전처럼 됩니다.
- 테스트: `StartScriptTest`, `PostPrefetchTest`, `PostPrefetchBrowserTest`, `WarmUpTest`.
