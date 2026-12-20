-- Look-alike nicknames (docs/FEATURES.md "닉네임 흉내 막기"): what a nickname is compared by, so a nickname that only
-- reads the same as another member's (upper/lower case, full-width letters, spaces, hidden characters) is taken too.
-- Written by the application with the nickname (NicknameLook.key); rows from before get theirs when the application
-- starts (NicknameKeyInitializer), and a row whose key another already has keeps NULL.
ALTER TABLE user_profiles ADD COLUMN nickname_key VARCHAR(255);
ALTER TABLE user_profiles ADD CONSTRAINT uq_user_profiles_nickname_key UNIQUE (nickname_key);
