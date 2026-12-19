-- 마케팅 발송 회수(관리자 "회수"): 끝났거나 중지한 알림·쪽지 발송이 보낸 것을 큐가 나중에 지웁니다. 관리자가 회수를 누른 시각
-- (recall_requested_at), 큐가 다 지운 시각(recalled_at), 지운 수(recalled_count). 회수 중에는 claimed_at으로 한 서버만 처리합니다.
-- 알림 발송은 notifications(notification_type 'MARKETING', target_id = 발송 id)로 찾으므로 그 색인을 더합니다(쪽지 발송의
-- 쪽지 알림도 target_id = 쪽지 id로 같은 색인을 씁니다).
ALTER TABLE marketing_campaigns ADD COLUMN recall_requested_at TIMESTAMP;
ALTER TABLE marketing_campaigns ADD COLUMN recalled_at TIMESTAMP;
ALTER TABLE marketing_campaigns ADD COLUMN recalled_count INT NOT NULL DEFAULT 0;

CREATE INDEX idx_notifications_target ON notifications (notification_type, target_id);
