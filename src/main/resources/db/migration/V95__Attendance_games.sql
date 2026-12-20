-- Attendance games (docs/FEATURES.md "Attendance"): the way to attend is a game bean (AttendanceGame) that the core or
-- a site adds. Each attendance keeps the game played (attendance.mode's value, e.g. greeting or rps) and the game's
-- own short result (rock-paper-scissors: the member's and the server's hands, "ROCK:SCISSORS"; null for greetings).
-- The rock-paper-scissors columns of V65 move into game_result and are dropped; the result (win, draw, lose) is
-- worked out from the hands.
ALTER TABLE attendance_checks ADD COLUMN game VARCHAR(40) DEFAULT 'greeting' NOT NULL;
ALTER TABLE attendance_checks ADD COLUMN game_result VARCHAR(100);

UPDATE attendance_checks SET game = 'rps', game_result = CONCAT(CONCAT(rps_hand, ':'), rps_server)
WHERE rps_hand IS NOT NULL AND rps_server IS NOT NULL;

ALTER TABLE attendance_checks DROP COLUMN rps_hand;
ALTER TABLE attendance_checks DROP COLUMN rps_server;
ALTER TABLE attendance_checks DROP COLUMN rps_result;
