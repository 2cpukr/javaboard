-- otp_exempt: an administrator the super administrator lets sign in without OTP even while every administrator must
-- use it (e.g. one who only handles reports). Never set for a super administrator.
-- appointed: a member the super administrator made an administrator (removing it leaves the member), as opposed to an
-- administrator account the super administrator registered (removing it withdraws the account).
ALTER TABLE admin_users ADD COLUMN otp_exempt BOOLEAN NOT NULL DEFAULT FALSE;
ALTER TABLE admin_users ADD COLUMN appointed BOOLEAN NOT NULL DEFAULT FALSE;
