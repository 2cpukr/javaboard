# 글쓰기 양식과 안내문 (Write templates and post notices)

- V45 `boards.write_template`·`write_template_enabled`·`post_notice`·`post_notice_position`, `service/board/text/{BoardWriteTextService, WriteTemplates}`, `dto/board/{BoardWriteTexts, PostNotice}`. 게시판 관리의 "양식" 버튼(대화상자 `#write-texts-dialog`, `board-write-texts.js`, `GET`/`PUT /api/admin/boards/{id}/write-texts`, 감사 `BOARD_WRITE_TEXTS_UPDATE` — 길이만, 글은 기록하지 않음).
- 줄바꿈이 있는 일반 텍스트: 양식 5,000자, 안내문 3,000자 이하. 글 없이 켜면 400.
- 글쓰기 양식: 켜져 있으면 새 글의 본문 칸이 양식으로 시작합니다(`WriteTemplates.startingContent`; 웹편집기는 문단으로; 상담 문의 폼도). 답글·수정은 아닙니다. 글은 보낸 그대로 저장하고, 새 첫 글의 본문이 양식 그대로면(공백·줄바꿈 무시) 본문 칸 옆에 "양식의 빈 곳을 채워 주세요."(409, 저장 안 함; 편집기가 본문을 정한 뒤 검사, `EditorContentService.ORDER`).
- 안내문: 글 위(TOP, 위 이미지 앞)·아래(BOTTOM, 아래 이미지 뒤)·둘 다(BOTH)·안 보임(NONE). 글에 저장하지 않아 바꾸면 모든 글에 바로 반영됩니다. 웹 주소는 링크(새 탭, `rel=noopener nofollow ugc`), 나머지는 글자(`fragments/board :: postNotice`). 글 화면이 없는 한줄 게시판에는 보이지 않습니다.
  - 글을 쓸 때도(사용자 요청 2026-12-26): 글쓰기·답글·수정 화면은 위·아래 어느 쪽을 골랐든 상자 맨 위의 띠로 한 번 보입니다(`postNotice(notice, 'form')`, 여섯 줄이 넘으면 그 안에서 스크롤, `PostFormPage`). 앱은 게시판 정보의 `postNotice`로 같은 자리에 보입니다. 자기 폼을 쓰는 상담 문의에는 없습니다.
- 기간·기기·통계가 필요한 광고는 배너로 합니다(글 위·아래 배너 위치는 다음 후보).
