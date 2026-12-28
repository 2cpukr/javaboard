-- 비밀이 된 글을 댓글 단 회원도 계속 보는 게시판(게시판 설정, 기본 끔: 글쓴이와 관리자만).
ALTER TABLE boards ADD COLUMN secret_posts_shared BOOLEAN DEFAULT FALSE NOT NULL;

-- 그런 게시판에서 글쓴이가 비밀글로 바꾼 글. 바꿀 때 적으므로 설정을 켜기 전에 비밀이 된 글과 관리자가 잠근 글은 열리지 않는다.
ALTER TABLE articles ADD COLUMN secret_shared BOOLEAN DEFAULT FALSE NOT NULL;

-- 다른 회원의 댓글이나 답글이 달리면 글쓴이가 글을 고치지 못하는 게시판(게시판 설정, 기본 끔).
ALTER TABLE boards ADD COLUMN lock_answered_posts BOOLEAN DEFAULT FALSE NOT NULL;
