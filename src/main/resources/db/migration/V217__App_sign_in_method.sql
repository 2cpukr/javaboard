-- 로그인한 기기에 무엇으로 로그인했는지 보이기(사용자 결정 2027-01-01): 'username' 또는 SNS 이름(naver 등). 웹은 세션에 있음.
-- 전에 한 로그인과 AI 앱은 비어 있음. 앱의 SNS 로그인은 브라우저에서 끝나므로 앱에 넘기는 코드에도 함께 둠.
ALTER TABLE app_sessions ADD COLUMN sign_in_method VARCHAR(20);
ALTER TABLE app_sign_in_codes ADD COLUMN sign_in_method VARCHAR(20);
