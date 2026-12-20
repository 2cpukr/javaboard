-- The consent to collecting personal data is a user_consents row; the sign-up privacy-policy agreement time of V4
-- was no longer written or read, so its column goes.
ALTER TABLE users DROP COLUMN privacy_agreed_at;
