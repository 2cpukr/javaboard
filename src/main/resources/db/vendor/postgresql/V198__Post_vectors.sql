-- PostgreSQL only (H2 skips it). What the posts of the boards with "AI 답 보기" mean, as numbers an AI made of them
-- (docs/features/05-ai-answers.md), so that a post in other words than the search's is found too.
--
-- The type of the numbers comes with the extension pgvector (0.7 or later), which is installed with the server (package
-- postgresql-<version>-pgvector). This migration makes the extension when the account may and the table when it is there,
-- and otherwise changes nothing: posts are then found by words alone. Installed later, this
-- file is run once more by hand (INSTALL.md). Safe to run again.
--
-- 1024 numbers: what text-embedding-3-small is asked for, and what bge-m3 and Qwen3-Embedding-0.6B give.
-- No index over the numbers: an exact look over one board of 100,000 posts takes a fraction of a second, and a
-- search that goes by an index first and leaves out secret posts after it finds too few.
DO $$
DECLARE
    type_name text;
BEGIN
    IF NOT EXISTS (SELECT 1 FROM pg_extension WHERE extname = 'vector') THEN
        IF EXISTS (SELECT 1 FROM pg_available_extensions WHERE name = 'vector') THEN
            BEGIN
                CREATE EXTENSION vector;
            EXCEPTION WHEN insufficient_privilege THEN
                RAISE NOTICE 'pgvector is there but this account may not turn it on (see INSTALL.md)';
                RETURN;
            END;
        ELSE
            RAISE NOTICE 'pgvector is not installed: posts are found by words alone (see INSTALL.md)';
            RETURN;
        END IF;
    END IF;
    type_name := (SELECT quote_ident(n.nspname) || '.halfvec' FROM pg_type t JOIN pg_namespace n ON n.oid = t.typnamespace
                  WHERE t.typname = 'halfvec');
    IF type_name IS NULL THEN
        RAISE NOTICE 'pgvector is older than 0.7: posts are found by words alone (see INSTALL.md)';
        RETURN;
    END IF;
    IF to_regclass('post_vectors') IS NULL THEN
        EXECUTE 'CREATE TABLE post_vectors (
            article_id BIGINT PRIMARY KEY,
            board_id BIGINT NOT NULL,
            model VARCHAR(100) NOT NULL,
            post_updated_at TIMESTAMP NOT NULL,
            meaning ' || type_name || '(1024) NOT NULL)';
        -- In the row itself: every search reads them.
        ALTER TABLE post_vectors ALTER COLUMN meaning SET STORAGE PLAIN;
        CREATE INDEX idx_post_vectors_board ON post_vectors (board_id);
        -- Made by a superuser by hand, it still belongs to the account the site uses.
        EXECUTE 'ALTER TABLE post_vectors OWNER TO '
            || (SELECT quote_ident(tableowner) FROM pg_tables WHERE schemaname = current_schema() AND tablename = 'articles');
    END IF;
END
$$;
