-- visit_logs keeps only the day, the hashed visitor key and the member link (privacy decision): the address, page,
-- referrer and browser were never written, so their columns go.
ALTER TABLE visit_logs DROP COLUMN ip_address;
ALTER TABLE visit_logs DROP COLUMN path;
ALTER TABLE visit_logs DROP COLUMN referer;
ALTER TABLE visit_logs DROP COLUMN user_agent;
