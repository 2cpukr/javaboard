-- Why an administrator blocked a member and until when (회원 관리 "차단"; 사용자 결정 2026-12-23): one row while the member
-- is blocked (users.status = 'BLOCKED'), read only on the admin member list and deleted once the block is lifted, by an
-- administrator or by the server after expires_at (the end of the last blocked day; NULL: no end). Members blocked
-- before have no row: no reason, no end.
CREATE TABLE member_suspensions (
    user_id BIGINT PRIMARY KEY,
    reason VARCHAR(255) NOT NULL,
    expires_at TIMESTAMP,
    created_at TIMESTAMP NOT NULL,
    updated_at TIMESTAMP NOT NULL,
    CONSTRAINT fk_member_suspensions_user FOREIGN KEY (user_id) REFERENCES users (id)
);

CREATE INDEX idx_member_suspensions_expires ON member_suspensions (expires_at);
