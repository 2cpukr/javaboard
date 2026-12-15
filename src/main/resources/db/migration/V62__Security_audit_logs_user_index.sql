-- 최근 로그인 기록(마이페이지): a member's own sign-ins and failed attempts, newest first.
-- Failed sign-ins now name the account they were tried on (user_id), when that account exists.
CREATE INDEX idx_security_audit_logs_user ON security_audit_logs (user_id, created_at);
