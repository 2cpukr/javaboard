-- "메일 요청 기록" splits in two (사용자 결정 2027-01-01): 메일 요청 통계 (menu mail-request-stats) takes its place, and 메일
-- 요청 기록 (mail-requests, now a list to search) comes right below. Whoever could see the one sees both.
-- email_domain: the domain of the address, only of a mail that came back or could not be sent, so that domains people
-- make up can be found and blocked. Other requests, and those recorded before, have none; the address stays a hash.
ALTER TABLE mail_request_logs ADD COLUMN email_domain VARCHAR(100);

UPDATE admin_menu_positions SET sort_order = sort_order + 1
WHERE group_id = (SELECT group_id FROM (SELECT group_id FROM admin_menu_positions WHERE menu_key = 'mail-requests') home)
  AND sort_order >= (SELECT sort_order FROM (SELECT sort_order FROM admin_menu_positions WHERE menu_key = 'mail-requests') place);

INSERT INTO admin_menu_positions (menu_key, group_id, sort_order, created_at, updated_at)
SELECT 'mail-request-stats', group_id, sort_order - 1, updated_at, updated_at
FROM admin_menu_positions
WHERE menu_key = 'mail-requests' AND group_id IS NOT NULL;

INSERT INTO acl_policies (resource_type, resource_key, action, subject_type, subject_key, effect, priority, created_at)
SELECT resource_type, 'mail-request-stats', action, subject_type, subject_key, effect, priority, created_at
FROM acl_policies
WHERE resource_type = 'ADMIN_MENU' AND resource_key = 'mail-requests';
