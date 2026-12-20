-- 사이트가 보내는 쪽지(마케팅 소식, 마케팅 동의 2년 안내): 보낸 회원 없이(sender_id NULL) 사이트 이름으로 보이고
-- 답장·차단·신고를 받지 않습니다. sender_id가 NULL인 다른 쪽지는 보낸 회원이 완전 삭제된 것입니다.
ALTER TABLE messages ADD COLUMN from_site BOOLEAN NOT NULL DEFAULT FALSE;

-- 마케팅 정보 수신 동의(consent_type 'marketing' 행)의 2년 안내를 마지막으로 보낸 때(매월 15일, 같은 달에 두 번 보내지 않음).
ALTER TABLE user_consents ADD COLUMN noticed_at TIMESTAMP;

-- 새 알림 종류: 사이트가 보낸 쪽지(SITE_MESSAGE), 마케팅 정보 수신 동의 2년 안내(MARKETING_CONSENT).
ALTER TABLE notifications DROP CONSTRAINT ck_notifications_type;
ALTER TABLE notifications ADD CONSTRAINT ck_notifications_type
    CHECK (notification_type IN ('MESSAGE', 'COMMENT', 'COMMENT_REPLY', 'ARTICLE_REPLY', 'POINT', 'AI_APP', 'MARKETING',
                                 'GIVEAWAY', 'LADDER', 'ANSWER_CHOSEN', 'INQUIRY', 'REPORT', 'POLL_CLOSED',
                                 'SITE_MESSAGE', 'MARKETING_CONSENT'));
