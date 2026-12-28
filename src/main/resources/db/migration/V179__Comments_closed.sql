-- 댓글을 닫은 글(글쓴이나 관리자가 글 화면에서): 닫은 쪽 AUTHOR·MANAGER, 열려 있으면 NULL.
ALTER TABLE articles ADD COLUMN comments_closed VARCHAR(10);

-- 글쓴이도 자기 글의 댓글을 닫을 수 있는 게시판(게시판 설정, 기본 끔: 관리자만 닫음).
ALTER TABLE boards ADD COLUMN author_closes_comments BOOLEAN DEFAULT FALSE NOT NULL;

-- 그때 다른 회원의 댓글이 이만큼은 달려 있어야 글쓴이가 닫는다(댓글을 아예 안 받으려고 닫지 못하게). 0은 제한 없음.
ALTER TABLE boards ADD COLUMN close_comments_from INTEGER DEFAULT 10 NOT NULL;
