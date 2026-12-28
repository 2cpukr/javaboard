-- 비밀 댓글을 글쓴이와 답글 받는 사람도 보는 게시판(게시판 설정, 기본 끔: 댓글을 쓴 사람과 관리자만).
ALTER TABLE boards ADD COLUMN secret_comments_shared BOOLEAN DEFAULT FALSE NOT NULL;

-- 그런 게시판에서 쓴 댓글을 더 볼 수 있는 두 사람: 그 글의 글쓴이와, 답글이면 답글을 받는 사람. 쓸 때 한 번 적으므로 설정을 켜기
-- 전에 쓴 비밀 댓글은 드러나지 않는다. 큰 파티션 표라 외래 키와 인덱스를 두지 않는다(완전 삭제한 회원의 users 행은 빈 채로 남음).
ALTER TABLE article_comments ADD COLUMN secret_writer_id BIGINT;
ALTER TABLE article_comments ADD COLUMN secret_to_id BIGINT;
