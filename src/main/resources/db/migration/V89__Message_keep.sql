-- 쪽지 보관(설계 검토 04 S08): 쪽지는 보관 기간(message.retention_months, 기본 24개월)이 지나면 각자의 쪽지함에서
-- 지워지고, 회원이 보관한 쪽지는 그 회원 쪽에서 지워지지 않습니다. 보낸 사람·받은 사람이 따로 보관합니다.
ALTER TABLE messages ADD COLUMN sender_kept BOOLEAN NOT NULL DEFAULT FALSE;
ALTER TABLE messages ADD COLUMN receiver_kept BOOLEAN NOT NULL DEFAULT FALSE;

-- 보관 기간 정리는 오래된 쪽지부터 찾습니다(created_at은 id와 함께 늘어남).
CREATE INDEX idx_messages_created ON messages (created_at);
