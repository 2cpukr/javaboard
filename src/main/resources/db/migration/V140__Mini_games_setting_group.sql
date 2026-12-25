-- The settings group "출석·미니 게임" had grown long, so the mini games (snail race, comment bot) get their own group
-- right after it and the rest is "출석체크" (user decision 2026-12-25). New databases start this way (SettingGroups).
-- Here a site that already has the group is split: values and the order within each part stay as they are. Settings an
-- administrator moved to another group, and a group they renamed, are left alone.
UPDATE site_setting_groups SET sort_order = sort_order + 1
WHERE sort_order > (SELECT place FROM (SELECT sort_order AS place FROM site_setting_groups WHERE name = '출석·미니 게임') old_group);

INSERT INTO site_setting_groups (name, sort_order, created_at, updated_at)
SELECT '미니 게임', old_group.sort_order + 1, old_group.updated_at, old_group.updated_at
FROM site_setting_groups old_group
WHERE old_group.name = '출석·미니 게임'
  AND EXISTS (SELECT 1 FROM site_settings s WHERE s.group_id = old_group.id AND s.setting_key LIKE 'minigame.%')
  AND NOT EXISTS (SELECT 1 FROM site_setting_groups same WHERE same.name = '미니 게임');

UPDATE site_settings SET group_id = (SELECT id FROM site_setting_groups WHERE name = '미니 게임')
WHERE setting_key LIKE 'minigame.%'
  AND group_id = (SELECT id FROM site_setting_groups WHERE name = '출석·미니 게임');

UPDATE site_setting_groups SET name = '출석체크'
WHERE name = '출석·미니 게임'
  AND NOT EXISTS (SELECT 1 FROM (SELECT name FROM site_setting_groups) same WHERE same.name = '출석체크');
