-- 오늘의 한 표의 신고도 신고 관리에서 함께 본다: 대상 VOTE(게시판·글 없음, target_id는 후보, target_author_id는 올린 회원).
ALTER TABLE board_reports DROP CONSTRAINT ck_board_reports_target;
ALTER TABLE board_reports ADD CONSTRAINT ck_board_reports_target CHECK (target_type IN ('ARTICLE', 'COMMENT', 'MESSAGE', 'VOTE'));

INSERT INTO board_reports (target_type, target_id, target_author_id, target_summary, reporter_id, status, created_at)
SELECT 'VOTE', c.id, c.author_id, c.choice_a || ' vs ' || c.choice_b, m.user_id, 'OPEN', m.created_at
FROM daily_vote_marks m JOIN daily_vote_candidates c ON c.id = m.candidate_id
WHERE m.kind = 'REPORT' ORDER BY m.id;
DELETE FROM daily_vote_marks WHERE kind = 'REPORT';
