-- A vs B의 사진을 A와 B에 하나씩 (docs/features/07-daily-vote.md). 이미 있는 사진은 A의 것이 되고, 한 장뿐이라 지금처럼 크게 보인다.
ALTER TABLE daily_vote_photos ADD COLUMN side VARCHAR(10) DEFAULT 'A' NOT NULL;
ALTER TABLE daily_vote_photos DROP CONSTRAINT uk_daily_vote_photos_candidate;
ALTER TABLE daily_vote_photos DROP CONSTRAINT uk_daily_vote_photos_vote;
ALTER TABLE daily_vote_photos ADD CONSTRAINT uk_daily_vote_photos_candidate UNIQUE (candidate_id, side);
ALTER TABLE daily_vote_photos ADD CONSTRAINT uk_daily_vote_photos_vote UNIQUE (vote_id, side);
ALTER TABLE daily_vote_photos ADD CONSTRAINT ck_daily_vote_photos_side CHECK (side IN ('A', 'B'));
