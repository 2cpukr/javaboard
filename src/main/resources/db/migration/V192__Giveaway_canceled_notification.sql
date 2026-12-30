-- 알림 종류: 신청한 추첨이 취소됨 (docs/features/05-giveaways.md).
ALTER TABLE notifications DROP CONSTRAINT ck_notifications_type;
ALTER TABLE notifications ADD CONSTRAINT ck_notifications_type
    CHECK (notification_type IN ('MESSAGE', 'COMMENT', 'COMMENT_REPLY', 'ARTICLE_REPLY', 'POINT', 'AI_APP', 'MARKETING',
                                 'GIVEAWAY', 'LADDER', 'ANSWER_CHOSEN', 'INQUIRY', 'REPORT', 'POLL_CLOSED',
                                 'SITE_MESSAGE', 'MARKETING_CONSENT', 'NOTICE', 'POINT_GIFT', 'COLLECTION_PICKED', 'COLLECTION_TAKEDOWN',
                                 'TRADE_CLOSED', 'AI_WRITE', 'POST_CLOSED', 'POST_REOPENED', 'GIVEAWAY_CANCELED'));
