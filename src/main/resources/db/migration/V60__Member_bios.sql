-- A member's own profile text (마이페이지 > 프로필): plain text, its length an administrator setting
-- (member.bio_max_length). is_public is the member's "프로필 공개" box. user_profiles.bio_shown is true only while the
-- profile is public and not empty, so the query that names authors already knows whether to offer "프로필 보기" and
-- nothing more is read for members without one.
CREATE TABLE member_bios (
    user_id BIGINT PRIMARY KEY,
    content TEXT NOT NULL,
    is_public BOOLEAN NOT NULL,
    created_at TIMESTAMP NOT NULL,
    updated_at TIMESTAMP NOT NULL,
    CONSTRAINT fk_member_bios_user FOREIGN KEY (user_id) REFERENCES users (id)
);

ALTER TABLE user_profiles ADD COLUMN bio_shown BOOLEAN DEFAULT FALSE NOT NULL;
