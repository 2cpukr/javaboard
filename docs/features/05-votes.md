# 추천·비추천 (Votes)

- 추천·비추천(V16 `article_votes`, 글+회원 PK, `vote_type` UP/DOWN CHECK; 수는 `articles.recommend_count`/`disrecommend_count`에 같은 트랜잭션으로): 게시판마다 따로 켜고(`use_recommend`/`use_disrecommend`, `BoardVoting`, 기본 끔) 목록에 수를 보일지(`show_votes_in_list`) 정합니다.
  - `POST /boards/{code}/{id}/vote`(`ArticleVoteController`, `ArticleVoteService`)는 READ가 있는 로그인 회원, 자기 글은 불가.
  - 글 보기(웹): 수는 제목 아래 "조회" 옆(`fragments/post :: header`), 버튼(`#votes`)은 글 아래 버튼 줄에서 넓은 화면은 오른쪽 버튼들 맨 앞, 휴대폰은 왼쪽. 모양은 옆의 "목록"과 같고(그림·색·굵은 글씨 없음), 누른 것은 스크랩처럼 글자로만 "추천 취소"·"비추천 취소"입니다. 내 글에는 버튼이 없고 수만 보입니다(사용자 결정 2026-12-31).
  - 같은 버튼을 다시 누르면 취소, 다른 버튼이면 바뀜(`voteMessage`/`voteError` 플래시, `#votes`로).
  - 회원의 글 화면은 `site-ui/board.js`가 같은 폼을 `Accept: application/json`으로 보내 새로고침 없이 버튼의 글자(`data-on`/`data-off`, 스크랩과 같은 `showWord`)·수를 바꾸고 결과는 토스트, 거절은 버튼 아래(`voteInPlace`, 답 `{message, votes, error}`, 거절은 409; 같은 회원의 다른 요청이 먼저 처리된 409에는 지금 버튼 상태 `votes`도 담아 화면이 맞는 수를 보임).
  - 화면은 답을 받기 전의 클릭을 무시합니다.
  - 비로그인은 누르면 로그인으로 가고, 글쓴이에게는 버튼 없이 수만 글자로 보임(`.own-votes`, 사용자 결정 2026-12-29).
  - 감사 없음(테이블이 기록).
  - 글을 지우면 투표도 지우고, 완전 삭제된 회원의 것은 지우며 수를 줄입니다(`ArticleVoteMemberCleaner`).
