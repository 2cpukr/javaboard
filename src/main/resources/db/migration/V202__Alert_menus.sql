-- Admin alerts leave 시스템 상태 for two menus (user decision 2026-12-31): 차단 알림 (those about blocking, in "차단") and
-- 시스템 알림 (the rest, right below 시스템 상태). A new database starts this way (@AdminMenu). On a site already arranged
-- 차단 알림 goes first in the group named "차단", or in the one 스로틀링 is in when no group has that name; 시스템 알림 goes
-- after 시스템 상태 in its group. Whoever could see or confirm the alerts on 시스템 상태 still can on both.
INSERT INTO admin_menu_positions (menu_key, group_id, sort_order, created_at, updated_at)
SELECT 'block-alerts', home.id,
       (SELECT COALESCE(MIN(other.sort_order), 1) - 1 FROM admin_menu_positions other WHERE other.group_id = home.id),
       home.updated_at, home.updated_at
FROM admin_menu_groups home
WHERE home.name = '차단'
   OR (home.id = (SELECT group_id FROM admin_menu_positions WHERE menu_key = 'rate-limits')
       AND NOT EXISTS (SELECT 1 FROM admin_menu_groups named WHERE named.name = '차단'));

UPDATE admin_menu_positions SET sort_order = sort_order + 1
WHERE group_id = (SELECT group_id FROM (SELECT group_id FROM admin_menu_positions WHERE menu_key = 'system-status') home)
  AND sort_order > (SELECT sort_order FROM (SELECT sort_order FROM admin_menu_positions WHERE menu_key = 'system-status') above);

INSERT INTO admin_menu_positions (menu_key, group_id, sort_order, created_at, updated_at)
SELECT 'system-alerts', group_id, sort_order + 1, updated_at, updated_at
FROM admin_menu_positions
WHERE menu_key = 'system-status' AND group_id IS NOT NULL;

INSERT INTO acl_policies (resource_type, resource_key, action, subject_type, subject_key, effect, priority, created_at)
SELECT rule.resource_type, menu.menu_key, rule.action, rule.subject_type, rule.subject_key, rule.effect, rule.priority, rule.created_at
FROM acl_policies rule
CROSS JOIN (SELECT 'block-alerts' AS menu_key UNION ALL SELECT 'system-alerts') menu
WHERE rule.resource_type = 'ADMIN_MENU' AND rule.resource_key = 'system-status';
