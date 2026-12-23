# 사이트 모음 (Site collection)

담당자가 회원들의 글을 골라 보여 주는 화면(`/site-collections/<key>`)입니다. 여러 개를 둘 수 있고 그중 하나를 사이트의 첫 화면으로 쓸 수 있습니다. 회원 한 명이 자기 글만 모으는 것은 [내 글 모음](02-post-collection.md)이고, 모양(스타일·테마·사진·꼬리말)과 글을 보이는 규칙은 그 코드를 함께 씁니다.

- 켜기: 사이트 설정 `site.collection_enabled`(`SiteCollectionSwitch`, 기본 끔). 끄면 모음 주소가 404이고 첫 화면은 최신 글이며 고른 글은 남습니다.
- V129: `site_collections`(제목, 소개, `manager_id` 유일 = 모음 하나에 담당자 한 명, 담당자 한 명에 모음 하나, 순서), `site_collection_takedowns`(글 내리기 요청). 모양·글·사진은 회원 모음과 같은 `post_collections`(`member_id`가 NULL)·`post_collection_items`·`post_collection_images`에 둡니다. 글 하나가 회원 모음과 여러 사이트 모음에 함께 들어갈 수 있습니다.
- 만들기·없애기·순서·담당자: 최고 관리자만, 관리자 메뉴 "사이트 모음"(`site-collections`, `SiteCollectionAdmin`, 최대 30개, 새 모음은 닫힘). 회원을 담당자로 정하면 "내 모음"(`my-collection`) 메뉴만 있는 지정 관리자가 되고, 관리자면 그 메뉴가 더해집니다. 바꾸거나 없애면 메뉴를 거두고, 남은 메뉴가 없는 지정 관리자는 일반 회원으로 돌아갑니다(`SiteCollectionManagers`). 관리자에서 해제되거나 완전 삭제된 사람의 모음은 담당자 없이 남습니다.
- 담당자 화면: 관리자 메뉴 "내 모음"(`/admin/my-collection/<id>`, `SiteCollectionDeskController`). 담당자는 자기 모음만, 최고 관리자는 모든 모음을 고칩니다(`SiteCollectionDesk`가 확인, 남의 모음은 404). 글 찾기·넣기·빼기·순서, 제목·소개·스타일·테마·배너·꼬리말, 열고 닫기, 내림 요청 내역.
- 넣을 수 있는 글: "모음에 넣기 허용"(`boards.use_collection`)을 켠 게시판의 비밀글 아닌 글 가운데 담당자가 읽을 수 있는 것. 제목 낱말, 글쓴이 닉네임, 글 주소로 찾습니다(`SiteCollectionFinder`). 처음 실리면 글쓴이에게 한 번 알립니다(`COLLECTION_PICKED`).
- 누가 보나: 보는 사람마다 게시판 권한을 그때 확인합니다. 못 읽는 글은 개수만, 비밀글이 된 글은 개수에도 없고, 차단한 회원의 글은 빠집니다(`SiteCollectionReader`). 글을 누르면 원래 게시판 글로 갑니다. 닉네임 옆 "글 모음 보기"는 그 회원의 열린 내 글 모음이 있을 때만 나옵니다. 닫힌 모음은 담당자와 최고 관리자만 봅니다.
- 댓글: 열린 사이트 모음에 실린 글의 댓글은 비회원에게 숨깁니다(`SiteCollectionComments`, 회원 모음과 같은 `VisitorCommentRule`).
- 글 내리기 요청(`SiteCollectionTakedowns`): 글쓴이가 자기 글 화면에서 누르면 승인 없이 모든 사이트 모음에서 바로 빠지고 담당자에게 알립니다(`COLLECTION_TAKEDOWN`). 글쓴이가 "다시 허용"을 누르기 전에는 누구도(최고 관리자도) 다시 넣지 못합니다. 이유는 묻지 않습니다. 모음을 없애도 글쓴이의 뜻은 남습니다. 내리는 동안에는 모든 모음을 잠가 동시에 넣는 것과 엇갈리지 않습니다. 회원의 내 글 모음에는 영향이 없습니다.
  - 알림의 링크는 `/my/site-collections/requests`이고 거기서 관리자 화면으로 보냅니다(비밀 관리자 경로를 알림에 남기지 않음).
- 첫 화면: `home.first_page`(`latest` 또는 모음 번호)와 `home.first_page_for`(`visitors` 기본, `everyone`)(`SiteCollectionFirstPage`). 고른 모음이 닫혔거나 그 사람에게 보일 글이 없으면 최신 글이 나오고, 모음을 없애면 `latest`로 돌아갑니다. 최신 글은 `/latest`에서 늘 볼 수 있습니다. 열린 모음이 있으면 위쪽에 "최신 글 / 모음들 / 모음 모두 보기"(`/site-collections`) 줄이 나옵니다(`SiteCollectionScreen`).
- 기록: 만들기·담당자·없애기·고치기는 관리자 감사 로그 `SITE_COLLECTION_CREATE`·`_ASSIGN`·`_DELETE`·`_UPDATE`(제목·꼬리말 내용은 없이 종류만), 글 내리기와 다시 허용은 회원 감사 로그 `SITE_COLLECTION_TAKEDOWN`. 방문 통계는 회원 모음에만 있습니다.
- 속도: 글이 늘어도 쿼리 수는 그대로이고(`SiteCollectionQueriesTest`), 바뀌지 않은 화면은 비회원에게 304입니다.
