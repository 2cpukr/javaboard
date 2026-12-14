-- PostgreSQL only (H2 skips it). Search looks for each word with lower(column) LIKE '%word%' (V35). pg_trgm cannot
-- use its index for a word of one or two letters, so a two-letter Korean word ("자바") read every post and comment
-- (1-3 s a search, all of the database under load). pg_bigm indexes pairs of letters and serves LIKE for words of
-- any length, at less than half the size of the pg_trgm indexes, which it then replaces.
--
-- pg_bigm is not part of PostgreSQL: it is installed with the server (package postgresql-<version>-pg-bigm or built
-- from source) and, not being a trusted extension, created by a superuser (CREATE EXTENSION pg_bigm). This migration
-- creates it when the account may, uses it when it is there, and otherwise changes nothing: search stays as it was.
-- Created later, scripts/search-bigram-indexes.sql builds the indexes (INSTALL.md). Safe to run again.
DO $$
DECLARE
    ops text;
BEGIN
    IF NOT EXISTS (SELECT 1 FROM pg_extension WHERE extname = 'pg_bigm') THEN
        IF EXISTS (SELECT 1 FROM pg_available_extensions WHERE name = 'pg_bigm')
                AND (SELECT rolsuper FROM pg_roles WHERE rolname = current_user) THEN
            CREATE EXTENSION pg_bigm;
        ELSE
            RAISE NOTICE 'pg_bigm is not installed: search keeps the pg_trgm indexes (see INSTALL.md)';
            RETURN;
        END IF;
    END IF;
    ops := (SELECT quote_ident(n.nspname) || '.gin_bigm_ops'
            FROM pg_extension e JOIN pg_namespace n ON n.oid = e.extnamespace WHERE e.extname = 'pg_bigm');
    EXECUTE 'CREATE INDEX IF NOT EXISTS idx_articles_title_bigm ON articles USING gin (lower(title) ' || ops || ')';
    EXECUTE 'CREATE INDEX IF NOT EXISTS idx_articles_content_bigm ON articles USING gin (lower(content) ' || ops || ')';
    EXECUTE 'CREATE INDEX IF NOT EXISTS idx_article_comments_content_bigm ON article_comments USING gin (lower(content) '
            || ops || ')';
    DROP INDEX IF EXISTS idx_articles_title_trgm;
    DROP INDEX IF EXISTS idx_articles_content_trgm;
    DROP INDEX IF EXISTS idx_article_comments_content_trgm;
END;
$$;
