-- 공지 발송(관리자 메뉴 "마케팅·공지 발송"): 발송의 종류(kind)가 MARKETING(마케팅 소식, 동의한 회원만, 공통 아래 문구·수신거부)
-- 이거나 NOTICE(공지, 대상의 모든 ACTIVE 회원, 수신거부 없음, 알림·쪽지만)입니다. expires_at은 공지의 유효기간이 끝나는 때
-- (관리자가 고른 날의 다음 날 0시, 서비스 시간대)이며, 그때가 지나면 큐가 그 공지의 알림·쪽지를 회원에게서 지웁니다(회수와 같음).
ALTER TABLE marketing_campaigns ADD COLUMN kind VARCHAR(10) NOT NULL DEFAULT 'MARKETING';
ALTER TABLE marketing_campaigns ADD COLUMN expires_at TIMESTAMP;
ALTER TABLE marketing_campaigns ADD CONSTRAINT ck_marketing_campaigns_kind CHECK (kind IN ('MARKETING', 'NOTICE'));

-- 새 알림 종류: 사이트가 보낸 공지(NOTICE, target_id = 발송 id).
ALTER TABLE notifications DROP CONSTRAINT ck_notifications_type;
ALTER TABLE notifications ADD CONSTRAINT ck_notifications_type
    CHECK (notification_type IN ('MESSAGE', 'COMMENT', 'COMMENT_REPLY', 'ARTICLE_REPLY', 'POINT', 'AI_APP', 'MARKETING',
                                 'GIVEAWAY', 'LADDER', 'ANSWER_CHOSEN', 'INQUIRY', 'REPORT', 'POLL_CLOSED',
                                 'SITE_MESSAGE', 'MARKETING_CONSENT', 'NOTICE'));
