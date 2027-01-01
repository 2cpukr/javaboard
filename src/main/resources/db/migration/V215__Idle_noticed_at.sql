-- 오래 안 온 회원에게 곧 정리한다고 알린 때(docs/features/02-idle-members.md). 그 뒤에 한 번이라도 오면 뜻이 없다.
ALTER TABLE users ADD COLUMN idle_noticed_at TIMESTAMP;
