-- Tells a used refresh token of an app sign-in from an unknown one (docs/FEATURES.md "Member app API"). Every refresh
-- token of one sign-in begins with the same random part, whose SHA-256 is token_family_hash: a token with that part
-- that is no longer the current one was used before, so two devices hold the sign-in (it was copied) and it is ended.
-- refreshed_at is when the tokens last changed, to let two refreshes sent at the same moment pass without ending it.
-- NULL for sign-ins made before this version, until their next refresh.
ALTER TABLE app_sessions ADD COLUMN token_family_hash VARCHAR(64);
ALTER TABLE app_sessions ADD COLUMN refreshed_at TIMESTAMP;
ALTER TABLE app_sessions ADD CONSTRAINT uq_app_sessions_family UNIQUE (token_family_hash);
