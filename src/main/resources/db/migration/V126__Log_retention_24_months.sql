-- Every log is kept for 24 months unless set otherwise (administrators' own actions 36, now the least too), and the logs
-- that show what someone did for 12 at least, the others for 3. The initializer stored the old defaults on every site, so a site still on one moves
-- to the new one and a period below the new minimum is raised to it; any other value stays.
UPDATE site_settings SET setting_value = '24'
WHERE setting_value = '12' AND setting_key IN ('log.access_retention_months', 'log.audit_retention_months',
    'log.search_retention_months', 'log.download_retention_months', 'log.mcp_usage_retention_months',
    'log.error_retention_months', 'log.rate_limit_retention_months', 'log.attendance_retention_months');
UPDATE site_settings SET setting_value = '24' WHERE setting_value = '6' AND setting_key = 'log.slow_query_retention_months';
UPDATE site_settings SET setting_value = '12'
WHERE (LENGTH(setting_value) = 1 OR setting_value IN ('10', '11')) AND setting_key IN (
    'log.access_retention_months', 'log.audit_retention_months', 'log.download_retention_months',
    'log.mail_request_retention_months', 'log.error_retention_months', 'log.rate_limit_retention_months',
    'log.point_retention_months');
UPDATE site_settings SET description = REPLACE(REPLACE(description, '(1~120', '(12~120'), '(3~120', '(12~120')
WHERE setting_key IN ('log.access_retention_months', 'log.audit_retention_months', 'log.download_retention_months',
    'log.mail_request_retention_months', 'log.error_retention_months', 'log.rate_limit_retention_months',
    'log.point_retention_months');
UPDATE site_settings SET setting_value = '36'
WHERE setting_key = 'log.admin_retention_months'
  AND (LENGTH(setting_value) = 1 OR (LENGTH(setting_value) = 2 AND setting_value < '36'));
UPDATE site_settings SET description = REPLACE(description, '(12~120, 법정 하한 1년)', '(36~120, 권한을 주고 바꾸고 뺀 기록은 3년 이상 보관해야 함)')
WHERE setting_key = 'log.admin_retention_months';
UPDATE site_settings SET setting_value = '3'
WHERE setting_value IN ('1', '2') AND setting_key IN ('log.search_retention_months', 'log.search_stats_retention_months',
    'log.attendance_retention_months', 'log.mcp_usage_retention_months', 'log.slow_query_retention_months');
UPDATE site_settings SET description = REPLACE(REPLACE(description, '1~120', '3~120'), '(2~120', '(3~120')
WHERE setting_key IN ('log.search_retention_months', 'log.search_stats_retention_months',
    'log.attendance_retention_months', 'log.mcp_usage_retention_months', 'log.slow_query_retention_months');
