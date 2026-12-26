# 복사·이동 (Copy and move)

- 그누보드식(스팸·잘못 올린 글 처리). 글 행이 게시판으로 키·파티션되어 있어 복사 뒤 삭제입니다(스키마 변경 없음). `ArticleCopyController`, `GET/POST /boards/{code}/{id}/copy`, `board/copy.html`, 글의 "복사·이동"은 MANAGE에게만, 대상은 자기가 관리하는 **다른** 게시판만(`BoardAccess.managedBeside`). 다른 게시판을 맡지 않은 사람에게는 버튼이 없고 주소로 열어도 403입니다. 처음에는 "이동"이 골라져 있고(잘못 올라온 글이 대부분), 옮길 곳이 하나뿐이면 그 게시판도 골라져 있습니다. 같은 게시판으로는 복사도 이동도 안 됩니다(400 "다른 게시판을 고르세요.", 사용자 결정 2026-12-25: 확인만 누르면 같은 게시판에 글이 하나 더 생기던 것).
- 글의 버튼을 누르면 그 옆에 작은 상자(글 제목, 게시판, 복사/이동, `askBox`의 `fields`)가 뜨고 보던 글은 그대로 보입니다(사용자 결정 2026-12-26: 다른 화면으로 넘어가면 어떤 글인지 헷갈림). 상자의 칸은 `board/copy.html`에서 가져와(`.copy-target`·`.copy-form`·`.copy-mode`, `site-ui/board.js`) 같은 주소로 JSON을 보내고(`SentAnswer`: 새 글 주소 또는 거부 까닭), 거부는 버튼 옆 토스트로 보입니다. 새 창으로 열거나 스크립트가 없으면 예전처럼 `/copy` 화면입니다.
- `ArticleCopyService`가 `Article.copyOf`를 저장합니다(같은 작성자·제목·본문·형식·문서, 작성·수정 시각(복사를 마치는 동안 임시 `keepTimes`로 유지), 조회수, 추천 수; 새 스레드, 공지 아님). 추천 기록과 댓글을 복사하고(`ArticleRowsCopier`, 답글 구조 유지, 삭제된 댓글 포함) 트랜잭션 안에서 `ArticleCopiedEvent`를 냅니다: `AttachmentService`와 `EditorContentService`가 파일을 새 이름으로 복사(`AttachmentStore.duplicate`, 롤백하면 지움; 문서의 편집기 이미지 번호는 `RichDocuments.renumberImages`), `PollCopier`가 투표를 항목·참여와 함께 복사.
- 이동은 그다음 원글을 `ArticleService.remove`(`byAuthor=false`, 포인트 회수 없음)로 지웁니다. 답글이 있으면 거부(`requireNoReplies`; 복사는 그 글만 새 원글로). 원글 주소(`/boards/{code}/{id}`, GET)는 새 글로 301 이동합니다(V90 `article_moves` 옛 글→새 글·게시판, `ArticleMoves`; 다시 이동하면 예전 줄도 새 곳을 가리키고, 새 글이 지워지면 그 줄도 지워 404; `BoardErrorAdvice`가 글이 없을 때만 찾음). 알림·신고 링크도 이렇게 새 글로 갑니다. 원글의 댓글은 복사한 뒤 영속성 컨텍스트에서 떼어 원글 삭제와 겹치지 않게 합니다(`ArticleRowsCopier`).
- 설정 `board.copy_move_comment`(그룹 게시판, 기본 켬, 캐시 `javaboard.settings.cache-ttl`)가 켜져 있으면 `ArticleCopyNote`가 관리자 이름으로 "이 게시물은 … 게시판에서 복사/이동되었습니다." 댓글을 남깁니다. 저절로 달린 이 댓글은 `article_comments.is_note`(V116, `ArticleComment.note`)로 표시해 남의 댓글·답변으로도, 관리자가 쓴 댓글로도 세지 않습니다(사용자 결정 2026-12-22).
  - 글쓴이 쪽: 옮겨진 글을 지울 수 있고, Q&A의 포인트 바꾸기·30일 돌려주기와 1:1 문의의 답변 대기·수정은 안내 댓글이 없는 것과 같습니다. 답변으로 채택할 수 없습니다(409 "안내 댓글은 채택할 수 없습니다.").
  - 관리자 쪽: 내 댓글(웹·앱)과 회원 글·댓글 모아 보기, 회원순위, 나눔의 "댓글 N개 이상", 댓글 포인트(쓰기·지우기)에서 빠집니다.
  - 글의 댓글 수 "[N]"에는 들어갑니다. 관리자가 내용을 고치면 그때부터 보통 댓글입니다. V116 전에 달린 안내 댓글은 보통 댓글로 남습니다.
- 감사 `ARTICLE_COPY`/`ARTICLE_MOVE`(대상 게시판, `from=<code>/<id>`).
- 카테고리는 대상 게시판에 같은 이름이 있을 때만 따라갑니다("게시판 카테고리").
