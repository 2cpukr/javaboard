-- The comment left on a copied or moved post saying where it came from (site setting board.copy_move_comment) is the
-- site's note, not another member's comment or an answer: it must not keep the author from deleting the post, count as
-- the answer of a question or an inquiry, or keep a question's points. Comments already here are taken as members' own.
ALTER TABLE article_comments ADD COLUMN is_note BOOLEAN NOT NULL DEFAULT FALSE;
