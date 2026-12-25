-- The app's board tab lists every board on one line with its newest post, so the settings that chose the boards and the
-- number of posts of its former boxes are gone. Left alone, their rows would stay under "미분류" of 사이트 설정.
DELETE FROM site_settings WHERE setting_key IN ('app.home_boards', 'app.home_posts');
