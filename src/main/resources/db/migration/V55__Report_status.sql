-- Handling reports (신고 처리): each report has a status, OPEN (미처리, new reports), DONE (처리 완료: deleted, warned or
-- whatever was needed), NO_ACTION (조치 불필요: nothing wrong) or ON_HOLD (보류: decided later), and who set it last
-- and when (handled_by, handled_at; NULL until someone does). Administrators with the reports menu and the board's
-- managers set it; setting one sets every report of the same post or comment, and a report that arrives later starts
-- OPEN again. A purged member's handled_by is set to NULL. Times are written by the application in the storage time zone.
ALTER TABLE board_reports ADD COLUMN status VARCHAR(10) DEFAULT 'OPEN' NOT NULL;
ALTER TABLE board_reports ADD COLUMN handled_by BIGINT;
ALTER TABLE board_reports ADD COLUMN handled_at TIMESTAMP;
ALTER TABLE board_reports ADD CONSTRAINT ck_board_reports_status CHECK (status IN ('OPEN', 'DONE', 'NO_ACTION', 'ON_HOLD'));
ALTER TABLE board_reports ADD CONSTRAINT fk_board_reports_handled_by FOREIGN KEY (handled_by) REFERENCES users (id);

-- The reports of one status, newest first, of all boards or one board; setting a status for one post or comment; a
-- member's handled reports (purging a member).
CREATE INDEX idx_board_reports_status ON board_reports (status, created_at);
CREATE INDEX idx_board_reports_board_status ON board_reports (board_id, status, created_at);
CREATE INDEX idx_board_reports_target ON board_reports (target_type, target_id);
CREATE INDEX idx_board_reports_handled_by ON board_reports (handled_by);
