-- 사이트가 스스로 단 댓글(댓글 봇, article_comments.site_writer)은 이제 글의 댓글 수에 넣지 않는다. 이미 넣어 센 글만 다시 센다.
UPDATE articles SET comment_count = (
    SELECT COUNT(*) FROM article_comments c
    WHERE c.board_id = articles.board_id AND c.article_id = articles.id AND c.is_deleted = FALSE AND c.site_writer IS NULL)
WHERE id IN (SELECT article_id FROM article_comments WHERE is_deleted = FALSE AND site_writer IS NOT NULL);
