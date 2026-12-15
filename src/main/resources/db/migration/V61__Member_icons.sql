-- A member's nickname icon (마이페이지 > 닉네임 아이콘), shown instead of the nickname while administrators switch icons
-- on (site setting member.icon_enabled): the name of a PNG made from the upload, kept with the member level icons
-- (served at /level-icons/<name>; the name changes with every upload, so browsers may keep it). NULL for none. Read
-- with the author's name, so members without one cost nothing more.
ALTER TABLE user_profiles ADD COLUMN icon_file VARCHAR(40);
