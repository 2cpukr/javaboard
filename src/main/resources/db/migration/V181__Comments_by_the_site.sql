-- 회원이 아니라 사이트가 쓴 댓글(댓글 봇): 쓴 쪽의 키(예: comment-bot). 회원이나 비회원의 댓글은 NULL.
ALTER TABLE article_comments ADD COLUMN site_writer VARCHAR(30);

-- 댓글 봇은 이제 회원 계정 없이 이름만 정한다(minigame.comment_bot.name). 봇으로 쓰던 회원과 그 댓글은 그대로 남는다.
DELETE FROM site_settings WHERE setting_key = 'minigame.comment_bot.member';
