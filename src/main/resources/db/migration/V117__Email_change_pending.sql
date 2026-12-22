-- Whether a member was put on level 1 for changing their email and gets level 2 back once the new one is verified. Kept on
-- the member: correcting a mistyped address, or asking for the mail again after the earlier links were cleaned up, used
-- to send a link that only verified the email and left the member on level 1.
ALTER TABLE users ADD COLUMN email_change_pending BOOLEAN NOT NULL DEFAULT FALSE;
