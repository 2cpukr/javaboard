-- A large picture is made small by the site, so how large a nickname icon's file may be is no setting any more. Left alone,
-- its row would stay under "미분류" of 사이트 설정.
DELETE FROM site_settings WHERE setting_key = 'member.icon_max_kb';
