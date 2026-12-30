# 구인 게시판 (구인 boards)

- 스킨 `jobs`, `JobBoardSkin`, `service/board/jobs/JobPostings`, `JobController`, `board/skins/jobs.html`, `board/closed.html`(목록은 기본).
- 글마다 필수 마감일(`extra_date_1`, `SkinField.date`). 새 글 폼은 게시판 기본 구인 기간(스킨 설정 `defaultDays`, 1~365, 기본 28, `BoardSkin.startingExtras`) 뒤 날짜로 시작합니다. 새 글은 오늘 이전 불가, 365일 넘게 뒤도 불가(칸 옆 409).
- 글쓴이나 게시판 관리자가 "마감"(확인, `POST /boards/<code>/<id>/close`, `extra_1` = `CLOSED`, 되돌릴 수 없음, 감사 `JOB_CLOSE`; 다른 사람 403, 다른 스킨 404)으로 바로 닫습니다.
- 글 제목 아래의 한 줄에 마감일과 상태("모집중"·"마감됨"·"기간 만료")를 글자로 보이고, 오른쪽 끝에 "마감" 버튼이 있습니다(`board/skins/jobs.html`). 상태를 알약 모양으로 두면 버튼처럼 보여서 글자로 했습니다(사용자 결정 2026-12-30, 앱도).
- 마감했거나 마감일이 지난(서비스 시간대; 고쳐서 날짜를 옮기면 다시 열림) 글은 글쓴이, 게시판 관리자, 댓글 단 회원만 내용을 봅니다. 다른 사람은 `board/closed.html`(제목, 글쓴이, 시각과 "마감된 공고입니다." 또는 "기간이 지난 공고입니다.", `BoardSkin.closedNotice`)을 보고, `SecretReaders`가 `ClosedPostException`으로 막아 파일·이미지·댓글·추천도 닫히며 사이트 검색에 본문 조각이 나오지 않습니다. 이런 글은 게시판·사이트 검색에서 제목으로만 찾습니다(글쓴이·관리자는 본문으로도, `SecretReaders.searchable`, `BoardSkin.openPosts`). 목록은 제목 뒤에 `~M.d`, "마감" 또는 "기간 만료". 제목만 남은 `board/closed.html`은 `noindex`(설계 검토 21 R06, 내용 없는 200 화면이 검색에 쌓이지 않게).
- 아직 없음: 마감 글 다시 열기, 마감 전 알림.
