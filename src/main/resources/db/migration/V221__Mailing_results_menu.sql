-- "마케팅·공지 발송" splits in two (사용자 결정 2027-01-02): 마케팅·공지 발송 (menu marketing) is where mailings are written, and
-- 발송 결과·통계 (marketing-stats) comes right below. Whoever could see the one sees both.
-- HALTED: not sent (further) because the site no longer asks for marketing consent; STOPPED is now only 중지 by an administrator.
ALTER TABLE marketing_campaigns DROP CONSTRAINT ck_marketing_campaigns_status;
ALTER TABLE marketing_campaigns ADD CONSTRAINT ck_marketing_campaigns_status
    CHECK (status IN ('SCHEDULED', 'SENDING', 'DONE', 'CANCELED', 'STOPPED', 'HALTED'));

UPDATE admin_menu_positions SET sort_order = sort_order + 1
WHERE group_id = (SELECT group_id FROM (SELECT group_id FROM admin_menu_positions WHERE menu_key = 'marketing') home)
  AND sort_order > (SELECT sort_order FROM (SELECT sort_order FROM admin_menu_positions WHERE menu_key = 'marketing') place);

INSERT INTO admin_menu_positions (menu_key, group_id, sort_order, created_at, updated_at)
SELECT 'marketing-stats', group_id, sort_order + 1, updated_at, updated_at
FROM admin_menu_positions
WHERE menu_key = 'marketing' AND group_id IS NOT NULL;

INSERT INTO acl_policies (resource_type, resource_key, action, subject_type, subject_key, effect, priority, created_at)
SELECT resource_type, 'marketing-stats', action, subject_type, subject_key, effect, priority, created_at
FROM acl_policies
WHERE resource_type = 'ADMIN_MENU' AND resource_key = 'marketing';
