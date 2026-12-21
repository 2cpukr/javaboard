-- 새 알림 종류: 다른 회원이 포인트를 선물함(POINT_GIFT, target_id = 받은 사람의 포인트 내역 id, actor = 보낸 회원).
ALTER TABLE notifications DROP CONSTRAINT ck_notifications_type;
ALTER TABLE notifications ADD CONSTRAINT ck_notifications_type
    CHECK (notification_type IN ('MESSAGE', 'COMMENT', 'COMMENT_REPLY', 'ARTICLE_REPLY', 'POINT', 'AI_APP', 'MARKETING',
                                 'GIVEAWAY', 'LADDER', 'ANSWER_CHOSEN', 'INQUIRY', 'REPORT', 'POLL_CLOSED',
                                 'SITE_MESSAGE', 'MARKETING_CONSENT', 'NOTICE', 'POINT_GIFT'));
