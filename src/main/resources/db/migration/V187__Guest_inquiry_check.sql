-- The Turnstile check of a visitor's 상담 문의 got its own place, apart from members' writing (user decision 2026-12-29).
-- Stored lists get it switched on, and let through while Cloudflare cannot answer, like a new site's defaults.
UPDATE site_settings
SET setting_value = CASE WHEN setting_value IS NULL OR setting_value = '' THEN 'GUEST_INQUIRY'
                         ELSE CONCAT(setting_value, ',GUEST_INQUIRY') END
WHERE setting_key IN ('turnstile.places', 'turnstile.fail_open_places');
