-- The statistics of a banner or popup stay when it is deleted (사용자 결정 2026-12-24): the daily counts no longer point
-- at the banner or popup by foreign key, and what the statistics screens show of a deleted one (name, group, type) is
-- kept here. The ids are those of the deleted rows; identity columns never give them out again.
ALTER TABLE banner_daily_stats DROP CONSTRAINT fk_banner_daily_stats_banner;
ALTER TABLE popup_daily_stats DROP CONSTRAINT fk_popup_daily_stats_popup;

CREATE TABLE deleted_banners (
    banner_id BIGINT PRIMARY KEY,
    name VARCHAR(100) NOT NULL,
    group_name VARCHAR(100) NOT NULL,
    banner_type VARCHAR(20) NOT NULL,
    deleted_at TIMESTAMP NOT NULL
);

CREATE TABLE deleted_popups (
    popup_id BIGINT PRIMARY KEY,
    name VARCHAR(100) NOT NULL,
    popup_type VARCHAR(20) NOT NULL,
    deleted_at TIMESTAMP NOT NULL
);
