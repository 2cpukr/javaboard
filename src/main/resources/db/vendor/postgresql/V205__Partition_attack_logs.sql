-- PostgreSQL only (H2 skips it). attack_logs (V204, still empty) becomes partitioned by month on seen_on like the other
-- logs (V48): partitions attack_logs_pYYYYMM from last month to 12 months ahead; the application keeps 12 months ahead
-- from then on (service/partition/MonthlyPartitions) and LogRetention drops past months on the 15th.
CREATE TABLE attack_logs_new (LIKE attack_logs INCLUDING DEFAULTS INCLUDING IDENTITY) PARTITION BY RANGE (seen_on);

DO $$
DECLARE
    m date := (date_trunc('month', LOCALTIMESTAMP) - interval '1 month')::date;
    last_month date := (date_trunc('month', LOCALTIMESTAMP) + interval '12 months')::date;
BEGIN
    WHILE m <= last_month LOOP
        EXECUTE format('CREATE TABLE %I PARTITION OF attack_logs_new FOR VALUES FROM (%L) TO (%L)',
                       'attack_logs_p' || to_char(m, 'YYYYMM'), m, (m + interval '1 month')::date);
        m := (m + interval '1 month')::date;
    END LOOP;
END;
$$;

DROP TABLE attack_logs;
ALTER TABLE attack_logs_new RENAME TO attack_logs;
ALTER SEQUENCE attack_logs_new_id_seq RENAME TO attack_logs_id_seq;
ALTER TABLE attack_logs ADD CONSTRAINT attack_logs_pkey PRIMARY KEY (id, seen_on);
ALTER TABLE attack_logs ADD CONSTRAINT uq_attack_logs_ip_day UNIQUE (ip_address, seen_on, kind);
CREATE INDEX idx_attack_logs_day ON attack_logs (seen_on);
