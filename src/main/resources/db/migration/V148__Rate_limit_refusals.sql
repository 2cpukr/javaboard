-- 스로틀링 기록(rate_limit_logs, V82)에 관리자가 어떻게 할지 정할 때 볼 것을 더합니다(사용자 결정 2026-12-26).
-- blocked_until: 저절로 풀리는 시각(막지 않았으면 created_at과 같음), refused_count: 그동안 거절한 요청 수,
-- agent_kind·agent_name: 접속한 쪽의 종류와 짧은 이름(User-Agent 원문은 두지 않음). 이 칸이 생기기 전의 기록은 모두 비어 있습니다.
-- area에는 로그인 실패가 많아 로그인이 막힌 IP 'SIGN_IN'을 더합니다.
ALTER TABLE rate_limit_logs ADD COLUMN blocked_until TIMESTAMP;
ALTER TABLE rate_limit_logs ADD COLUMN refused_count BIGINT;
ALTER TABLE rate_limit_logs ADD COLUMN agent_kind VARCHAR(20);
ALTER TABLE rate_limit_logs ADD COLUMN agent_name VARCHAR(60);
ALTER TABLE rate_limit_logs ADD CONSTRAINT ck_rate_limit_logs_agent CHECK (agent_kind IN ('PROGRAM', 'ROBOT', 'BROWSER', 'BROWSERS'));
ALTER TABLE rate_limit_logs DROP CONSTRAINT ck_rate_limit_logs_area;
ALTER TABLE rate_limit_logs ADD CONSTRAINT ck_rate_limit_logs_area CHECK (area IN ('APP', 'MCP', 'SECURITY_LOG', 'WEB', 'WEB_NOT_FOUND', 'SIGN_IN'));
