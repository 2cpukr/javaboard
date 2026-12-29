-- A vs B에 미리 넣어 둔 질문의 사진 (docs/features/07-daily-vote.md): A와 B에 하나씩. 걸릴 때 그 투표의 사진으로 복사하고, 질문의
-- 것은 "다시 넣기" 때 또 쓰도록 남는다.
ALTER TABLE daily_vote_photos ADD COLUMN question_id BIGINT;
ALTER TABLE daily_vote_photos ADD CONSTRAINT uk_daily_vote_photos_question UNIQUE (question_id, side);
