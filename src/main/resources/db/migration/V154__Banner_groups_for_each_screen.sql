-- A banner group is put in a place for each kind of screen apart (PC, PHONE, APP): one taken off computers stays on phones.
-- Groups keep what they show now: each place they have, on every screen that has the place.
ALTER TABLE banner_group_slots ADD COLUMN screen VARCHAR(10) DEFAULT 'PC' NOT NULL;
ALTER TABLE banner_group_slots DROP CONSTRAINT pk_banner_group_slots;
ALTER TABLE banner_group_slots ADD CONSTRAINT pk_banner_group_slots PRIMARY KEY (banner_group_id, slot, screen);

INSERT INTO banner_group_slots (banner_group_id, slot, screen)
SELECT banner_group_id, slot, 'PHONE' FROM banner_group_slots
WHERE slot IN ('HOME_TOP', 'HOME_COLUMN', 'BOARD_TOP', 'ARTICLE_TOP', 'COMMENTS_BOTTOM');

INSERT INTO banner_group_slots (banner_group_id, slot, screen)
SELECT banner_group_id, slot, 'APP' FROM banner_group_slots
WHERE screen = 'PC' AND slot IN ('HOME_TOP', 'BOARD_TOP', 'COMMENTS_BOTTOM');
