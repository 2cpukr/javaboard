-- A banner group shows in every place it is put in, not in one: each place is a row. A group keeps the one it has.
CREATE TABLE banner_group_slots (
    banner_group_id BIGINT NOT NULL,
    slot VARCHAR(30) NOT NULL,
    CONSTRAINT pk_banner_group_slots PRIMARY KEY (banner_group_id, slot),
    CONSTRAINT fk_banner_group_slots_group FOREIGN KEY (banner_group_id) REFERENCES banner_groups (id)
);
INSERT INTO banner_group_slots (banner_group_id, slot) SELECT id, slot FROM banner_groups;

-- Impressions and clicks are counted for each place apart. Days counted before this get the one place their group had;
-- those whose group was deleted since keep an empty slot (the place is not known).
ALTER TABLE banner_daily_stats ADD COLUMN slot VARCHAR(30) DEFAULT '' NOT NULL;
UPDATE banner_daily_stats SET slot = COALESCE(
    (SELECT g.slot FROM banner_groups g WHERE g.id = banner_daily_stats.banner_group_id), '');
ALTER TABLE banner_daily_stats DROP CONSTRAINT pk_banner_daily_stats;
ALTER TABLE banner_daily_stats ADD CONSTRAINT pk_banner_daily_stats PRIMARY KEY (banner_id, stat_date, slot);

DROP INDEX idx_banner_groups_slot;
ALTER TABLE banner_groups DROP COLUMN slot;
