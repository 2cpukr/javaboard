-- A board may show its list under a post (게시판 설정 "글 아래 목록", off by default).
ALTER TABLE boards ADD COLUMN list_under_post BOOLEAN NOT NULL DEFAULT FALSE;
