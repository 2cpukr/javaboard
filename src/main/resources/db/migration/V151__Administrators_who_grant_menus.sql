-- menu_granter: a super administrator trusts this administrator to give other administrators menu permissions, up to
-- their own. Never set for a super administrator, and cleared when the administrator is removed or promoted.
ALTER TABLE admin_users ADD COLUMN menu_granter BOOLEAN NOT NULL DEFAULT FALSE;
