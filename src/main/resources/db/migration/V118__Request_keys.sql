-- What a member's request sent with an Idempotency-Key header was answered, so the same request sent again (the app
-- got no answer: a lost connection, a slow server) gets that answer instead of writing the post, the comment or the
-- points a second time. Written in the same transaction as the work and deleted a day later.
CREATE TABLE request_keys (
    user_id BIGINT NOT NULL,
    request_key VARCHAR(64) NOT NULL,
    request VARCHAR(200) NOT NULL,
    answer VARCHAR(1000),
    created_at TIMESTAMP NOT NULL,
    CONSTRAINT pk_request_keys PRIMARY KEY (user_id, request_key),
    CONSTRAINT fk_request_keys_user FOREIGN KEY (user_id) REFERENCES users (id) ON DELETE CASCADE
);
CREATE INDEX idx_request_keys_created_at ON request_keys (created_at);
