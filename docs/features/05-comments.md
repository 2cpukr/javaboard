# 댓글 (Comments)

따로 있는 것: [댓글 칸과 댓글 모양](05-comment-screen.md), [댓글 사진·동영상](05-comment-media.md).

- 댓글 쿼리(`ArticleCommentRepository`)는 모두 게시판 id를 함께 받습니다(PostgreSQL 게시판별 파티션 하나만 읽게, DB_DESIGN "조회 규칙"). 추천·첨부도 같습니다(`ArticleCopiedEvent.sourceBoardId`).
- V10 `article_comments`, `CommentController`(`/boards/{code}/{id}/comments[/{commentId}/edit|delete]`), `CommentService`/`CommentQueryService`.
- **댓글 닫기**(V179 `articles.comments_closed`, `domain/board/CommentsClosed`, `CommentClosing`, 댓글 다툼을 멈추려는 것): 글 아래 단추 줄의 "댓글 닫기"/"댓글 열기"(`POST /boards/{code}/{id}/comments-closed`).
  - 닫힌 동안에는 글쓴이·관리자를 포함해 아무도 댓글·답글을 쓰거나 고치지 못하고(`CommentService`가 `requireOpen`으로 409, 웹·앱·MCP 모두), 지우기는 됩니다. 화면은 `BoardPermissions.on(article)`이 댓글 권한을 빼서 댓글 칸·답글이 없어지고 그 자리에 누가 닫았는지(`.comments-closed`)가 모두에게 보입니다.
  - 게시판 관리자는 언제나 닫고 엽니다. 글쓴이는 게시판 설정 "글쓴이가 댓글 닫기"(`boards.author_closes_comments`, 댓글 묶음, 기본 끔)를 켠 게시판에서만, 다른 회원의 지우지 않은 댓글이 `boards.close_comments_from`개(기본 10, 0은 제한 없음) 이상일 때 닫습니다(댓글을 아예 안 받으려고 닫지 못하게, 사용자 결정 2026-12-29). 모자라면 단추를 누를 때 까닭이 토스트로 나옵니다(`OwnPost.closeRefusal`, `data-refused`). 열 때는 댓글 수를 보지 않습니다.
  - 관리자가 닫은 글은 글쓴이가 열지 못합니다(403). 1:1 문의(본인 글만) 게시판은 답변이 댓글이라 닫을 수 없습니다. 글을 옮기거나 복사해도 닫힌 채이고, 수정 시각은 그대로이며, 감사 로그 `ARTICLE_COMMENTS_CLOSE`가 남습니다.
- 댓글을 쓰는 사이 글이 지워지면: 글을 다시 찾으니 보통은 404입니다. 아주 같은 순간에 겹치면 외래키(댓글→글)가 막아 고아 행은 생기지 않고, 진 쪽은 쉬운 말의 409로 끝납니다(같은 트랜잭션이라 포인트·알림·댓글 수·감사도 함께 취소): 댓글은 "글이 지워지거나 다른 게시판으로 옮겨져 댓글을 달 수 없습니다."(`CommentService`가 바로 flush), 글 삭제는 "그 사이 이 글에 댓글이 달려 지우지 못했습니다. 다시 눌러 주세요."(`ArticleService.remove`가 바로 flush). 글 이동은 원래 글을 먼저 잠가(`ArticleRepository.lockOnBoard`, 이동 때만) 그 사이 쓰던 댓글은 이동이 끝날 때까지 기다려 위 409로 끝나고, 먼저 쓴 댓글은 복사에 들어갑니다(복사와 삭제 사이에 댓글이 끼어 복사 없이 지워지던 틈을 막음).
- 댓글 수(`articles.comment_count`)는 DB에서 바로 더하고 빼므로(`addComments`, +1/-1) 여러 회원이 동시에 써도 맞습니다. 같은 댓글을 동시에 두 번 지우면(두 번 누름, 글쓴이와 관리자) 댓글 행을 잠가(`ArticleCommentRepository.lockOne`) 두 번째는 404로 끝나고 수를 한 번만 뺍니다. 수정과 비밀 전환도 같은 잠금을 쓰고 바뀐 칸만 저장해(`ArticleComment`의 `@DynamicUpdate`), 같은 순간에 비밀로 바뀌거나 지워진 댓글이 수정 때문에 되돌아가지 않습니다(`ConcurrentEditTest`). 첫 화면 목록의 댓글 수는 홈 캐시 시간만큼 늦을 수 있습니다(`HomeCache`).
- 페이지: 글 화면은 답글이 아닌 댓글을 사이트 설정 `comment.page_size`(기본 50, 5~500, `CommentPageSize`)개씩, 사이트 설정 `comment.order`(그룹 게시판, 라디오: `oldest` 먼저 쓴 댓글부터(기본)·`newest` 최근 쓴 댓글부터, `CommentOrder`; 모든 게시판·앱 공통) 순서로, 각 댓글의 답글(늘 오래된 것부터)과 함께 보입니다(`CommentQueryService.of(…, page)`: 그 페이지 댓글 `findThreads` + 그 댓글들의 답글 `findReplies`만 읽음; 페이지가 여럿이면 댓글 수는 `countLiveOf`로 따로). 아래에 페이지 번호(`fragments/board :: pagination`, 링크는 `CommentPageLinks` — 글 목록의 `page`·`field`·`q`를 지키고 `cpage=N#comments`).
  - 댓글 하나를 가리키는 주소는 `/boards/<code>/<글>?c=<id>`(`dto/board/PostLinks.comment`, 번호는 한 번만): 그 댓글(답글이면 부모)이 있는 페이지를 엽니다(`pageOf`). 그 댓글 자리로는 `site-ui/comments.js`가 갑니다: 답글이면 원래 댓글과 함께(한 화면에 들어갈 때), 화면 가운데에 보이고, 옅은 바탕이 잠깐 비쳤다 사라지며(`.is-arrived`, `src/main/tailwind/arrived.css`), 키보드와 낭독기도 그 댓글에서 이어집니다. 위의 사진이 늦게 떠서 밀리면 읽는 사람이 움직이기 전까지 자리를 다시 맞춥니다. 새로 고침·뒤로 가기는 보던 자리 그대로입니다. 댓글 쓰기·수정·비밀 전환 뒤, 알림, 내 댓글, 신고, 질문 채택이 이 주소를 씁니다.
  - 댓글을 지우면 보던 쪽(폼의 `cpage`)이 다시 열리고, 지운 댓글이 있던 높이에 다음 댓글이 옵니다(높이는 그 탭의 `sessionStorage`에 한 번만, `site-ui/comments.js`).
- 2단계(`parent_id`; 답글에 단 답글도 같은 댓글 아래, `ArticleComment.replyTo`).
  - 답글을 쓰는 칸은 새 댓글 칸과 헷갈리지 않게 왼쪽을 답글 자리만큼 들이고(`.is-reply`), 보내는 버튼은 새 댓글과 같은 "댓글"입니다(답하는 댓글도 댓글, 사용자 결정 2026-12-30, 앱도).
  - 답글의 "답글" 입력칸은 "@닉네임 "으로 시작하고(차단한 회원은 빼고, `data-reply-start`, `site-ui/board.js`가 넣고 커서를 끝에), 답글이 그 묶음에 쓴 사람의 "@닉네임"으로 시작하면 화면은 그 이름을 흐린 글자로 조금 띄워 보입니다(`CommentView.mention`, `.comment-mention`; 앱 응답 `mention`, 없으면 null).
  - 저장·알림은 그대로입니다(사용자 결정 2026-12-20).
- 사이트가 다는 댓글(회원 계정 없음, 예: 댓글 봇, `07-mini-games.md`): `CommentService.writeBySite`에 `SiteCommentWriter` 빈(키, 이름, 동작 원칙)을 주면 `article_comments.site_writer`에 키만 남고(V181), 이름은 볼 때마다 빈에서 읽습니다. 이름을 누르면 비회원에게도 동작 원칙이 뜹니다(`fragments/member :: site`, 앱 응답 `siteRules`). 신고할 수 없고, 댓글 포인트가 없고, 댓글 수(목록·홈·글 화면·앱의 "[N]", `ArticleComment.isCounted`)와 다른 회원의 댓글을 세는 곳(댓글 닫기, 수정 막기, 답변 여부)에서 빠집니다. 글쓴이가 그 글을 지우는 것은 막습니다.
- 글쓴이 표시: 그 글을 쓴 회원의 댓글·답글은 이름 바로 뒤 위쪽에 작고 옅은 회색 점(일부러 자세히 봐야 보이게, 사용자 결정 2026-12-22; `fragments/board :: writerMark`, `.writer-mark`, 마우스를 올리거나 낭독기로 읽으면 "글쓴이")을 붙입니다(`CommentView.byWriter`; 앱 응답 `byWriter`). 이름 색은 그대로이고, 보는 회원이 차단한 회원의 댓글에는 붙이지 않습니다. 비회원 글(상담 문의)에는 표시할 글쓴이가 없습니다.
  - 댓글 하나에 달 수 있는 답글 수는 사이트 설정 `comment.max_replies`(기본 30, 1~1000, 모든 게시판 공통, `CommentReplyLimit`; 지우지 않은 답글을 셈).
  - 다 차면 웹·앱 모두 409 "이 댓글에는 답글이 가득 찼습니다(최대 N개).
  - 새 댓글로 써 주세요.", 화면은 답글 버튼만 사라지고(따로 안내 없음), 앱 응답은 `repliesFull`(`CommentView`).
  - 답글은 이 수로 묶이므로 페이지를 나누지 않습니다.
  - 읽기 READ, 쓰기·답글 COMMENT(로그인), 수정은 작성자, 삭제는 작성자나 MANAGE. 일반 텍스트, 사이트 설정 `comment.max_length`(기본 2,000자, 100~20,000, 그룹 게시판, `CommentContentLimit`, 웹·앱 `CommentForm`의 `@WithinContentLimit`, 입력창 구석 글자 수).
  - 삭제된 댓글에는 답글을 달 수 없습니다.
- 읽은 글을 다시 열면 지난번 뒤에 달린 댓글에만 "N"이 붙고 글 머리에 "새 댓글 3"이 보이며, 누르면 새 댓글을 차례로 이어 볼 수 있습니다(브라우저만 앎, [최근 게시글과 읽은 글](05-recent-and-read-posts.md)).
- 댓글에 붙여 넣은 로그·표(`zpool status`, `nvidia-smi`, `smartctl` 등)는 칸이 맞게 코드 상자로 보입니다([글](05-posts.md) "로그와 표").
- 답글이 있는 댓글을 지우면 `is_deleted`로 남기고 내용을 비워 "삭제된 댓글입니다."(SHOW_TEXT) 또는 흔적 없이 숨기고 답글은 보이게(HIDE) — 게시판 설정 `boards.deleted_comment_display`. 답글이 없으면 행을 지우고, 삭제된 댓글의 마지막 답글이 지워지면 그 댓글도 지웁니다.
- 목록은 삭제되지 않은 댓글 수 "[N]"(사이트가 다는 댓글은 뺌, V191). 수는 글에 저장합니다(V57 `articles.comment_count`): 댓글을 쓰면 +1, 지우면 -1(답글 때문에 "삭제된 댓글입니다."로 남아도 빠짐), 복사·이동한 글은 옮긴 댓글을 한 번 셉니다(`ArticleRepository.addComments`·`recountComments`; 엔티티 저장으로는 바뀌지 않게 `updatable = false`). 그래서 목록·홈·마이페이지·사이트 검색은 댓글을 세지 않습니다(`CommentCountTest`). 거부된 폼은 플래시(`commentError`, `commentDraft`, `commentSecret`, `commentParent`, `commentEditing`)로 글로 돌아갑니다. 댓글 폼은 `fragments/board :: commentForm`, `site-ui/board.js`의 `button[data-toggle]`로 엽니다. 답글 폼은 댓글마다 두지 않고 화면에 틀 하나(`template#reply-form`)만 두어 "답글"을 누르면 그 댓글 아래에 만듭니다(`data-reply-to`, `data-reply-start`; 댓글이 많은 글의 화면이 가벼워짐). 거부된 답글만 서버가 그 댓글 아래에 열린 채로 그립니다.
- 감사 `COMMENT_CREATE`/`UPDATE`/`DELETE`(대상 댓글 id, `article=`, `parent=`, 수정에서 사진·동영상 링크가 바뀌면 `photo=new`·`photo=removed`·`video=new`·`video=removed`, 행이 남으면 `kept=replies`, 관리자 삭제 `moderated=true`). 내용은 기록하지 않습니다.
