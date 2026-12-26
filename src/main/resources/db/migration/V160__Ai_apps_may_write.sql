-- AI apps writing posts and comments for a member (사용자 결정 2026-12-27: published at once, built switched off).
-- Three yeses are needed besides the site setting (mcp.member_write_enabled): the member's when connecting the app, the
-- administrators' for the board, and the board's own permissions. What is connected or open already stays read only.
ALTER TABLE mcp_auth_codes ADD COLUMN write_allowed BOOLEAN DEFAULT FALSE NOT NULL;
ALTER TABLE app_sessions ADD COLUMN mcp_write BOOLEAN DEFAULT FALSE NOT NULL;
ALTER TABLE boards ADD COLUMN mcp_writable BOOLEAN DEFAULT FALSE NOT NULL;

-- 새 알림 종류: AI 앱이 회원의 이름으로 글이나 댓글을 올림(AI_WRITE). target_id = 글.
ALTER TABLE notifications DROP CONSTRAINT ck_notifications_type;
ALTER TABLE notifications ADD CONSTRAINT ck_notifications_type
    CHECK (notification_type IN ('MESSAGE', 'COMMENT', 'COMMENT_REPLY', 'ARTICLE_REPLY', 'POINT', 'AI_APP', 'MARKETING',
                                 'GIVEAWAY', 'LADDER', 'ANSWER_CHOSEN', 'INQUIRY', 'REPORT', 'POLL_CLOSED',
                                 'SITE_MESSAGE', 'MARKETING_CONSENT', 'NOTICE', 'POINT_GIFT', 'COLLECTION_PICKED', 'COLLECTION_TAKEDOWN',
                                 'TRADE_CLOSED', 'AI_WRITE'));
