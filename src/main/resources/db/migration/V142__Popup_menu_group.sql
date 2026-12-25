-- The popup menus leave the sidebar group they shared with the banners for their own group "팝업", right above it; what
-- stays is "배너" (user decision 2026-12-26). New databases start this way (@AdminMenu). Here a site already arranged
-- is changed only where a popup menu and a banner menu still share a group, whatever its name; a group an
-- administrator named keeps its name, and a group "팝업" that is already there is used where it is.
UPDATE admin_menu_groups SET sort_order = sort_order + 1
WHERE sort_order >= (SELECT place FROM (SELECT shared.sort_order AS place FROM admin_menu_groups shared
        JOIN admin_menu_positions popup ON popup.group_id = shared.id AND popup.menu_key = 'popups'
        WHERE EXISTS (SELECT 1 FROM admin_menu_positions banner
                WHERE banner.group_id = shared.id AND banner.menu_key = 'banners')) old_group)
  AND NOT EXISTS (SELECT 1 FROM (SELECT name FROM admin_menu_groups) same WHERE same.name = '팝업');

INSERT INTO admin_menu_groups (name, sort_order, created_at, updated_at)
SELECT '팝업', shared.sort_order - 1, shared.updated_at, shared.updated_at
FROM admin_menu_groups shared
JOIN admin_menu_positions popup ON popup.group_id = shared.id AND popup.menu_key = 'popups'
WHERE EXISTS (SELECT 1 FROM admin_menu_positions banner
        WHERE banner.group_id = shared.id AND banner.menu_key = 'banners')
  AND NOT EXISTS (SELECT 1 FROM admin_menu_groups same WHERE same.name = '팝업');

UPDATE admin_menu_positions SET group_id = (SELECT id FROM admin_menu_groups WHERE name = '팝업')
WHERE menu_key IN ('popups', 'popup-stats')
  AND group_id = (SELECT group_id FROM (SELECT group_id FROM admin_menu_positions WHERE menu_key = 'banners') banner)
  AND EXISTS (SELECT 1 FROM admin_menu_groups WHERE name = '팝업');

UPDATE admin_menu_groups SET name = '배너'
WHERE name = '배너 팝업'
  AND NOT EXISTS (SELECT 1 FROM (SELECT name FROM admin_menu_groups) same WHERE same.name = '배너');
