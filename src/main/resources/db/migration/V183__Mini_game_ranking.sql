-- 미니 게임의 오늘·지난주 "게임 순위": 그날 그 게임에서 딴 포인트에서 잃은 포인트를 뺀 값(순위가 없는 것은 NULL).
-- 값이 있는 행은 지난주 월요일 것부터 남긴다.
ALTER TABLE minigame_plays ADD COLUMN net_points BIGINT;
