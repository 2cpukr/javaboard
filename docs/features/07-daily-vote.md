# A vs B (Daily vote)

둘 중 하나를 고르는 투표입니다. 교체 기간(`minigame.vote.days`, 기본 7일, 1~30, 사용자 결정 2026-12-28)마다 다음 vs로 바뀝니다. 코드의 이름은 처음의 `DailyVote` 그대로입니다. 질문은 회원이 올리고 추천으로 정해져, 관리자가 꼭 할 일은 없습니다(사용자 결정 2026-12-28).

- 화면 `/games/vote`(`DailyVoteController`, `templates/games/vote.html`, `src/main/tailwind/daily-vote.css`): 지금 걸린 둘(제목은 "12월 28일 ~ 1월 3일"), 다음 후보(추천 많은 순, 10개씩), 지난 투표("지난 vs" 상자, 5개, 더보기 30개, 회원이 올린 것은 지금 것도 닉네임을 보임). 누구나 보고, 하는 것은 로그인한 회원입니다. 미니 게임 틀(`MiniGame`·`MiniGameSettings`)에 붙고, 순서(`order()`)가 0보다 작아 바로가기 아이콘이 출석체크 왼쪽에 섭니다. 규칙은 PC에서는 두 상자 아래 "투표 방법"에 늘 보이고, 휴대폰에서는 물음표 뒤에 있습니다(숫자는 설정값, 문구는 사용자 결정). 신고 몇 번에 내려가는지는 일부러 노리지 못하게 적지 않습니다.
- 추천·투표·신고·삭제는 누른 자리에서 보내고 바뀐 부분만 바꿉니다(`swap-parts.js`). 한 일과 거절된 까닭은 토스트(`voteNotice`).
- 투표(`DailyVoting`): vs 하나에 한 번, 바꿀 수 없음. 결과는 고른 뒤에만 보입니다. 누른 화면의 투표 번호를 함께 보내, 그사이 vs가 바뀌었으면 세지 않고 알립니다(409).
- 걸기(`DailyVotePicker`, 매일 저장 시간대 00:00:01에 기간이 끝났는지 보고 끝났으면 다음 것, 서버가 꺼져 있었으면 처음 연 사람이 걸게 함, 날짜 UNIQUE라 한 번만). `daily_votes.vote_date`는 걸린 첫날이고 끝나는 날은 지금 설정으로 셉니다. 기간을 줄이면 걸려 있는 것이 바로 끝날 수 있습니다:
  1. 추천을 `min_recommends`개 이상 받은 후보 중 가장 많은 것(같으면 먼저 올린 것)
  2. 없으면 쌓아 둔 질문의 다음 것(`DailyVoteStock`, `resources/minigame/daily-vote-questions.txt` 100개). 사이트는 `javaboard.daily-vote.questions`에 자기 파일(예: `classpath:minigame/my-questions.txt`, 한 줄에 `A | B`)을 적음
  3. 쌓아 둔 것을 다 쓰면 1년 전에 걸려 있던 투표, 그것도 없으면 쌓아 둔 것을 처음부터
- 후보(`DailyVoteCandidates`·`DailyVoteText`): 한쪽 15자까지, 링크와 금지어 거절, 같은 후보가 기다리고 있으면 거절. 회원마다 7일에 하나, 기다리는 동안 올린 사람이 지울 수 있음. 교체 기간의 10배(적어도 30일) 동안 걸리지 못하면 지워집니다. 새 회원(`posting.new_member_days`)은 후보·추천·신고를 할 수 없고 투표만 합니다.
- 고치기(`DailyVoteCandidates.edit`, `/games/vote/candidates/{id}/edit`, 올리기 칸에 채워 보임): 올린 회원이 추천과 신고를 하나도 받지 않은 동안 글자와 사진을 고칩니다(올릴 때와 같은 검사, 사용자 결정 2026-12-28). 신고받아 못 고치는 것은 "확인 중"이라고만 알립니다. 고친 횟수(`edits`)를 추천·신고와 함께 보내, 옛 내용을 보고 누른 것은 세지 않고 알립니다(409).
- 사진(`DailyVotePhotos`, 표 `daily_vote_photos` V173, 사용자 결정 2026-12-28): vs마다 한 장, 걸린 vs에는 크게 보이고 후보 목록에는 작게 보입니다(누르면 `photo-window.js`). 올릴 때 회원이 선택으로 붙이고(10MB, 하루 업로드 한도에 셈, 보내기 전에 `daily-vote.js`가 폭 1200으로 줄임), 관리자(아래 "내리기"와 같은 권한, `DailyVotePhotoDesk`)는 사진이 없는 후보와 지금 걸린 vs(쌓아 둔 질문도)에 넣거나 사진만 내립니다(감사 로그 `DAILY_VOTE_ADMIN_PHOTO`, `DAILY_VOTE_ADMIN_PHOTO_REMOVE`). 후보가 지워지거나 내려가면 바로, 걸린 기간이 끝나면 밤에 파일까지 지웁니다. `/games/vote/photos/{id}`는 화면처럼 누구나 봅니다.
- 추천(`DailyVoteMarks`): 하루 `daily_recommends`번, 다시 누르면 취소, 자기 후보는 안 됨.
- 신고: 한 번에 `report_points`점을 내고(기본 100, 비추천처럼 쓰지 않게, 확인 창에 보임, 모자라면 할 수 없음) `report_days`일(기본 7) 안에 후보가 내려가거나 올린 사람이 지우면 돌려받습니다. 기한이 지난 신고는 세지 않고 돌려주지도 않으며, 같은 후보를 다시 신고할 수 없습니다. 기한 안의 신고가 `reports`번이면 저절로 내려갑니다. 이미 걸려 있는 것이면(걸린 기간 내내) 남은 기간은 쌓아 둔 질문으로 바뀌고 그때까지의 표는 지워집니다(다시 고를 수 있지만 포인트는 그 기간에 한 번), 걸려서 받은 포인트(올린 회원, 추천한 회원)는 회수합니다. 지난 투표는 신고할 수 없습니다. 누가 신고할 수 있는지는 신고 정책(`ReportLimits`)을 따르고, 신고 관리 메뉴를 다룰 수 있는 관리자(관리자로 로그인한 상태)에게는 "신고" 대신 "내리기"가 보이고 누르면 바로 내려갑니다(자기 것도, 지금 걸린 것도, 쌓아 둔 질문은 빼고, 감사 로그 `DAILY_VOTE_ADMIN_REMOVE`). 신고는 글 신고와 같은 표(`board_reports`, 대상 `VOTE`, V172)에 남아 관리자 "신고 관리"와 대시보드 할 일에 함께 나오고(`DailyVoteReported`가 `ReportedKind`로 붙음), 거기서 "내리기"나 "조치 불필요"를 누릅니다. 조치 불필요로 한 신고와 허위신고로 표시한 신고는 세지 않고 돌려주지도 않습니다. 내려가면 남은 신고는 처리 완료가 됩니다.
- 포인트(`DailyVotePoints`, 사유 `DAILY_VOTE`, 대상 `걸린 첫날:vote|pick|photo|recommend`와 `report:후보`, 한 번씩만): 투표 2, 걸린 후보를 올린 회원 100(자기 사진까지 올렸으면 합쳐서 150, 관리자가 넣은 사진은 100), 그 후보를 먼저 추천한 5명 10, 나머지 추천한 회원 2(걸 때 `PointLedger.applyAll`로 한꺼번에). 걸려 있는 동안 회원의 사진만 내려가면 더 받은 50만 회수합니다. 포인트가 꺼져 있으면 포인트 없이 돌아갑니다. 포인트 정책 화면에 규칙이 나옵니다(`DailyVotePointPolicy`).
- 설정(관리자 "미니 게임", 기본 꺼짐): `minigame.vote.enabled`, `days`, `vote_points`, `pick_points`, `photo_points`, `recommend_points`, `recommenders`, `others_points`, `min_recommends`, `daily_recommends`, `reports`, `report_days`, `report_points`.
- 표(V171): `daily_votes`(걸린 투표와 표 수), `daily_vote_candidates`(후보), `daily_vote_marks`(추천), `daily_vote_ballots`(지금 걸린 것에서 누가 무엇을 골랐는지).
- 개인정보: 누가 무엇을 골랐는지는 그 vs가 끝나면 지우고 표 수만 남깁니다. 추천한 회원은 걸린 기간이 끝나면, 내려간 후보는 7일 뒤에, 걸린 후보(올린 회원의 이름을 보이려고)는 더보기에 나오는 동안(교체 기간의 31배)이 지나면 지웁니다. 회원을 완전히 지우면 `DailyVoteMemberCleaner`가 함께 지웁니다. 신고 기록은 글 신고와 똑같이 남고 회원 번호만 비웁니다. 금지어의 "저장된 것에서 찾기"에 후보도 들어갑니다(`DailyVoteWordScan`).
- 앱에는 아직 화면이 없습니다(`inApp()` false).
