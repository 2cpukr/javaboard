-- Site-wide notices (전체 공지, docs/FEATURES.md "Notices"): an administrator shows a first post at the top of every
-- board's list, above the board's own notices; each board chooses whether to show them (shown by default).
ALTER TABLE articles ADD COLUMN is_global_notice BOOLEAN DEFAULT FALSE NOT NULL;
CREATE INDEX idx_articles_global_notice ON articles (is_global_notice);

ALTER TABLE boards ADD COLUMN show_global_notices BOOLEAN DEFAULT TRUE NOT NULL;
