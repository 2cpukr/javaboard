-- 회원이 네이버·카카오에서 이 사이트와의 연결을 끊은 때(docs/features/02-sns-sign-in.md). 연동을 남겨 둔 회원만 값이 있고, 그 SNS로 다시 로그인하면 지운다.
ALTER TABLE user_oauth_accounts ADD COLUMN disconnected_at TIMESTAMP;
