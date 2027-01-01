-- 회원이 탈퇴할 때 SNS 쪽 연결을 끊는 데 쓰는 토큰(애플만, docs/features/02-sns-sign-in.md). 탈퇴하면 쓰고 지운다. 서버의 애플 키가 없으면 쓸 수 없다.
ALTER TABLE user_oauth_accounts ADD COLUMN revoke_token VARCHAR(1000);
