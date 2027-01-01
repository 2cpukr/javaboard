-- The box of 오늘의 링크 on the home page shows where home.rows has a line "links", so its switch is gone. Left alone, its row
-- would stay under "미분류" of 사이트 설정.
DELETE FROM site_settings WHERE setting_key = 'today_links.home_enabled';
