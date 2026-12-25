-- Both attendance games use one minimum and maximum greeting length, 5 to 20 (it was 5 to 100, and a maximum of the
-- greeting game's own). The initializer stored the old defaults on every site, so the stored values move too, and the
-- greeting game's own setting is gone.
UPDATE site_settings SET setting_value = '5' WHERE setting_key = 'attendance.rps.min_length';
UPDATE site_settings SET setting_value = '20' WHERE setting_key = 'attendance.rps.max_length';
DELETE FROM site_settings WHERE setting_key = 'attendance.greeting_length';
