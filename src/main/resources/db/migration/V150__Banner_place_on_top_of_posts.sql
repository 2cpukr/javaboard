-- The place above a board was on the list and on every post at once. It is the list's now, and a post has its own: groups,
-- places switched off, those that show the first banner only and mouse effects are copied, so the site shows what it did.
INSERT INTO banner_group_slots (banner_group_id, slot)
SELECT banner_group_id, 'ARTICLE_TOP' FROM banner_group_slots WHERE slot = 'BOARD_TOP';

UPDATE site_settings SET setting_value = REPLACE(setting_value, 'BOARD_TOP', 'BOARD_TOP,ARTICLE_TOP')
WHERE setting_key IN ('banner.slots_off', 'banner.slots_fixed');

UPDATE site_settings SET setting_value = REPLACE(REPLACE(REPLACE(setting_value,
        'BOARD_TOP=lift', 'BOARD_TOP=lift,ARTICLE_TOP=lift'),
        'BOARD_TOP=zoom', 'BOARD_TOP=zoom,ARTICLE_TOP=zoom'),
        'BOARD_TOP=edge', 'BOARD_TOP=edge,ARTICLE_TOP=edge')
WHERE setting_key = 'banner.hover_effects';
