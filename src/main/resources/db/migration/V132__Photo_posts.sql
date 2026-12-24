-- "사진 글만 보기" of a board's list (docs/features/05-photo-posts.md): off unless the board turns it on.
ALTER TABLE boards ADD COLUMN photo_filter BOOLEAN DEFAULT FALSE NOT NULL;

-- Whether the post has a picture (an image attachment or a web editor image), kept when it is saved, so a list never looks
-- through the files. Added to the parent table, so every partition gets it.
ALTER TABLE articles ADD COLUMN has_photo BOOLEAN DEFAULT FALSE NOT NULL;
UPDATE articles SET has_photo = TRUE
WHERE EXISTS (SELECT 1 FROM article_attachments f WHERE f.board_id = articles.board_id AND f.article_id = articles.id AND f.image_type IS NOT NULL)
   OR EXISTS (SELECT 1 FROM editor_images i WHERE i.board_id = articles.board_id AND i.article_id = articles.id);
-- The list of the posts with a picture and its count.
CREATE INDEX idx_articles_photo ON articles (board_id, has_photo, thread_no, reply_path);
