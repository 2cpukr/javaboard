-- Group and site-wide notices (그룹 공지·전체 공지, docs/FEATURES.md "Notices"): a first post shown at the top of the
-- other boards' lists, above their own notices, from notice_starts_at (NULL: at once) until notice_ends_at (NULL: no
-- end). GROUP: the boards of its group, set by the group's managers or administrators; SITE: every board, set by
-- administrators. Each board chooses whether to show them (shown by default).
ALTER TABLE articles ADD COLUMN notice_scope VARCHAR(10);
ALTER TABLE articles ADD COLUMN notice_starts_at TIMESTAMP;
ALTER TABLE articles ADD COLUMN notice_ends_at TIMESTAMP;
ALTER TABLE articles ADD CONSTRAINT ck_articles_notice_scope CHECK (notice_scope IN ('GROUP', 'SITE'));
CREATE INDEX idx_articles_notice_scope ON articles (notice_scope);

ALTER TABLE boards ADD COLUMN show_global_notices BOOLEAN DEFAULT TRUE NOT NULL;
