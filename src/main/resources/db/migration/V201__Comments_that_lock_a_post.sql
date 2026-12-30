-- 글쓴이가 자기 글을 수정·삭제하지 못하게 되는 다른 회원의 댓글 수(docs/features/05-secret-posts.md). 0이면 막지 않는다.
-- 수정은 지금 "댓글이 달리면 수정 막기"를 켠 게시판만 1, 삭제는 지금까지처럼 모든 게시판이 1이다.
ALTER TABLE boards ADD COLUMN edit_lock_comments INTEGER DEFAULT 0 NOT NULL;
ALTER TABLE boards ADD COLUMN delete_lock_comments INTEGER DEFAULT 1 NOT NULL;
UPDATE boards SET edit_lock_comments = 1 WHERE lock_answered_posts = TRUE;
ALTER TABLE boards DROP COLUMN lock_answered_posts;
