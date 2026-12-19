-- 스로틀링 기록(rate_limit_logs, V82)에 사이트(웹) 요청 한도(web.rate_limits)를 넘은 기록 area 'WEB'과
-- 없는 주소(404) 요청 한도(web.not_found_limits)를 넘은 기록 'WEB_NOT_FOUND'를 더합니다.
ALTER TABLE rate_limit_logs DROP CONSTRAINT ck_rate_limit_logs_area;
ALTER TABLE rate_limit_logs ADD CONSTRAINT ck_rate_limit_logs_area CHECK (area IN ('APP', 'MCP', 'SECURITY_LOG', 'WEB', 'WEB_NOT_FOUND'));
