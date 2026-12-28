-- A vs B: 10 recommends to be hung, 10 reports to be taken down, one recommend a day (user decision 2026-12-28; all were 3).
-- The initializer stored the old defaults on every site, so the stored values move too; one a site changed stays.
UPDATE site_settings SET setting_value = '10'
WHERE setting_key IN ('minigame.vote.min_recommends', 'minigame.vote.reports') AND setting_value = '3';
UPDATE site_settings SET setting_value = '1'
WHERE setting_key = 'minigame.vote.daily_recommends' AND setting_value = '3';
