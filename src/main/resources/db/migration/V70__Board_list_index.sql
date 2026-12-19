-- A board's plain list (notices left out) in list order, from the index alone: (board_id, is_notice, thread_no,
-- reply_path) with the id, so a deep page (OFFSET of thousands) skips index entries without reading the posts, and
-- the page's rows are then read by id (BoardListPages). It also answers what idx_articles_notice (board_id,
-- is_notice) did, so that one goes. PostgreSQL syntax as in V11 (MySQL/MariaDB: DROP INDEX name ON table).
CREATE INDEX idx_articles_plain_list ON articles (board_id, is_notice, thread_no, reply_path, id);
DROP INDEX idx_articles_notice;
