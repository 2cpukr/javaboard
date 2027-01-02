-- A banner belongs to one or more groups, each a row. A group made as a copy of another has the same banners. Each banner
-- keeps the group it has.
CREATE TABLE banner_group_banners (
    banner_id BIGINT NOT NULL,
    banner_group_id BIGINT NOT NULL,
    CONSTRAINT pk_banner_group_banners PRIMARY KEY (banner_id, banner_group_id),
    CONSTRAINT fk_banner_group_banners_banner FOREIGN KEY (banner_id) REFERENCES banners (id),
    CONSTRAINT fk_banner_group_banners_group FOREIGN KEY (banner_group_id) REFERENCES banner_groups (id)
);
CREATE INDEX idx_banner_group_banners_group ON banner_group_banners (banner_group_id);
INSERT INTO banner_group_banners (banner_id, banner_group_id) SELECT id, banner_group_id FROM banners;

ALTER TABLE banners DROP CONSTRAINT fk_banners_group;
DROP INDEX idx_banners_group;
ALTER TABLE banners DROP COLUMN banner_group_id;
