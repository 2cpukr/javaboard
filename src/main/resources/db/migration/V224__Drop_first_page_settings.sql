-- The site's first page is always the newest posts, so the settings that made a 모음 the first page are gone. Left alone,
-- their rows would stay under "미분류" of 사이트 설정.
DELETE FROM site_settings WHERE setting_key IN ('home.first_page', 'home.first_page_for');
