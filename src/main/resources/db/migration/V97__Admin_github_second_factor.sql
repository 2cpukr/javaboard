-- An administrator's second sign-in step may be a GitHub account instead of an OTP app (user decision 2026-12-20):
-- only the account's number and name are kept (no GitHub token). One GitHub account answers for one administrator.
ALTER TABLE users ADD COLUMN github_id BIGINT;
ALTER TABLE users ADD COLUMN github_login VARCHAR(39);
CREATE UNIQUE INDEX uq_users_github_id ON users (github_id);
