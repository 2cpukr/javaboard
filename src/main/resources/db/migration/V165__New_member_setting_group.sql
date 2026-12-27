-- What applies to new members only (the waits after signing up, the days a member counts as new and their limits) was
-- read together with everyone's limits in "작성 제한·금지어", so it gets its own group "새 회원" right after it, with the
-- days after signing up before a member may report or block from "신고·차단" (user decision 2026-12-27). New databases
-- start this way (SettingGroups). Values stay as they are; the moved settings come in the starting order. Settings an
-- administrator moved to another group, and a group they renamed, are left alone.
UPDATE site_setting_groups SET sort_order = sort_order + 1
WHERE sort_order > (SELECT place FROM (SELECT sort_order AS place FROM site_setting_groups WHERE name = '작성 제한·금지어') old_group);

INSERT INTO site_setting_groups (name, sort_order, created_at, updated_at)
SELECT '새 회원', old_group.sort_order + 1, old_group.updated_at, old_group.updated_at
FROM site_setting_groups old_group
WHERE old_group.name = '작성 제한·금지어'
  AND EXISTS (SELECT 1 FROM site_settings s WHERE s.group_id = old_group.id AND s.setting_key IN (
    'posting.article_wait', 'posting.comment_wait', 'posting.message_wait', 'posting.new_member_days',
    'posting.article_new_member_limits', 'posting.comment_new_member_limits', 'posting.new_member_message_daily_limit'))
  AND NOT EXISTS (SELECT 1 FROM site_setting_groups same WHERE same.name = '새 회원');

UPDATE site_settings SET group_id = (SELECT id FROM site_setting_groups WHERE name = '새 회원'),
    sort_order = CASE setting_key
        WHEN 'posting.article_wait' THEN 0
        WHEN 'posting.comment_wait' THEN 1
        WHEN 'posting.message_wait' THEN 2
        WHEN 'posting.new_member_days' THEN 5
        WHEN 'posting.article_new_member_limits' THEN 6
        WHEN 'posting.comment_new_member_limits' THEN 7
        WHEN 'posting.new_member_message_daily_limit' THEN 8
        ELSE sort_order END
WHERE setting_key IN (
    'posting.article_wait', 'posting.comment_wait', 'posting.message_wait', 'posting.new_member_days',
    'posting.article_new_member_limits', 'posting.comment_new_member_limits', 'posting.new_member_message_daily_limit')
  AND group_id = (SELECT id FROM site_setting_groups WHERE name = '작성 제한·금지어');

UPDATE site_settings SET group_id = (SELECT id FROM site_setting_groups WHERE name = '새 회원'),
    sort_order = CASE setting_key WHEN 'report.member_days' THEN 3 ELSE 4 END
WHERE setting_key IN ('report.member_days', 'block.member_days')
  AND group_id = (SELECT id FROM site_setting_groups WHERE name = '신고·차단')
  AND EXISTS (SELECT 1 FROM site_setting_groups WHERE name = '새 회원');
