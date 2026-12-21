-- Whether a member signed up while emails had to be verified and has not done it yet. Only these sign-ups are cancelled
-- when they are never verified (member.unverified_purge_days): a member who joined before verification was on and came
-- to level 1 later (changed the email, or was put there by an administrator) used to be deleted with them.
-- Members already here are taken as finished.
ALTER TABLE users ADD COLUMN signup_pending BOOLEAN NOT NULL DEFAULT FALSE;
