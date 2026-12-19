-- 완전 삭제한 회원(docs/FEATURES.md "Member purge"): the users row stays as an empty former member so their posts,
-- comments and audit rows keep pointing at it, but everything personal goes (email, SNS links, consents, password,
-- sign-in address, profile text, icon). What is kept: the id, the random public id, the nickname (shown on their
-- posts and comments and never given to anyone else) and a username replaced by a unique alias "삭제된 회원$xxxx"
-- (the audit logs name them by it). purged_at says when; NULL for every member not purged. Withdrawn members are
-- purged automatically member.purge_after_days days after they withdrew (MemberAutoPurge).
ALTER TABLE users ADD COLUMN purged_at TIMESTAMP;
