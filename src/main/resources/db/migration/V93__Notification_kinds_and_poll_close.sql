-- New notification kinds: a chosen Q&A answer (to its author), a new 상담 문의 and a new report (to the board's
-- managers), a poll that reached its end (to its author).
ALTER TABLE notifications DROP CONSTRAINT ck_notifications_type;
ALTER TABLE notifications ADD CONSTRAINT ck_notifications_type
    CHECK (notification_type IN ('MESSAGE', 'COMMENT', 'COMMENT_REPLY', 'ARTICLE_REPLY', 'POINT', 'AI_APP', 'MARKETING',
                                 'GIVEAWAY', 'LADDER', 'ANSWER_CHOSEN', 'INQUIRY', 'REPORT', 'POLL_CLOSED'));

-- Whether the poll's close was notified, so each close is told once (moving the end later sets it back; closing by hand sets it, the author needs no notice).
ALTER TABLE polls ADD COLUMN close_noticed BOOLEAN NOT NULL DEFAULT FALSE;
