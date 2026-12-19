-- A member's signature, kept apart from the profile text (gnuboard style): the profile (member_bios.content) is shown
-- only when someone opens "프로필 보기" from the member's name; the signature is shown under each of their posts.
-- Plain text, its length a site setting (member.signature_max_length). user_profiles.signature_shown is true while the
-- signature is not empty, so the query that names a post's author already knows whether to read it.
ALTER TABLE member_bios ADD COLUMN signature TEXT DEFAULT '' NOT NULL;
ALTER TABLE user_profiles ADD COLUMN signature_shown BOOLEAN DEFAULT FALSE NOT NULL;
