# 사이트맵 (Sitemap)

- `/sitemap.xml`은 검색엔진에게 비회원이 열 수 있는 글의 주소를 알려 줍니다(사용자 결정 2026-12-28: 비회원이 보는 것만, 부하가 작아야 함). 파일을 디스크에 만들지 않고 요청이 올 때 만들어 보냅니다. 관리자가 할 일은 없습니다.
- 주소(`controller/site/SitemapController`, 만들기 `service/board/sitemap/Sitemap`):
  - `/sitemap.xml`: 아래 파일들의 목록(색인).
  - `/sitemap-boards.xml`: 첫 화면과 비회원이 목록을 볼 수 있는 게시판, 기능이 알리는 화면(`SitemapPages` 빈, 예: [오늘의 링크](05-today-links.md)).
  - `/sitemap-posts-<n>.xml`: 글 번호 n만~(n+1)만 미만의 글(`Sitemap.RANGE` 10,000, sitemaps.org 한도는 파일 하나에 주소 50,000개·50MB). `lastmod`는 글의 `updated_at`. 없는 번호는 404.
- 넣지 않는 글: 비밀글(끝난 장터 글도 비밀글), 비회원에게 읽기 권한이 없거나 닫힌 게시판, 본인 글만 보는 게시판(1:1 문의), 글 화면이 없는 한줄 게시판, 읽을 때 포인트를 내는 게시판(비회원에게 403, `OpeningCharge.closedToVisitors`), 스킨이 닫은 글(마감·기간 만료된 구인, `BoardSkin.openPosts`).
- 주소는 글 화면의 canonical과 같습니다(`SiteAddress`: 사이트 설정 "사이트 주소", 없으면 요청 주소).
- 부하: 글 전체를 읽는 일이 없습니다. 파일 하나는 기본 키로 자기 번호 범위의 칸 셋만 읽고(`SitemapPostRepository`), 메모리에 기억합니다(글 하나에 20바이트, 파일 200개까지, 동시에 물으면 한 번만 읽음). 글 40만 개·게시판 40개(PostgreSQL 16)에서 파일 하나를 처음 만들 때 쿼리 1번에 DB 8ms, 응답까지 약 50ms, 기억한 뒤에는 쿼리 0번에 약 10ms. 색인은 글을 읽지 않고, 기억한 파일이면 마지막 수정 시각을 알려 다시 받지 않아도 되게 합니다(글이 없는 것으로 확인된 파일은 뺌).

| 속성 | 기본값 | 뜻 |
|---|---|---|
| `javaboard.sitemap.old-posts-kept` | `1d` | 번호가 다 찬 파일을 기억하는 시간 |
| `javaboard.sitemap.new-posts-kept` | `1h` | 새 글이 들어가는 마지막 파일과 마지막 글 번호를 기억하는 시간 |
| `javaboard.sitemap.boards-kept` | `1m` | 비회원이 읽을 수 있는 게시판 목록을 기억하는 시간 |

- 기억한 파일은 "읽을 때 비회원에게 열려 있던 게시판들"과 묶여 있어, 게시판·권한이 바뀌면 1분 안에 모든 파일을 새로 읽습니다. 글 하나를 지우거나 비밀글로 바꾸면 기억한 시간이 끝날 때까지 그 **주소**만 남고(제목은 넣지 않음), 열면 404·403입니다.
- `/robots.txt` 맨 아래에 `Sitemap:` 줄이 저절로 붙습니다(`RobotsTxt.withSitemap`). 저장된 내용은 바꾸지 않고, 관리자가 `Sitemap:` 줄을 직접 적었으면 그것만 나갑니다.
- 브라우저로 열어 볼 수 있게 이 주소들만 CSP가 따로입니다(브라우저가 XML을 보여 줄 때 쓰는 스타일·그림만 허용, 스크립트 등 나머지는 모두 금지).
- 봇 차단 규칙에 걸린 로봇은 받지 못합니다(`/robots.txt` 등은 예외, [봇 차단](04-bot-block.md)). 테스트: `SitemapTest`(비회원에게 막힌 글이 없는지), `SitemapCacheTest`(읽는 횟수).
