-- Whether a popup's image fills it (enlarged or reduced, its edges cut) or keeps its own size (user decision 2026-12-26).
-- A background always filled the popup until now, so the popups there are keep doing so.
ALTER TABLE popups ADD COLUMN image_fill BOOLEAN NOT NULL DEFAULT TRUE;

-- A popup's place across the screen is measured from the middle of the screen to the popup's own middle (px, to the left
-- below 0; NULL: in the middle), so it stands over the same part of the page on every monitor (user decision
-- 2026-12-26). It was the distance from the left edge, which was chosen on the preview's screen, 1280px wide.
ALTER TABLE popups ADD COLUMN offset_x INT;
UPDATE popups SET offset_x = position_left + width / 2 - 640 WHERE position_left IS NOT NULL;
ALTER TABLE popups DROP CONSTRAINT ck_popups_position;
ALTER TABLE popups DROP COLUMN position_left;
ALTER TABLE popups ADD CONSTRAINT ck_popups_position CHECK (position_top IS NULL OR position_top >= 0);
