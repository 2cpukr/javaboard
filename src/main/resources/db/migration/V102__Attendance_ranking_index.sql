-- The week's hall of fame (AttendanceCheckRepository.ranking: one week's live rows summed by member) read from the
-- index alone: the date index gets the member, points and id after the date and deleted_at it already had, so it
-- replaces idx_attendance_checks_date instead of adding a second index (user decision 2026-12-20: an index, no
-- precomputed ranking).
-- PostgreSQL syntax as in V11 (MySQL/MariaDB: DROP INDEX name ON table).
DROP INDEX idx_attendance_checks_date;
CREATE INDEX idx_attendance_checks_date ON attendance_checks (check_date, deleted_at, user_id, points, id);
