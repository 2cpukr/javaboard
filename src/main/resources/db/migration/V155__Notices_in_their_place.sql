-- A board's list keeps its notices in their place among the posts, so the list's order no longer starts with is_notice:
-- (board_id, thread_no, reply_path) with the id, for the ids of a deep page from the index alone (BoardListPages), in
-- place of V9's idx_articles_list; and one category's posts in list order. idx_articles_plain_list (V70) still finds a
-- board's notices. PostgreSQL syntax as in V11 (MySQL/MariaDB: DROP INDEX name ON table).
CREATE INDEX idx_articles_order ON articles (board_id, thread_no, reply_path, id);
DROP INDEX idx_articles_list;
CREATE INDEX idx_articles_category_order ON articles (category_id, board_id, thread_no, reply_path);
DROP INDEX idx_articles_category;
