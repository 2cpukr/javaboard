-- Rock-paper-scissors attendance (docs/FEATURES.md "Attendance"): when the administrator picks that kind
-- (attendance.mode = rps) a member plays one round against the server instead of matching a greeting's length.
-- rps_hand is the member's hand, rps_server the server's and rps_result WIN, DRAW or LOSE (all null for greeting
-- attendance); streak_days then counts days in a row with the same result. ip_hash keeps one attendance per address a
-- day (attendance.ip_once): a hash of the day and the address, cleared the next day (AttendanceIpPurge), never the
-- address itself.
ALTER TABLE attendance_checks ADD COLUMN rps_hand VARCHAR(10);
ALTER TABLE attendance_checks ADD COLUMN rps_server VARCHAR(10);
ALTER TABLE attendance_checks ADD COLUMN rps_result VARCHAR(10);
ALTER TABLE attendance_checks ADD COLUMN ip_hash VARCHAR(64);

CREATE UNIQUE INDEX uq_attendance_checks_date_ip ON attendance_checks (check_date, ip_hash);
