-- "오류 기록" (관리자 메뉴 error-logs): not_found_logs now counts the refused requests (403) next to the unknown
-- addresses (404), those of the admin area apart from the site's, one row per client address, day, status and area, so
-- that administrators can ask for any period. Rows kept so far are the 404s of a month, on its first day.
-- PostgreSQL's monthly partitions (vendor V48) keep working: the renamed column is their key.
ALTER TABLE not_found_logs RENAME COLUMN month_start TO seen_on;
ALTER TABLE not_found_logs ADD COLUMN status INTEGER DEFAULT 404 NOT NULL;
ALTER TABLE not_found_logs ADD COLUMN admin_area BOOLEAN DEFAULT FALSE NOT NULL;
ALTER TABLE not_found_logs ALTER COLUMN status DROP DEFAULT;
ALTER TABLE not_found_logs ALTER COLUMN admin_area DROP DEFAULT;
ALTER TABLE not_found_logs DROP CONSTRAINT uq_not_found_logs_ip_month;
ALTER TABLE not_found_logs ADD CONSTRAINT uq_not_found_logs_ip_day UNIQUE (ip_address, seen_on, status, admin_area);
DROP INDEX idx_not_found_logs_month_count;
CREATE INDEX idx_not_found_logs_day ON not_found_logs (status, admin_area, seen_on);
