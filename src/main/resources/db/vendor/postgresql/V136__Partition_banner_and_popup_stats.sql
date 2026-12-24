-- PostgreSQL only (H2 skips it). banner_daily_stats and popup_daily_stats become partitioned by month on stat_date like
-- the logs (V26, V30): partitions <table>_pYYYYMM from the oldest row's month, or last month, to 12 months ahead; the
-- application keeps 12 months ahead from then on (service/partition/MonthlyPartitions) and LogRetention drops the
-- months past log.banner_stats_retention_months and log.popup_stats_retention_months on the 15th. Rows are kept.

CREATE TABLE banner_daily_stats_new (
    banner_id BIGINT NOT NULL,
    stat_date DATE NOT NULL,
    impressions BIGINT NOT NULL DEFAULT 0,
    clicks BIGINT NOT NULL DEFAULT 0
) PARTITION BY RANGE (stat_date);

DO $$
DECLARE
    m date := date_trunc('month', least(coalesce((SELECT min(stat_date) FROM banner_daily_stats), LOCALTIMESTAMP::date),
                                        (LOCALTIMESTAMP - interval '1 month')::date))::date;
    last_month date := (date_trunc('month', LOCALTIMESTAMP) + interval '12 months')::date;
BEGIN
    WHILE m <= last_month LOOP
        EXECUTE format('CREATE TABLE %I PARTITION OF banner_daily_stats_new FOR VALUES FROM (%L) TO (%L)',
                       'banner_daily_stats_p' || to_char(m, 'YYYYMM'), m, (m + interval '1 month')::date);
        m := (m + interval '1 month')::date;
    END LOOP;
END;
$$;

INSERT INTO banner_daily_stats_new (banner_id, stat_date, impressions, clicks)
    SELECT banner_id, stat_date, impressions, clicks FROM banner_daily_stats;
DROP TABLE banner_daily_stats;
ALTER TABLE banner_daily_stats_new RENAME TO banner_daily_stats;
ALTER TABLE banner_daily_stats ADD CONSTRAINT pk_banner_daily_stats PRIMARY KEY (banner_id, stat_date);
CREATE INDEX idx_banner_daily_stats_date ON banner_daily_stats (stat_date);

CREATE TABLE popup_daily_stats_new (
    popup_id BIGINT NOT NULL,
    stat_date DATE NOT NULL,
    impressions BIGINT NOT NULL DEFAULT 0,
    clicks BIGINT NOT NULL DEFAULT 0,
    hides BIGINT NOT NULL DEFAULT 0
) PARTITION BY RANGE (stat_date);

DO $$
DECLARE
    m date := date_trunc('month', least(coalesce((SELECT min(stat_date) FROM popup_daily_stats), LOCALTIMESTAMP::date),
                                        (LOCALTIMESTAMP - interval '1 month')::date))::date;
    last_month date := (date_trunc('month', LOCALTIMESTAMP) + interval '12 months')::date;
BEGIN
    WHILE m <= last_month LOOP
        EXECUTE format('CREATE TABLE %I PARTITION OF popup_daily_stats_new FOR VALUES FROM (%L) TO (%L)',
                       'popup_daily_stats_p' || to_char(m, 'YYYYMM'), m, (m + interval '1 month')::date);
        m := (m + interval '1 month')::date;
    END LOOP;
END;
$$;

INSERT INTO popup_daily_stats_new (popup_id, stat_date, impressions, clicks, hides)
    SELECT popup_id, stat_date, impressions, clicks, hides FROM popup_daily_stats;
DROP TABLE popup_daily_stats;
ALTER TABLE popup_daily_stats_new RENAME TO popup_daily_stats;
ALTER TABLE popup_daily_stats ADD CONSTRAINT pk_popup_daily_stats PRIMARY KEY (popup_id, stat_date);
CREATE INDEX idx_popup_daily_stats_date ON popup_daily_stats (stat_date);
