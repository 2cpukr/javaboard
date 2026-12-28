-- A limit for a whole day on the requests of the site, the member app and members' AI apps (user decision 2026-12-28), so
-- one account cannot collect every post slowly enough to stay under the hourly one. The initializer stored the old
-- defaults on every site, so a site still on them moves to the new ones; any other value stays.
UPDATE site_settings SET setting_value = '1분 120
1시간 3000
1일 10000'
WHERE setting_key IN ('web.rate_limits', 'app.rate_limits') AND setting_value = '1분 120
1시간 3000';
UPDATE site_settings SET setting_value = '1분 60
1시간 1000
1일 5000'
WHERE setting_key = 'mcp.member_rate_limits' AND setting_value = '1분 60
1시간 1000';
