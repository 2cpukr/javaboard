-- 중고장터: 판매중인 글만 보기, 내 글을 거래 상태로 거르기, 판매자가 완료한 거래 수는 글의 거래 상태(extra_1)로 찾음.
CREATE INDEX idx_articles_state ON articles (board_id, extra_1);

-- 새 알림 종류: 댓글을 단 중고장터 글의 거래가 끝남(TRADE_CLOSED). target_id = 글.
ALTER TABLE notifications DROP CONSTRAINT ck_notifications_type;
ALTER TABLE notifications ADD CONSTRAINT ck_notifications_type
    CHECK (notification_type IN ('MESSAGE', 'COMMENT', 'COMMENT_REPLY', 'ARTICLE_REPLY', 'POINT', 'AI_APP', 'MARKETING',
                                 'GIVEAWAY', 'LADDER', 'ANSWER_CHOSEN', 'INQUIRY', 'REPORT', 'POLL_CLOSED',
                                 'SITE_MESSAGE', 'MARKETING_CONSENT', 'NOTICE', 'POINT_GIFT', 'COLLECTION_PICKED', 'COLLECTION_TAKEDOWN',
                                 'TRADE_CLOSED'));
