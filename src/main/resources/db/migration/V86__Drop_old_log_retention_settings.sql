-- 예전 일 단위 보관 설정(2026-12-19 PR 134부터 쓰이지 않음, 월 단위 log.search_retention_months·log.download_retention_months로 바뀜)이
-- 기존 사이트의 설정 화면 "미분류"에 남아 있어 지웁니다(사용자 요청 2026-12-19).
DELETE FROM site_settings WHERE setting_key IN ('search.log_retention_days', 'attachment.download_log_retention_days');
