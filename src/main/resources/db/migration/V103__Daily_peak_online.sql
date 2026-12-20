-- 일별 최대 동시접속(사용자 결정 2026-12-20): 그날 가장 많았던 현재 접속자 수와 그 시각.
-- 1분마다 현재 접속자 수가 그날 최대보다 많을 때만 고침(DailyPeakOnline).
ALTER TABLE daily_visit_stats ADD COLUMN peak_online BIGINT NOT NULL DEFAULT 0;
ALTER TABLE daily_visit_stats ADD COLUMN peak_online_at TIMESTAMP;
