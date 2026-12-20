-- OTP recovery codes are gone (user decision 2026-12-20): kept codes can be stolen and used to skip the OTP. A lost
-- phone is an OTP reset by a super administrator, or JAVABOARD_OTP_DISABLED on the server for the last one.
DROP TABLE user_recovery_codes;
