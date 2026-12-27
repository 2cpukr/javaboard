-- The snail race's third place pays times the bet like the first two (user decision 2026-12-27), no longer fixed points.
-- The row keeps its place on 사이트 설정; a site that paid the third nothing keeps paying nothing.
UPDATE site_settings
SET setting_key = 'minigame.snail.third_times',
    setting_value = CASE WHEN setting_value = '0' THEN '0' ELSE '0.5' END,
    description = '달팽이 경주 3등 배수 (0이면 없음)'
WHERE setting_key = 'minigame.snail.third_points';

UPDATE site_settings SET value_type = 'DECIMAL'
WHERE setting_key IN ('minigame.snail.first_times', 'minigame.snail.second_times', 'minigame.snail.third_times');
