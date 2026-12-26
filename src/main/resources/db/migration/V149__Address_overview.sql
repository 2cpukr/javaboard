-- "IP 모아 보기" 화면(사용자 결정 2026-12-26). 한 IP가 남긴 기록을 여러 로그에서 모아 보여 줍니다.
-- user_agents: 스로틀링에 걸린 때 온 User-Agent와 횟수(5가지까지), paths: 그때 연 주소와 횟수(10가지까지, 쿼리 문자열 없음).
-- 한 줄에 하나씩 "횟수<탭>값"입니다. 스로틀링 기록과 함께 지워지고, 이 칸이 생기기 전의 기록은 비어 있습니다.
ALTER TABLE rate_limit_logs ADD COLUMN user_agents VARCHAR(2000);
ALTER TABLE rate_limit_logs ADD COLUMN paths VARCHAR(2000);
-- 한 IP의 기록을 표 전체를 읽지 않고 찾습니다(다른 로그에는 이미 있음).
CREATE INDEX idx_attachment_downloads_ip ON attachment_downloads (ip_address, created_at);
CREATE INDEX idx_member_audit_logs_ip ON member_audit_logs (ip_address, created_at);
CREATE INDEX idx_error_logs_ip ON error_logs (ip_address, created_at);
