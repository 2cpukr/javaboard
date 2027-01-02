# 모음 (Site collection)

회원들의 글을 골라 보여 주는 사이트의 모음 하나(`/moum/`)입니다. 모음 관리자가 몇 명이든 모두 이 하나를 함께 관리합니다(사용자 결정 2027-01-02). 회원 한 명이 자기 글만 모으는 것은 [내 글 모음](02-post-collection.md)(`/moum/<주소>`)이고, 화면 틀·모양(스타일·테마·사진·꼬리말)과 글을 보이는 규칙은 그 코드를 함께 씁니다.

- 켜기: 사이트 설정 `site.collection_enabled`(`SiteCollectionSwitch`, 기본 끔). 끄면 `/moum/`이 404이고 고른 글은 남습니다.
- 들어오는 길: 주소로만 들어옵니다. 첫 화면·메뉴·사이드바 어디에도 링크가 없고, 모음 화면에는 사이트 머리글과 사이드바 없이 내 글 모음과 같은 틀(`collection/frame.html`)만 나옵니다. `/moum`은 `/moum/`으로 보냅니다.
- V225: `site_collections`에 한 줄(제목, 소개), `site_collection_managers`(모음 관리자), `post_collection_items.added_by`(누가 넣었는지), `site_collection_takedowns`(글 내리기 요청). 모양·글·사진은 회원 모음과 같은 `post_collections`(`member_id`가 NULL)·`post_collection_items`·`post_collection_images`에 둡니다. 그 한 줄이 없는 DB에서는 켤 때 만듭니다(`SiteCollectionInitializer`).
- 모음 관리자(`SiteCollectionManagers`): 관리자 메뉴 "모음"(`site-collections`)의 관리 권한이 있는 관리자가 닉네임이나 아이디로 넣고 뺍니다. 일반 회원 그대로이고 관리자 권한을 받지 않습니다. 최고 관리자는 사이트에 회원으로 로그인하지 않으므로 넣을 수 없습니다. 빼도 그 사람이 넣은 글은 남습니다. 탈퇴하거나 완전 삭제되면 함께 빠집니다(`SiteCollectionMemberCleaner`).
  - 모음 메뉴는 최고 관리자 전용이 아닙니다(사용자 결정 2026-12-26, `SiteCollectionStaff`). 보기 권한은 화면 보기만, 관리 권한은 관리자 넣고 빼기·열고 닫기·고치기입니다.
  - 모음 관리자에게는 관리자 주소를 알리지 않습니다(사용자 결정 2026-12-24). 그 화면·알림·이동 주소에 `/admin`을 쓰지 않습니다(`SiteCollectionSecurityTest`).
- 관리 화면: 모음 관리자는 마이페이지 "모음"(`/my/moum`, `MySiteCollectionController`), 관리자는 `/admin/site-collections/desk`(`SiteCollectionDeskAdminController`)에서 고칩니다. 두 화면은 `SiteCollectionDeskController`를 함께 쓰고 주소와 화면만 `SiteCollectionDeskPlace`로 다릅니다. 탭은 실린 글·글 찾아 넣기·꾸미기·내림 요청입니다. 모음 관리자가 아니면 404입니다.
  - 여럿이 함께 고치므로 글 넣기·빼기·순서는 글마다 바로 저장하고, 고치는 동안 모음을 잠가 서로 지우지 않습니다. 실린 글에는 "○○ 님이 넣음"이 나옵니다(관리 화면에만).
  - 꾸미기(제목·소개·스타일·색·꼬리말)는 화면을 연 사이에 다른 사람이 바꿨으면 저장하지 않고 지금 값을 보입니다(`shown`).
- 넣을 수 있는 글(`CollectionPosts.refusal`, 내 글 모음도 같음): "모음에 넣기 허용"(`boards.use_collection`)을 켜고 모든 회원이 읽을 수 있는 게시판의 비밀글 아닌 글. 레벨이나 회원그룹으로 막은 게시판의 글은 처음부터 넣을 수 없습니다(사용자 결정 2027-01-02). 제목 낱말, 글쓴이 닉네임, 글 주소로 찾습니다(`SiteCollectionFinder`). 처음 실리면 글쓴이에게 한 번 알립니다(`COLLECTION_PICKED`).
- 누가 보나(`CollectionReader`, 내 글 모음도 같음): 보는 사람마다 게시판 권한을 그때 확인합니다.
  - 비회원이 못 읽는 회원 공개 게시판의 글과, 읽을 때 포인트가 드는 글은 비회원에게 제목·글쓴이·게시판만 보입니다. 본문·사진·날짜는 화면 소스에도 없습니다. 누르면 로그인 화면으로 가고 로그인하면 그 글로 갑니다. 회원에게는 다른 글과 똑같이 보이고, 열 때 드는 포인트는 그대로입니다.
  - 넣은 뒤에 레벨·회원그룹으로 막힌 게시판의 글, 비밀글이 된 글은 안내나 개수 없이 안 보입니다. 관리 화면에는 "지금은 안 보임"으로 나옵니다.
  - 차단한 회원의 글은 빠집니다(`SiteCollectionReader`). 글을 누르면 원래 게시판 글로 갑니다. 닫힌 모음은 모음 관리자와, 메뉴의 관리 권한이 있는 관리자만 봅니다.
- 댓글: 열린 모음에 실린 글의 댓글은 비회원에게 숨깁니다(`SiteCollectionComments`, 회원 모음과 같은 `VisitorCommentRule`).
- 글 내리기 요청(`SiteCollectionTakedowns`): 글쓴이가 자기 글 화면에서 누르면 승인 없이 바로 빠지고 모음 관리자 모두에게 알립니다(`COLLECTION_TAKEDOWN`, 링크는 `/my/moum/requests`). 글쓴이가 "다시 허용"을 누르기 전에는 누구도(최고 관리자도) 다시 넣지 못합니다. 이유는 묻지 않습니다. 내리는 동안 모음을 잠가 동시에 넣는 것과 엇갈리지 않습니다. 회원의 내 글 모음에는 영향이 없습니다.
- 기록: 관리자의 넣기·빼기와 고치기는 관리자 감사 로그(`SITE_COLLECTION_ASSIGN`, `SITE_COLLECTION_UPDATE`), 모음 관리자의 고치기는 회원 감사 로그 `SITE_COLLECTION_MANAGE`, 글 내리기와 다시 허용은 `SITE_COLLECTION_TAKEDOWN`. 제목·꼬리말 내용은 없이 종류만 남깁니다. 방문 통계는 회원 모음에만 있습니다.
- 속도: 글이나 모음 관리자가 늘어도 쿼리 수는 그대로이고(`SiteCollectionQueriesTest`), 바뀌지 않은 화면은 비회원에게 304입니다.
