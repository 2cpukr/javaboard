-- A visitor's 상담 문의: the hash of the password they chose, to find, change or delete their own questions later
-- (with the contact they gave). Removed with the question (ArticleDeletingEvent, also the board's retention).
CREATE TABLE guest_inquiry_keys (
    article_id BIGINT PRIMARY KEY,
    password_hash VARCHAR(100) NOT NULL,
    created_at TIMESTAMP NOT NULL
);
