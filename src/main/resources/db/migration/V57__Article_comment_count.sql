-- How many comments of each post are not deleted, kept on the post so lists show it without counting comments on
-- every page. Writing a comment adds 1, deleting one takes 1 away, copying or moving a post counts its copy once.
-- Existing posts are counted here once.
ALTER TABLE articles ADD COLUMN comment_count INTEGER DEFAULT 0 NOT NULL;

UPDATE articles SET comment_count = (
    SELECT COUNT(*) FROM article_comments c
    WHERE c.board_id = articles.board_id AND c.article_id = articles.id AND c.is_deleted = FALSE)
WHERE id IN (SELECT article_id FROM article_comments WHERE is_deleted = FALSE);
