-- Per board: points the author gets each time another member recommends a post (taken back when the vote is
-- taken back or turned into a not-recommend). 0 = none.
ALTER TABLE board_point_settings ADD COLUMN recommended_points INT NOT NULL DEFAULT 0;
