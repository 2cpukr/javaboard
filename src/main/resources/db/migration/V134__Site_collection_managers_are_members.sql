-- The manager of a site collection works on the site itself (마이페이지 "사이트 모음"), not in the admin area (user decision
-- 2026-12-24): the admin menu "내 모음" is gone. A member made an administrator for that menu alone is a plain member
-- again and keeps the collection; other administrators lose the menu only.
UPDATE admin_users SET is_active = FALSE, otp_exempt = FALSE
 WHERE appointed = TRUE AND is_active = TRUE
   AND CONCAT('', id) IN (SELECT subject_key FROM acl_policies
        WHERE resource_type = 'ADMIN_MENU' AND subject_type = 'ADMIN' AND resource_key = 'my-collection')
   AND CONCAT('', id) NOT IN (SELECT subject_key FROM acl_policies
        WHERE resource_type = 'ADMIN_MENU' AND subject_type = 'ADMIN' AND resource_key <> 'my-collection');
DELETE FROM acl_policies WHERE resource_type = 'ADMIN_MENU' AND resource_key = 'my-collection';
DELETE FROM admin_menu_positions WHERE menu_key = 'my-collection';
