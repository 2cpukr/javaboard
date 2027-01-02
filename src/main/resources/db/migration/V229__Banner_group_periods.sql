-- When a banner group's banners show (null: open), like a popup's or a banner's own. replaces_id: the group this one is a
-- copy of, whose sold banners move here once this one shows and that one does not (BannerGroupHandover).
ALTER TABLE banner_groups ADD COLUMN starts_at TIMESTAMP;
ALTER TABLE banner_groups ADD COLUMN ends_at TIMESTAMP;
ALTER TABLE banner_groups ADD COLUMN replaces_id BIGINT;
ALTER TABLE banner_groups ADD CONSTRAINT fk_banner_groups_replaces FOREIGN KEY (replaces_id) REFERENCES banner_groups (id) ON DELETE SET NULL;
