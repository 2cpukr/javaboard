-- 선착순은 신청하는 순간 차감 포인트를 냄: 신청마다 낸 포인트(신청이나 추첨을 취소하면 이만큼 돌려줌). docs/features/05-giveaways.md
ALTER TABLE giveaway_entries ADD COLUMN paid_points BIGINT NOT NULL DEFAULT 0;
