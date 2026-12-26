-- What AI apps wrote is listed newest first (관리자 AI로 쓴 글·댓글), out of tables where nearly every row was written by a
-- person: only the rows an app wrote are in these indexes (V159 mcp_client_id), so other posts cost nothing.
CREATE INDEX idx_articles_ai_app ON articles (id) WHERE mcp_client_id IS NOT NULL;
CREATE INDEX idx_article_comments_ai_app ON article_comments (id) WHERE mcp_client_id IS NOT NULL;
