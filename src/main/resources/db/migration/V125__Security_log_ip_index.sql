-- The security log searched by a whole IP address (AuditLogReader) reads that address's rows only, newest first, not a
-- year of sign-ins.
CREATE INDEX idx_security_audit_logs_ip ON security_audit_logs (ip_address, created_at);
