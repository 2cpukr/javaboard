-- 사다리 타기 on a post (docs/FEATURES.md "Giveaways"): a third way of a giveaway. The author lists the results, one per
-- lane (ladder_results, one per line, 2..10); members join like a giveaway until every lane is taken or it ends, then
-- the server draws the ladder once: the rungs (ladder_rungs, "row:lane" pairs separated by ";", lane = left of the
-- rung) and each entrant's lane (ladder_lane, 0-based) and result (ladder_result, index into the results). No points
-- move. Both NULL for the other ways.
ALTER TABLE giveaways ADD COLUMN ladder_results TEXT;
ALTER TABLE giveaways ADD COLUMN ladder_rungs TEXT;
ALTER TABLE giveaways DROP CONSTRAINT ck_giveaways_method;
ALTER TABLE giveaways ADD CONSTRAINT ck_giveaways_method CHECK (method IN ('FIRST_COME', 'RANDOM', 'LADDER'));

ALTER TABLE giveaway_entries ADD COLUMN ladder_lane INT;
ALTER TABLE giveaway_entries ADD COLUMN ladder_result INT;

-- The entrants' notification that the ladder was drawn.
ALTER TABLE notifications DROP CONSTRAINT ck_notifications_type;
ALTER TABLE notifications ADD CONSTRAINT ck_notifications_type
    CHECK (notification_type IN ('MESSAGE', 'COMMENT', 'COMMENT_REPLY', 'ARTICLE_REPLY', 'POINT', 'AI_APP', 'MARKETING',
                                 'GIVEAWAY', 'LADDER'));
