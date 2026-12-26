-- Which AI app a post or comment was written with, kept before AI apps may write at all (the MCP tools only read so
-- far), so that the first one written has it (사용자 요청 2026-12-27). For the system only: members never see it.
-- Null: written by the member on the web or in the app. The id of mcp_clients, without a foreign key: the tables are
-- large and partitioned, and an app that wrote is never deleted (has_written below).
ALTER TABLE articles ADD COLUMN mcp_client_id BIGINT;
ALTER TABLE article_comments ADD COLUMN mcp_client_id BIGINT;

-- The same in the log of what members do on boards: also says which AI app edited or deleted.
ALTER TABLE board_audit_logs ADD COLUMN mcp_client_id BIGINT;

-- An app that wrote stays when nobody is connected to it any more, so the records above keep its name.
ALTER TABLE mcp_clients ADD COLUMN has_written BOOLEAN DEFAULT FALSE NOT NULL;
