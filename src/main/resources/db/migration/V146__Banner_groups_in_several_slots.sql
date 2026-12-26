-- A banner group shows in every place it is put in, not in one: each place is a row. A group keeps the one it has.
CREATE TABLE banner_group_slots (
    banner_group_id BIGINT NOT NULL,
    slot VARCHAR(30) NOT NULL,
    CONSTRAINT pk_banner_group_slots PRIMARY KEY (banner_group_id, slot),
    CONSTRAINT fk_banner_group_slots_group FOREIGN KEY (banner_group_id) REFERENCES banner_groups (id)
);
INSERT INTO banner_group_slots (banner_group_id, slot) SELECT id, slot FROM banner_groups;
DROP INDEX idx_banner_groups_slot;
ALTER TABLE banner_groups DROP COLUMN slot;
