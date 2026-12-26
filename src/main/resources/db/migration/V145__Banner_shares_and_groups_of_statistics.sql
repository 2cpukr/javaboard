-- How often a banner shows among those that take turns in one place: its share of theirs together (1 to 100).
ALTER TABLE banners ADD COLUMN show_share INT NOT NULL DEFAULT 50;

-- The group a banner was in on each counted day, so moving it leaves the past counts with the old group. The name stays
-- when the group is deleted. Days counted before this get the group the banner is in now, or was in when deleted.
ALTER TABLE banner_daily_stats ADD COLUMN banner_group_id BIGINT;
ALTER TABLE banner_daily_stats ADD COLUMN group_name VARCHAR(100);
UPDATE banner_daily_stats SET banner_group_id =
    (SELECT b.banner_group_id FROM banners b WHERE b.id = banner_daily_stats.banner_id);
UPDATE banner_daily_stats SET group_name = COALESCE(
    (SELECT g.name FROM banner_groups g WHERE g.id = banner_daily_stats.banner_group_id),
    (SELECT d.group_name FROM deleted_banners d WHERE d.banner_id = banner_daily_stats.banner_id));
