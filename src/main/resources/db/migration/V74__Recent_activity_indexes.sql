-- The admin dashboard's summary counts what was written and who joined in the last 24 hours (SiteActivity): without
-- these the counts read every post, comment and account.
CREATE INDEX idx_articles_created ON articles (created_at);
CREATE INDEX idx_article_comments_created ON article_comments (created_at);
CREATE INDEX idx_users_created ON users (created_at);
