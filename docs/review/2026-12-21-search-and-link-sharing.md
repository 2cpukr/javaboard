# 검색 노출과 외부 링크 공유 (설계 검토 21)

- 상태: 구현 완료([#361](https://github.com/2cpukr/javaboard/pull/361), 2cpu-custom [#51](https://github.com/2cpukr/2cpu-custom/pull/51))
- 기준 코드: javaboard [`f5c46596`](https://github.com/2cpukr/javaboard/tree/f5c46596), 2cpu-custom [`5cb7d63a`](https://github.com/2cpukr/2cpu-custom/tree/5cb7d63a)
- 목표: 공개 게시판의 글은 검색엔진에 정확하게 나오고, 비밀글·회원 전용 글·개인정보는 나오지 않게 한다. 검색 노출을 늘리려고 접근 권한이나 개인정보 보호 정책을 약하게 하지 않는다.
- 앞선 점검: 2026-12-20 SEO 점검. 그때 정한 것은 아래에서 "결정됨"으로만 적고 다시 제안하지 않는다.

## 기준으로 삼은 공식 문서

- Google 검색 센터: [표준 URL 지정(canonical)](https://developers.google.com/search/docs/crawling-indexing/consolidate-duplicate-urls), [페이지 나누기와 점진적 로딩](https://developers.google.com/search/docs/specialty/ecommerce/pagination-and-incremental-page-loading), [robots.txt 소개](https://developers.google.com/search/docs/crawling-indexing/robots/intro), [noindex로 색인 막기](https://developers.google.com/search/docs/crawling-indexing/block-indexing), [robots 메타 태그와 X-Robots-Tag](https://developers.google.com/search/docs/crawling-indexing/robots-meta-tag), [HTTP 상태 코드와 Google 검색](https://developers.google.com/search/docs/crawling-indexing/http-network-errors), [리디렉션과 Google 검색](https://developers.google.com/search/docs/crawling-indexing/301-redirects), [Google이 지원하는 meta 태그](https://developers.google.com/search/docs/crawling-indexing/special-tags), [크롤링 속도 줄이기](https://developers.google.com/search/docs/crawling-indexing/reduce-crawl-rate), [구인 공고 만료 처리](https://developers.google.com/search/docs/appearance/structured-data/job-posting).
- 네이버 서치어드바이저: [웹마스터 가이드](https://searchadvisor.naver.com/guide) (검색 최적화 기본, 사이트 소유 확인, robots.txt, 표준 URL, 오픈 그래프, 리디렉션). 이 검토 환경에서는 네이버 문서가 열리지 않아 원문을 다시 대조하지 못했다. 아래 네이버 내용은 서치어드바이저 가이드의 널리 알려진 권장(제목·설명·오픈 그래프·canonical 사용, 사이트 소유 확인은 HTML 파일이나 meta 태그, 옮긴 주소는 301)이며, 결정 전에 메인테이너가 원문을 한 번 확인하기를 권한다.
- 오픈 그래프: [ogp.me](https://ogp.me/). 카카오톡·페이스북 등 미리보기 봇이 읽는다(Google 검색 순위와는 관계없음).

## 이미 결정된 것 (다시 제안하지 않음)

| 항목 | 결정 |
|---|---|
| sitemap.xml | 만들지 않음(글이 많으면 부하, 파일 방식도 거절). 2026-12-28에 바꿈: 비회원이 볼 수 있는 글만, 부하가 작게 만듦([사이트맵](../features/04-sitemap.md)) |
| 첫 화면·목록의 링크 미리보기(OG) | 만들지 않음(트래픽 낭비). 글 화면만 OG가 있다 |
| 구조화 데이터(JSON-LD) | 넣지 않음 |
| 검색 결과 | `/search`·목록 `?q=`에 noindex, robots.txt 기본값에 `/search`·`/boards/*q=` 막기(PR 312) |
| 404 한도 | 그대로(1분 20번 넘으면 5분 막음), 검색엔진도 같음 |
| 검색 로봇 확인 | 역방향 DNS 확인 안 함(User-Agent만 봄) |
| 다국어 | 하지 않음(문구 파일·번역 버튼 모두) |
| 탈퇴 회원의 글·댓글 | 글·댓글과 닉네임은 남김, 30일 뒤 회원정보 자동 삭제, 완전 삭제는 "삭제된 회원$xxxx" 하나로 |

## 지금 잘 되어 있는 것 (코드 근거)

- **글 화면 제목과 설명**: `<title>`은 "글 제목 - 게시판 | 사이트"([view.html](https://github.com/2cpukr/javaboard/blob/f5c46596/src/main/resources/templates/board/view.html#L5)), 설명은 본문 앞 120자([PostShares](https://github.com/2cpukr/javaboard/blob/f5c46596/src/main/java/com/javaboard/service/board/share/PostShares.java#L54-L69)). 다른 화면은 사이트 설명(`site.description`, 기본 "커뮤니티 게시판").
- **canonical**: 글 화면은 쿼리 없는 `/boards/{code}/{id}`([share.html](https://github.com/2cpukr/javaboard/blob/f5c46596/src/main/resources/templates/fragments/share.html#L15)). 목록에서 들어온 `?page=`, 댓글 쪽 `?cpage=`, `?comment=` 주소는 모두 이 주소로 모인다. 다른 게시판 코드로 같은 글 번호를 열면 404(`findOnBoard`)라 게시판 사이 중복 주소가 없다.
- **비밀글·회원 전용 글**: 방문자에게 403(색인에서 빠짐). 링크 미리보기는 비밀글이면 제목 "비밀글입니다"만, 방문자가 못 읽는 게시판이면 제목만(본문·사진 없음). 차단한 회원의 글은 설명을 뺀다.
- **목록 쪽 나누기**: 쪽마다 고유 주소(`?page=n`)와 `<a href>` 링크, 1쪽에 canonical을 몰지 않음. Google 권장과 같다.
- **옮긴 글**: 옛 주소로 열면 새 주소로 301([BoardErrorAdvice](https://github.com/2cpukr/javaboard/blob/f5c46596/src/main/java/com/javaboard/controller/board/BoardErrorAdvice.java#L38-L52)). 지운 글은 404.
- **옛 2cpu.co.kr 주소**: `/bbs/board.php?bo_table=..&wr_id=..`를 옮긴 글(댓글은 그 글의 댓글 자리)로 301([LegacyUrls](https://github.com/2cpukr/2cpu-custom/blob/5cb7d63a/src/main/java/com/javaboard/sites/twocpu/legacy/LegacyUrls.java)).
- **본문 링크**: 회원이 쓴 링크는 `rel="nofollow ugc"`.
- **회원 정보**: 회원 프로필·쪽지·마이페이지·순위는 로그인해야 열려 검색엔진이 볼 수 없다. robots.txt 기본값도 `/my/`·`/messages/`·`/notifications/`·`/admin/`·`/api/`를 막는다. 인증·재설정·관리자 로그인 화면은 noindex.
- **로봇 부하**: 방문자 화면 5초 캐시와 같은 화면 동시 요청 묶기(VisitorCache), 깊은 쪽 목록 색인, 요청 한도 초과는 429와 `Retry-After`(Google·네이버가 수집 속도를 줄이는 신호), 로봇은 조회수·방문자 수·배너 노출에 안 셈.
- **사진**: 다른 사이트에 사진을 거는 것은 막지만(HotlinkFilter) 검색·미리보기 봇이 직접 받는 것은 막지 않는다. 사진의 카메라 정보는 지운다.

## 검토 항목

표기: **코어 기본** = javaboard가 모든 사이트에 기본으로 할 것, **운영자 선택** = 관리자 설정·ACL·nginx·사이트 저장소에서 사이트마다 정할 것.

### R01 페이지 제목과 설명 — 대체로 좋음, 작은 것 1개
- 목록 2쪽 이후도 `<title>`이 1쪽과 같다("게시판 | 사이트"). Google은 쪽마다 고유 제목을 권한다.
- **코어 기본(낮음)**: 2쪽부터 "게시판 - 2쪽 | 사이트". 화면에 보이는 글자는 바뀌지 않는다(탭 제목만).
- **운영자 선택**: 사이트 설명(`site.description`, 기본 "커뮤니티 게시판")은 사이트에 맞게 바꾸도록 설치 문서에 한 줄.

### R02 canonical URL — 호스트가 요청을 따라감 (중간)
- canonical·`og:url`·`og:image`의 앞부분을 요청의 Host로 만든다([PostShares#L55](https://github.com/2cpukr/javaboard/blob/f5c46596/src/main/java/com/javaboard/service/board/share/PostShares.java#L55)). INSTALL의 nginx 예는 `server_name example.com` 하나이고 443 서버가 하나뿐이면 `www.`·IP·다른 도메인으로 온 요청도 받아 그 호스트를 canonical로 내보낸다. 그러면 같은 글이 두 호스트로 색인될 수 있다. (방문자 캐시는 HTML이 아니라 데이터를 담으므로 Host로 남의 화면을 오염시키는 문제는 없다.)
- **코어 기본**: 사이트 주소가 설정되어 있으면(이미 있는 `mail.site_url`, MCP 주소도 이것을 씀) canonical·`og:url`·`og:image`를 그 주소로 만든다. 비어 있으면 지금처럼 요청 주소.
- **운영자 선택(문서)**: INSTALL nginx 예에 `www`→대표 주소 301과, 모르는 Host는 받지 않는 기본 서버(`default_server`에서 `return 444`)를 더한다.

### R03 중복 콘텐츠와 중복 주소 — 좋음
- 글 하나가 `?page=`·`?cpage=`·`?comment=` 등 여러 주소로 열리지만 모두 canonical로 모인다. 목록이 글 링크에 `?page=n`을 붙여(basic.html) 글이 뒤로 밀릴 때마다 새 주소가 생겨 수집이 조금 낭비되지만, robots.txt로 막으면 canonical을 못 읽으므로 그대로 두는 것이 Google 권장에 맞다.
- 1쪽 링크는 이미 쿼리 없이 `/boards/x`로 간다([TextSearch.link](https://github.com/2cpukr/javaboard/blob/f5c46596/src/main/java/com/javaboard/dto/common/TextSearch.java#L37-L47)). 바꿀 것 없음.

### R04 게시판 목록과 페이지 이동 — 좋음
- 쪽마다 고유 주소·`<a href>`·자기 자신이 canonical. `rel="prev/next"`도 있다(Google은 안 쓰지만 다른 검색엔진용으로 해가 없음). 깊은 쪽 부하는 PR 147로 줄였다. 바꿀 것 없음.

### R05 sitemap.xml과 robots.txt — 결정됨, 참고 1개
- sitemap은 안 만들기로 결정. 네이버는 서치어드바이저에 사이트를 등록하고 **사이트 소유 확인**(HTML 파일 또는 `naver-site-verification` meta)을 해야 수집 요청·통계를 쓸 수 있는데, 코어에는 그 meta를 넣을 자리가 없다(Google은 DNS로도 확인 가능).
- **운영자 선택(문서만, 권장)**: INSTALL에 nginx로 확인 파일을 두는 법(`location = /naverxxxx.html { root /var/www/javaboard-pages; }`)을 적는다. 코드 없이 되고, 확인용 meta 설정을 따로 만들 필요가 없다.
- 참고: robots.txt로 막은 주소(`/search`, `?q=`)는 로봇이 noindex를 읽지 못해, 바깥에서 링크되면 내용 없이 주소만 검색에 나올 수 있다(Google 문서). 검색 결과 주소는 바깥 링크가 드물어 지금 결정(PR 312)대로 두어도 된다.

### R06 지운 글·옮긴 글·마감된 글의 응답 — 마감 글 1개 (중간)
- 지운 글 404, 옮긴 글 301은 좋다. 410은 Google에서 404와 거의 같아 바꿀 필요 없다.
- **구인 게시판의 마감 글**: 마감된 글은 제목과 "마감된 공고입니다"만 보이는 화면을 **200**으로 준다([BoardReadController#L106-L115](https://github.com/2cpukr/javaboard/blob/f5c46596/src/main/java/com/javaboard/controller/board/BoardReadController.java#L106-L115), board/closed.html). 내용 없는 200 화면이 쌓이면 Google이 "소프트 404"로 보고, 구인 공고 가이드는 만료 공고를 noindex나 404로 빼라고 한다.
- **코어 기본**: `board/closed`에 `<meta name="robots" content="noindex">`. 화면은 그대로.

### R07 옛 주소에서 새 주소로 — 2cpu 1개 (중간, 사이트 저장소)
- 2cpu 옛 주소에서 **옮기지 않은 글**(비회원 글 등)과 없는 글 번호는 그 게시판 목록으로 301한다. 관계없는 페이지(목록)로 대량 301하면 Google은 소프트 404로 본다.
- **사이트 저장소(2cpu-custom)**: `wr_id`가 있는데 글·댓글을 못 찾으면 404(또는 410). `wr_id` 없는 게시판 주소만 목록으로 301. 코어는 바꿀 것 없음.
- 운영자 확인: 옛 사이트의 다른 주소 형태(모바일 주소, `/bbs/download.php` 등)가 접속 로그에 많으면 그때 더한다.

### R08 Open Graph와 외부 링크 미리보기 — 좋음
- 글 화면만 OG(첫 화면·목록은 결정으로 안 함). 권한 규칙이 미리보기에도 적용된다(위 "잘 되어 있는 것").
- 참고(운영자): 글을 지우거나 비밀글로 바꿔도 카카오톡·페이스북은 예전 미리보기를 한동안 보관한다. 지워야 하면 [카카오 공유 디버거](https://developers.kakao.com/tool/debugger/sharing)의 캐시 초기화를 쓴다고 FAQ에 한 줄.

### R09 게시글 대표 이미지 — 작은 것 2개 (낮음)
- 대표 이미지는 **첨부한 사진** 중 첫 장이다. 웹 편집기로 본문에 넣은 사진만 있는 글은 사이트 아이콘(192px)이 나온다. 페이스북은 200px보다 작은 그림을 미리보기에 안 쓴다.
- **코어 기본(낮음)**: 공개 글이면 편집기 본문의 첫 사진도 후보로. 기본 아이콘 대신 쓸 큰 그림(사이트 대표 이미지)은 **운영자 선택**(사이트 아이콘 업로드처럼). 비밀글·회원 전용 글은 지금처럼 아이콘만.
- 사진을 WebP로 바꿔 저장하는데, 주요 미리보기 봇(카카오·페이스북·X)은 WebP를 읽는다. 바꿀 것 없음.

### R10 구조화 데이터 — 결정됨
- JSON-LD 안 넣음.

### R11 검색 결과 페이지의 색인 정책 — 결정됨(PR 312)
- noindex + robots.txt 막기. 바꿀 것 없음.

### R12 회원 전용 게시판과 비밀글 — 비밀글 제목 1개 (중간, 결정 필요)
- 회원 전용 글은 방문자·로봇에게 403. 다만 게시판 권한에서 **목록(LIST)**은 모두에게, **읽기(READ)**만 회원에게 주면 목록의 글 제목이 색인된다. 이것은 운영자가 고른 것이므로 관리자 매뉴얼 권한 화면에 "제목도 숨기려면 목록 권한도 회원에게만"을 한 줄 적는다(**운영자 선택, 문서**).
- **비밀글 제목**: 웹 목록은 방문자와 로봇에게도 비밀글의 **실제 제목**에 자물쇠만 붙여 보인다([ArticleRow](https://github.com/2cpukr/javaboard/blob/f5c46596/src/main/java/com/javaboard/dto/board/ArticleRow.java#L13)). 반면 링크 미리보기는 "비밀글입니다"로, MCP 목록 도구는 "비밀글입니다."로 가린다([ListPostsTool#L84](https://github.com/2cpukr/javaboard/blob/f5c46596/src/main/java/com/javaboard/service/mcp/tool/ListPostsTool.java#L84)). 제목에 개인 사정이 들어가는 일이 흔해(예: "환불 요청합니다 - 주문자 홍길동") 웹 목록만 검색에 노출된다.
- **제안(결정 필요)**: 글쓴이·관리자가 아닌 사람에게는 웹 목록·첫 화면 위젯·검색 결과에서도 비밀글 제목을 "비밀글입니다."로 보인다(MCP·미리보기와 같은 규칙). 목록에 보이는 글자가 바뀌므로 채택하면 구현 전에 시안을 먼저 보인다. 1:1 문의처럼 "내 글만 보기" 게시판은 이미 남의 글이 안 보여 영향 없다.

### R13 첨부파일과 이미지의 검색 노출 — 첨부 다운로드 (높음)
- 새 게시판 그룹의 기본 권한에서 **다운로드가 모든 사람(레벨 1, 방문자 포함)**이다([BoardAcl#L26-L32](https://github.com/2cpukr/javaboard/blob/f5c46596/src/main/java/com/javaboard/service/board/BoardAcl.java#L26-L32)). 파일 이름 링크에는 `nofollow`가 없고([attachment.html#L27](https://github.com/2cpukr/javaboard/blob/f5c46596/src/main/resources/templates/fragments/attachment.html#L27)), 응답에 `X-Robots-Tag`도 없다. 그래서
  1. 검색 로봇이 공개 글의 첨부(PDF·HWP·엑셀 등)를 받아 **파일 내용까지 색인**한다. 이력서·명단·견적서처럼 개인정보가 든 파일이 검색 결과에 바로 나올 수 있다.
  2. 로봇의 다운로드도 다운로드 기록(IP·User-Agent)과 다운로드 수에 그대로 쌓인다([AttachmentFileService#L130](https://github.com/2cpukr/javaboard/blob/f5c46596/src/main/java/com/javaboard/service/attachment/AttachmentFileService.java#L130)). 조회수는 로봇을 빼는데 다운로드만 센다.
  3. 큰 파일을 로봇이 받아 가는 트래픽.
- **코어 기본(권장)**:
  - 첨부 다운로드와 원본 보기 응답에 `X-Robots-Tag: noindex`. 글 화면은 그대로 색인되고 파일만 검색에 안 나온다. robots.txt로 막지 않는 이유: 막으면 로봇이 noindex를 못 읽고, 바깥 링크가 있으면 주소가 남는다.
  - 파일 이름 링크에 `rel="nofollow"`(로봇이 따라가지 않게, 트래픽).
  - 로봇의 다운로드는 다운로드 수·기록에 넣지 않는다(조회수와 같은 `VisitorAgent.isRobot`).
- **운영자 선택**: 첨부를 검색에 보이고 싶은 사이트(자료실 등)를 위한 설정은 지금은 만들지 않는다(요청이 생기면). 방문자 다운로드를 끄는 것은 지금도 그룹 권한에서 된다.
- **본문 사진**: 공개 글의 사진은 Google 이미지 검색에 나오는 것이 보통이고 글의 권한을 그대로 따른다(비밀글·회원 전용 글의 사진은 403). 바꿀 것 없음. 사진 검색을 원치 않는 사이트는 robots.txt에 `User-agent: Googlebot-Image` / `Disallow: /`(**운영자 선택**, 관리자 robots.txt 편집으로 됨).

### R14 탈퇴 회원과 삭제된 개인정보 — 대체로 결정됨, 문서 1개
- 회원 프로필은 로그인해야 열려 검색에 안 나온다. 탈퇴·파기 정책은 결정됨(위 표).
- 남은 틈은 **검색엔진 쪽 사본**이다. 글을 지우면 404가 되어 다음 수집 때 빠지지만 그때까지 검색 결과·미리보기에 남는다. 회원이 급히 지우고 싶어 하면 운영자가 [Google 오래된 콘텐츠 삭제 도구](https://search.google.com/search-console/remove-outdated-content)와 네이버 서치어드바이저의 웹문서 삭제 요청을 쓸 수 있다.
- **운영자 선택(문서)**: FAQ 개인정보 묶음에 "지운 글이 검색에 남아 있을 때" 한 항목(위 두 도구와 카카오 캐시 초기화). 코드는 바꾸지 않는다.

### R15 다국어와 사이트별 메타데이터 — 다국어는 결정됨
- 사이트 이름(`site.title`)·설명(`site.description`)·아이콘·`<html lang>`(`siteLanguage`)·`og:site_name`은 사이트 설정에서 바꾼다. 사이트 저장소(2cpu-custom)는 메타를 따로 덮어쓰지 않는다(custom/templates에 canonical·og 없음). 바꿀 것 없음.
- 2cpu는 사이트 설명을 "커뮤니티 게시판" 기본값이 아니라 2cpu 소개로 바꿔 두는 것을 권한다(**운영자 선택**, 관리자 설정).

### R16 검색 로봇 요청에 따른 서버 부하 — 좋음, R13과 연결
- 방문자 5초 캐시·동시 요청 묶기·깊은 쪽 색인·429와 `Retry-After`(Google 문서가 권하는 속도 줄이기 신호)·학습용 AI 봇 추천 차단 목록이 있다. 404 한도는 결정대로 그대로.
- 로봇 부하에서 지금 가장 큰 틈은 R13의 첨부 다운로드다(파일은 캐시 없이 디스크에서 보냄). R13을 고치면 함께 줄어든다.
- 네이버 수집이 많으면 서치어드바이저의 수집 설정에서 속도를 낮출 수 있다(**운영자 선택**, FAQ "사이트를 빠르게 하는 nginx 설정" 근처에 한 줄).

## 코어 기본과 운영자 선택 정리

| 항목 | 코어 기본 (javaboard) | 운영자 선택 (설정·권한·nginx·사이트 저장소) |
|---|---|---|
| 제목·설명 | 2쪽부터 제목에 "- n쪽"(R01) | 사이트 설명 바꾸기 |
| canonical | 사이트 주소(`mail.site_url`)가 있으면 그 주소로(R02) | nginx `www`→대표 주소, 모르는 Host 거절(문서) |
| 중복·목록 | 지금 그대로 | — |
| robots·소유 확인 | robots.txt 기본값 유지 | 네이버 확인 파일 nginx로(문서), robots.txt 편집 |
| 마감·삭제·이동 | 마감 글 noindex(R06) | — |
| 옛 주소 | — | 2cpu: 못 찾은 글은 404(R07) |
| 미리보기·대표 이미지 | 편집기 본문 첫 사진도 후보(R09) | 기본 대표 이미지, 카카오 캐시 초기화(문서) |
| 비밀글·회원 전용 | 비밀글 제목은 지금처럼 보임(R12, 결정됨) | 목록 권한으로 제목 숨기기(매뉴얼 한 줄) |
| 첨부·이미지 | 다운로드 noindex·nofollow·로봇 안 셈(R13) | 방문자 다운로드 권한, 사진 검색 막기(robots.txt) |
| 탈퇴·삭제 | — | 검색엔진 삭제 요청 도구(FAQ) |
| 로봇 부하 | 지금 그대로 | 네이버 수집 속도 조절(FAQ) |

## 권하는 순서

1. **지금**: R13(첨부 noindex·nofollow·로봇 안 셈), R06(마감 글 noindex), R07(2cpu 옛 주소 404). 화면 모양이 바뀌지 않는다.
2. **결정됨**: R02 대표 주소(2cpu는 www 주소).
3. **작은 것 묶음**: R01, R09와 문서(R02 nginx, R05 네이버 확인 파일, R08·R14 FAQ, R12 매뉴얼, R16).

## 최종 결정

| 항목 | 결정 |
|---|---|
| R02 대표 주소 | 채택(2026-12-21). 코어: 사이트 주소(`mail.site_url`)가 있으면 canonical·`og:url`·`og:image`를 그 주소로. 2cpu는 대표 주소를 `www`가 붙은 주소로 고정한다(사이트 주소 설정을 www 주소로, nginx에서 www 없는 주소는 www로 301). INSTALL nginx 예는 대표 주소 하나로 모으는 방법으로. |
| R12 비밀글 제목 | 지금처럼 웹 목록에 실제 제목과 자물쇠를 보인다(가리지 않음, 2026-12-21). 다시 제안하지 않는다. |
| 권장 항목 전부 | 채택("권장하는 것들은 다 수정해줘", 2026-12-21): R01, R06, R09, R13, R07(2cpu), 문서(R02 nginx, R05 네이버 확인 파일, R08·R14·R16 FAQ, R12 매뉴얼 한 줄) |
| R13 조정 | 로봇의 다운로드는 **다운로드 수에만** 넣지 않는다. 기록과 하루 한도는 그대로 둔다(User-Agent는 꾸밀 수 있어, 빼면 한도를 피하는 길이 됨). |
| 하지 않음 | 사이트 기본 대표 이미지 올리기(R09 운영자 선택)는 요청이 있을 때. 첨부를 검색에 보이게 하는 설정(R13)도 만들지 않음. |

## 구현·검증 결과

- javaboard [#361](https://github.com/2cpukr/javaboard/pull/361)(0.2.25): `service/mail/SiteAddress`(사이트 주소 공통, `McpAddresses`·`PostShares`가 씀), `PostShares.editorImage`, `FileResponses.send`의 `X-Robots-Tag: noindex`, `AttachmentFileService.record`(로봇은 수에서 뺌), `fragments/attachment.html` `rel="nofollow"`, `board/closed.html` noindex, `board/list.html` 2쪽부터 제목. 문서 INSTALL 8.4(대표 주소·네이버 확인 파일), FAQ "검색엔진에는 무엇이 나오나요?", manual/boards.md, FEATURES, COMMON_CODE, README. 작업 기록 `docs/prompts/2026-12-21-search-and-link-sharing.txt`.
- 2cpu-custom [#51](https://github.com/2cpukr/2cpu-custom/pull/51): `LegacyUrls` 옮기지 않은 글·없는 글 번호는 404, MANUAL.
- 테스트: javaboard `scripts/test-changed.py`가 전체를 골라 1,311개(1,207 통과, 104 건너뜀, 실패 0) — 새로 `PostShareTest.theSetSiteAddressIsThePostsCanonicalAddress`, `PostSharesTest`(2), `AttachmentTest.aSearchEnginesDownloadIsRecordedButNotCounted`, `AttachmentTest`·`JobBoardTest`에 검사 추가. 2cpu-custom `LegacyImportWebTest`·`TwoCpuScreensWebTest` 통과.
- 운영자 할 일(2cpu): 사이트 설정 "사이트 주소"를 `https://www.<도메인>`으로, nginx에서 www 없는 주소를 www로 301(INSTALL 8.4).
