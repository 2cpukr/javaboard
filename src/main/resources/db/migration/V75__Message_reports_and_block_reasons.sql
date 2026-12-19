-- Reporting a received message (target MESSAGE: no board or post, target_id is the message, target_author_id its
-- sender), administrators marking a report false (허위신고: a warning to the reporter, counted for a while by
-- ReportLimits), and an optional reason when a member blocks another (shown to administrators only).
ALTER TABLE board_reports ALTER COLUMN board_id DROP NOT NULL;
ALTER TABLE board_reports ALTER COLUMN article_id DROP NOT NULL;
ALTER TABLE board_reports DROP CONSTRAINT ck_board_reports_target;
ALTER TABLE board_reports ADD CONSTRAINT ck_board_reports_target CHECK (target_type IN ('ARTICLE', 'COMMENT', 'MESSAGE'));
ALTER TABLE board_reports ADD COLUMN false_at TIMESTAMP;
ALTER TABLE board_reports ADD COLUMN false_by BIGINT;

ALTER TABLE message_blocks ADD COLUMN reason VARCHAR(200);
