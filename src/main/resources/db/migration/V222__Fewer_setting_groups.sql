-- The settings screen had 27 groups, and seven of them (AI, 출석체크, 미니 게임, 약관·마케팅, 봇 차단, MCP, 긴급 알림) held nothing
-- to change there: their settings are changed on the feature's own screen. They come together in "다른 화면의 설정", last; three
-- groups get a name that says what is in them; what the server does (연결, 검색, 사본) is together in "서버·DB"; and "알림" is gone
-- (user decision 2027-01-02). New databases start this way (SettingGroups). Values stay as they are. Settings an administrator
-- moved to another group, and groups they renamed, are left alone.
UPDATE site_setting_groups SET name = '글·댓글·검색'
WHERE name = '게시판·검색' AND NOT EXISTS (SELECT 1 FROM (SELECT name FROM site_setting_groups) same WHERE same.name = '글·댓글·검색');
UPDATE site_setting_groups SET name = '보관 기간'
WHERE name = '로그 보관' AND NOT EXISTS (SELECT 1 FROM (SELECT name FROM site_setting_groups) same WHERE same.name = '보관 기간');
UPDATE site_setting_groups SET name = '서버·DB'
WHERE name = 'DB' AND NOT EXISTS (SELECT 1 FROM (SELECT name FROM site_setting_groups) same WHERE same.name = '서버·DB');

-- Their places in the group: after what is in it already.
UPDATE site_settings SET group_id = (SELECT id FROM site_setting_groups WHERE name = '서버·DB'),
    sort_order = CASE setting_key WHEN 'traffic.visitor_cache_seconds' THEN 1001 WHEN 'traffic.busy_visitor_cache_seconds' THEN 1002 WHEN 'traffic.busy_concurrent_searches' THEN 1004 ELSE sort_order END
WHERE setting_key IN ('traffic.visitor_cache_seconds', 'traffic.busy_visitor_cache_seconds', 'traffic.busy_concurrent_searches')
  AND group_id = (SELECT id FROM site_setting_groups WHERE name = '스로틀링')
  AND EXISTS (SELECT 1 FROM site_setting_groups WHERE name = '서버·DB');
UPDATE site_settings SET group_id = (SELECT id FROM site_setting_groups WHERE name = '서버·DB'),
    sort_order = CASE setting_key WHEN 'search.concurrent_limit' THEN 1003 WHEN 'board.count_cache_minutes' THEN 1006 ELSE sort_order END
WHERE setting_key IN ('search.concurrent_limit', 'board.count_cache_minutes')
  AND group_id = (SELECT id FROM site_setting_groups WHERE name = '글·댓글·검색')
  AND EXISTS (SELECT 1 FROM site_setting_groups WHERE name = '서버·DB');
UPDATE site_settings SET group_id = (SELECT id FROM site_setting_groups WHERE name = '서버·DB'),
    sort_order = CASE setting_key WHEN 'attachment.thumbnail_concurrency' THEN 1005 ELSE sort_order END
WHERE setting_key IN ('attachment.thumbnail_concurrency')
  AND group_id = (SELECT id FROM site_setting_groups WHERE name = '첨부·이미지')
  AND EXISTS (SELECT 1 FROM site_setting_groups WHERE name = '서버·DB');
UPDATE site_settings SET group_id = (SELECT id FROM site_setting_groups WHERE name = '서버·DB'),
    sort_order = CASE setting_key WHEN 'member.unread_sync_hours' THEN 1007 ELSE sort_order END
WHERE setting_key IN ('member.unread_sync_hours')
  AND group_id = (SELECT id FROM site_setting_groups WHERE name = '알림')
  AND EXISTS (SELECT 1 FROM site_setting_groups WHERE name = '서버·DB');
UPDATE site_settings SET group_id = (SELECT id FROM site_setting_groups WHERE name = '보관 기간'),
    sort_order = 1001
WHERE setting_key = 'notification.retention_days'
  AND group_id = (SELECT id FROM site_setting_groups WHERE name = '알림')
  AND EXISTS (SELECT 1 FROM site_setting_groups WHERE name = '보관 기간');
UPDATE site_settings SET group_id = (SELECT id FROM site_setting_groups WHERE name = '사이트 기본'),
    sort_order = 1001
WHERE setting_key = 'seo.llms_txt'
  AND group_id = (SELECT id FROM site_setting_groups WHERE name = '봇 차단')
  AND EXISTS (SELECT 1 FROM site_setting_groups WHERE name = '사이트 기본');

INSERT INTO site_setting_groups (name, sort_order, created_at, updated_at)
SELECT '다른 화면의 설정', MAX(sort_order) + 1, MAX(updated_at), MAX(updated_at)
FROM site_setting_groups
HAVING SUM(CASE WHEN name IN ('AI', '출석체크', '미니 게임', '약관·마케팅', '봇 차단', 'MCP', '긴급 알림') THEN 1 ELSE 0 END) > 0
   AND SUM(CASE WHEN name = '다른 화면의 설정' THEN 1 ELSE 0 END) = 0;

-- One feature after the other. The request limits of MCP are changed on the settings screen, wherever they are.
UPDATE site_settings SET group_id = (SELECT id FROM site_setting_groups WHERE name = '다른 화면의 설정'),
    sort_order = sort_order + 1000
WHERE (setting_key LIKE 'ad_check.%' OR setting_key LIKE 'ai.%' OR setting_key LIKE 'ai_answer.%' OR setting_key LIKE 'link_summary.%' OR setting_key LIKE 'today_links.%')
  AND group_id = (SELECT id FROM site_setting_groups WHERE name = 'AI')
  AND EXISTS (SELECT 1 FROM site_setting_groups WHERE name = '다른 화면의 설정');
UPDATE site_settings SET group_id = (SELECT id FROM site_setting_groups WHERE name = '다른 화면의 설정'),
    sort_order = sort_order + 2000
WHERE (setting_key LIKE 'attendance.%')
  AND group_id = (SELECT id FROM site_setting_groups WHERE name = '출석체크')
  AND EXISTS (SELECT 1 FROM site_setting_groups WHERE name = '다른 화면의 설정');
UPDATE site_settings SET group_id = (SELECT id FROM site_setting_groups WHERE name = '다른 화면의 설정'),
    sort_order = sort_order + 3000
WHERE (setting_key LIKE 'minigame.%')
  AND group_id = (SELECT id FROM site_setting_groups WHERE name = '미니 게임')
  AND EXISTS (SELECT 1 FROM site_setting_groups WHERE name = '다른 화면의 설정');
UPDATE site_settings SET group_id = (SELECT id FROM site_setting_groups WHERE name = '다른 화면의 설정'),
    sort_order = sort_order + 4000
WHERE (setting_key LIKE 'policy.%' OR setting_key LIKE 'marketing.%')
  AND group_id = (SELECT id FROM site_setting_groups WHERE name = '약관·마케팅')
  AND EXISTS (SELECT 1 FROM site_setting_groups WHERE name = '다른 화면의 설정');
UPDATE site_settings SET group_id = (SELECT id FROM site_setting_groups WHERE name = '다른 화면의 설정'),
    sort_order = sort_order + 5000
WHERE (setting_key LIKE 'bot_block.%' OR setting_key LIKE 'turnstile.%' OR setting_key = 'seo.robots_txt')
  AND group_id = (SELECT id FROM site_setting_groups WHERE name = '봇 차단')
  AND EXISTS (SELECT 1 FROM site_setting_groups WHERE name = '다른 화면의 설정');
UPDATE site_settings SET group_id = (SELECT id FROM site_setting_groups WHERE name = '다른 화면의 설정'),
    sort_order = sort_order + 6000
WHERE (setting_key LIKE 'mcp.%') AND setting_key NOT LIKE 'mcp.%rate%'
  AND group_id = (SELECT id FROM site_setting_groups WHERE name = 'MCP')
  AND EXISTS (SELECT 1 FROM site_setting_groups WHERE name = '다른 화면의 설정');
UPDATE site_settings SET group_id = (SELECT id FROM site_setting_groups WHERE name = '다른 화면의 설정'),
    sort_order = sort_order + 7000
WHERE (setting_key LIKE 'alert.%')
  AND group_id = (SELECT id FROM site_setting_groups WHERE name = '긴급 알림')
  AND EXISTS (SELECT 1 FROM site_setting_groups WHERE name = '다른 화면의 설정');

DELETE FROM site_setting_groups
WHERE name IN ('AI', '출석체크', '미니 게임', '약관·마케팅', '봇 차단', 'MCP', '긴급 알림', '알림')
  AND NOT EXISTS (SELECT 1 FROM site_settings s WHERE s.group_id = site_setting_groups.id);
