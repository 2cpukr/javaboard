-- PostgreSQL only (H2 skips it). attendance_checks (V37) becomes partitioned by month on check_date like the logs
-- (V26, V48, V83): partitions attendance_checks_pYYYYMM from the oldest day's month, or last month, to 12 months ahead;
-- the application keeps 12 months ahead from then on (service/partition/MonthlyPartitions) and LogRetention drops the
-- months past log.attendance_retention_months on the 15th (사용자 결정 2026-12-20). The primary key gains the partition
-- key: (id, check_date); the unique keys already hold check_date. Rows and ids are kept.
CREATE TABLE attendance_checks_new (LIKE attendance_checks INCLUDING DEFAULTS INCLUDING IDENTITY)
    PARTITION BY RANGE (check_date);

DO $$
DECLARE
    m date := date_trunc('month', least(coalesce((SELECT min(check_date) FROM attendance_checks), LOCALTIMESTAMP::date),
                                        (LOCALTIMESTAMP - interval '1 month')::date))::date;
    last_month date := (date_trunc('month', LOCALTIMESTAMP) + interval '12 months')::date;
BEGIN
    WHILE m <= last_month LOOP
        EXECUTE format('CREATE TABLE %I PARTITION OF attendance_checks_new FOR VALUES FROM (%L) TO (%L)',
                       'attendance_checks_p' || to_char(m, 'YYYYMM'), m, (m + interval '1 month')::date);
        m := (m + interval '1 month')::date;
    END LOOP;
END;
$$;

INSERT INTO attendance_checks_new SELECT * FROM attendance_checks;

DO $$
DECLARE
    next_id bigint := (SELECT coalesce(max(id), 0) + 1 FROM attendance_checks);
BEGIN
    DROP TABLE attendance_checks;
    ALTER TABLE attendance_checks_new RENAME TO attendance_checks;
    EXECUTE format('ALTER SEQUENCE %s RENAME TO attendance_checks_id_seq', pg_get_serial_sequence('attendance_checks', 'id'));
    PERFORM setval(pg_get_serial_sequence('attendance_checks', 'id'), next_id, false);
END;
$$;

ALTER TABLE attendance_checks ADD CONSTRAINT attendance_checks_pkey PRIMARY KEY (id, check_date);
ALTER TABLE attendance_checks ADD CONSTRAINT uq_attendance_checks_user_date UNIQUE (user_id, check_date);
ALTER TABLE attendance_checks ADD CONSTRAINT uq_attendance_checks_date_rank UNIQUE (check_date, arrival_rank);
ALTER TABLE attendance_checks ADD CONSTRAINT fk_attendance_checks_user FOREIGN KEY (user_id) REFERENCES users (id);
CREATE UNIQUE INDEX uq_attendance_checks_date_ip ON attendance_checks (check_date, ip_hash);
CREATE INDEX idx_attendance_checks_date ON attendance_checks (check_date, deleted_at);
