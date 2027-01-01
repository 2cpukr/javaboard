-- "오늘의 링크" 화면의 "요약 있는 것만" 체크를 회원별로 기억(docs/features/05-today-links.md). 처음에는 꺼져 있다.
ALTER TABLE user_profiles ADD COLUMN links_told_only BOOLEAN DEFAULT FALSE NOT NULL;
