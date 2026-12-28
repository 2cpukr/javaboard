-- Q&A 질문에 걸린 포인트의 내역이 보관 기간(log.point_retention_months)이 지나 지워져도 걸었다는 것은 남도록,
-- 이미 건 질문을 point_once에 적는다(새로 거는 것은 걸 때 적음, QnaHolds).
INSERT INTO point_once (user_id, ref_type, ref_id, ref_action, created_at)
SELECT user_id, ref_type, ref_id, ref_action, MIN(created_at)
FROM point_histories WHERE ref_type = 'ARTICLE' AND ref_action = 'QNA_HOLD'
GROUP BY user_id, ref_type, ref_id, ref_action;
