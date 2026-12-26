# 투표 (Polls)

- V20 `polls`/`poll_options`/`poll_votes`/`poll_vote_options`, `boards.use_poll`(`Board.allowsPolls`, 기본 끔, 끄면 새 투표만 막음); `domain|repository|dto|service/poll`, `PollController`, `board/poll.html` + `fragments/poll :: panel`.
- 글쓴이가 자기 글에 하나(UNIQUE `article_id`), 글 아래 "투표" 버튼: 제목(100자), 시작(비우거나 지난 시각이면 지금), 마감(시작 뒤, 최대 1년; 서비스 시간대 `DisplayTime.fromInput`/`toInput`), 항목 2~10개(100자, 빈 칸 제외, 중복 불가), 하나만 또는 최대 N개(`max_choices`, 2~항목 수), 결과 공개(`PollResultVisibility`: ALWAYS·AFTER_VOTE·AFTER_CLOSE; 마감 뒤에는 누구나).
- 만들기·수정은 보던 글 위에 창으로 뜸(사용자 결정 2026-12-26, `site-ui/form-window.js`; 새 탭이나 스크립트가 없으면 `board/poll.html` 화면). 창은 같은 주소에 JSON으로 보내고 `SentAnswer`를 받음. 마감은 하루·3일·1주일(처음 값)·한 달 단추나 날짜·시·분으로 고르고(`when-pick.js`), 항목 칸은 3개부터 "항목 더하기"로 10개까지(`poll-form.js`).
- 투표(`PollVoteService`): READ가 있는 로그인 회원(글쓴이 포함)이 진행 중에 한 번(UNIQUE `poll_id`+`user_id`, 고른 항목은 `poll_vote_options`), 바꾸거나 취소할 수 없음. 무기명: 항목별 수·비율과 참여 인원만(작성자·관리자에게도 누가 골랐는지 안 보임), 내가 고른 항목은 나에게만 "내 선택".
- 수정(`PollService`): 참여자가 없으면 모두, 생기면 마감만("마감 일시 변경", "지금 마감"), 마감 뒤에는 불가. 삭제: 글쓴이는 참여자가 없을 때만, MANAGE는 언제나. 글을 지우면 투표도(`ArticleDeletingEvent`, `ArticleService.delete`), 다른 회원이 참여했으면 글쓴이는 글을 지울 수 없습니다.
- 글 화면의 참여 인원·항목별 수는 서버 메모리에 5초 둡니다(`PollTallies`, `javaboard.poll.tally-cache`, 0s면 끔). 그 서버에서 누가 투표하면 바로 새로 세고, 다른 서버에는 최대 5초 늦게 보입니다. 투표할 수 있는지·이미 했는지·고칠 수 있는지는 늘 표에서 확인합니다.
- 글을 복사·이동하면 투표도 복사하고(`PollCopier`), 마감 알림을 이미 처리한 투표(알렸거나 글쓴이가 직접 마감)는 새 글에서 다시 알리지 않습니다.
- 완전 삭제된 회원의 참여는 지웁니다(`PollMemberCleaner`). 감사 없음.
- 관리자 "투표 모아 보기"(메뉴 `polls`, 그룹 게시판, `GET /admin/polls`·`/admin/polls/{id}`, `PollAdminPageController`, `PollAdminService`, `admin/polls.html`·`admin/poll.html`): 최신순, 게시판·상태(전체·진행 중·마감) 거르기, 제목·게시판·글 링크·기간·상태·참여 인원(`PollRepository.findAdminRows`, `PollRow`, 참여 수는 쪽마다 한 쿼리 `PollVoteRepository.countByPolls`). 결과 화면은 항목별 수·비율만(무기명 그대로). 보이는 게시판(`ManagedBoards`, 사용자 결정): 최고 관리자는 모든 게시판, 다른 관리자는 그 계정이 회원 ACL로 MANAGE를 가진 게시판(게시판 그룹 MANAGE 포함)만, 밖의 투표는 404. 보기 전용이라 감사 없음.
- 구성: 게시글 투표(`domain/poll`, `repository/poll`, `dto/poll`, `service/poll`, `controller/board/PollController`): 만들기·수정·마감·삭제 `PollService`, 투표 `PollVoteService`, 글 화면 패널·수정 폼 값 `PollQueryService`, 회원 완전 삭제 `PollMemberCleaner`. 게시판 모듈은 투표를 모르고 글 삭제 직전에 `ArticleDeletingEvent`만 발행(투표 모듈이 거부하거나 정리)
