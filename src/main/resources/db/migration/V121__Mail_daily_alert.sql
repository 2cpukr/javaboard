-- The site's daily mail limit no longer holds mails back; it only tells administrators, so its setting is renamed.
-- The saved number (0 = none) and its place on the settings screen stay.
UPDATE site_settings SET setting_key = 'mail.daily_alert',
    description = '하루에 보낸 인증·찾기 메일이 이 수에 닿으면 관리자 알림을 한 번 남김. 메일은 계속 보냄 (0이면 알림 없음)'
WHERE setting_key = 'mail.daily_limit';
