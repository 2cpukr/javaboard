-- A vs B: 관리자가 지우지 않고 비밀로 닫은 후보와, 그 후보가 걸렸던 투표(올린 회원과 관리자만 내용을 봄).
-- 기간 안에 걸리지 못한 후보는 지우지 않고 status MISSED(미진행)로 남긴다.
ALTER TABLE daily_vote_candidates ADD COLUMN hidden BOOLEAN DEFAULT FALSE NOT NULL;
ALTER TABLE daily_votes ADD COLUMN hidden BOOLEAN DEFAULT FALSE NOT NULL;
