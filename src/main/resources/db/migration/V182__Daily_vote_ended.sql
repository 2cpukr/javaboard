-- A vs B: 기간이 끝나 누가 무엇을 골랐는지 지운 투표. 교체 기간을 늘려도 다시 열리지 않는다(같은 회원이 두 번 세어지지 않게).
-- 이미 끝난 것은 서버가 켜질 때의 정리가 표시한다.
ALTER TABLE daily_votes ADD COLUMN ended BOOLEAN DEFAULT FALSE NOT NULL;
