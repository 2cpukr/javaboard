-- Who removed a post from the popular posts is in the admin audit log (POPULAR_ARTICLE_BLOCK); the column only
-- repeated it and was never read, so it goes with its foreign key.
ALTER TABLE popular_articles DROP CONSTRAINT fk_popular_articles_blocked_by;
ALTER TABLE popular_articles DROP COLUMN blocked_by;
