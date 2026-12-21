# 비밀글 (Secret posts)

- V39 `boards.secret_mode`, `articles.is_secret`, `article_comments.is_secret`; `domain/board/SecretMode`, `service/board/SecretAccess`. 게시판마다 안 씀(`OFF`, 기본), 작성자 선택(`OPTIONAL`: 글쓰기·수정의 "비밀글"과 새 댓글·답글의 "비밀 댓글" 체크, `.secret-choice`/`.comment-secret-choice`), 항상 비밀글(`ALWAYS`: 새 글·댓글 모두, `.secret-always` 안내).
- 원칙 "내 것만 본다": 쓴 사람 본인, 관리자 계정, 그 게시판 MANAGE만 봅니다. 원글 작성자도 남의 비밀 댓글은 못 보고, 답글은 원글의 비밀 여부를 따르지 않습니다. 공지도 비밀일 수 있습니다(항상 비밀글 게시판의 공지는 비밀이 되지 않고, 관리자가 잠글 수는 있음).
- 목록·홈 위젯은 제목과 🔒(`fragments/board :: secretMark`, `ArticleRow.secret`)를 보이되 그림은 없습니다(갤러리는 빈 그림). 열면 포인트 차감 전에 403 "비밀글입니다. 쓴 사람과 관리자만 볼 수 있습니다."(`ArticleQueryService.findVisible` — `ArticleReading.open`이라 모든 첨부와, 추천·투표·스크랩·신고·답글도 이것을 씀; 답글 폼은 입력 오류로 다시 보일 때도 먼저 확인). 볼 수 없는 댓글은 "비밀 댓글입니다."(`.comment-secret`, `CommentView.hidden`)만, 답글·신고 불가, 알림도 같은 문구. 비밀글의 편집기 이미지는 글을 따릅니다(`EditorImageService.send`).
- 게시판·사이트 검색은 남의 비밀글을 빼고 보이는 댓글로만 찾습니다(`ArticleTextMatch.visibleTo(viewerId, moderator, 모든 글을 보여 주는 게시판 id)` — 게시판 표를 조인하지 않음, 댓글 쪽 조건; 게시판 검색은 MANAGE, 사이트 검색은 관리자가 모두 봄).
- 징계용 전환(설정과 관계없이, 수정으로 치지 않음 — 수정 시각 그대로, 일괄 갱신): 게시판 관리자와 관리자 계정은 글의 "비밀글로"/"비밀글 해제"(`POST /boards/{code}/{id}/secret`, `ARTICLE_SECRET`), 댓글의 "비밀로"/"비밀 해제"(`POST /boards/{code}/{id}/comments/{commentId}/secret`, `COMMENT_SECRET`, OPTIONAL 게시판은 댓글 작성자도). 관리자는 게시판 관리 → 공지 목록의 비밀글 칸으로도(`PUT /api/admin/boards/{id}/articles/{articleId}/secret`, `BOARD_SECRET_UPDATE`).
- OPTIONAL 게시판에서 작성자가 글을 고치면 폼 값으로 다시 정해지므로 관리자가 잠근 글을 작성자가 풀 수 있습니다(누가 잠갔는지 기록하지 않음). 설정을 끄면 기존 비밀은 그대로, 복사·이동도 유지합니다.
