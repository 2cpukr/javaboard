# 글쓰기 양식과 안내문 (Write templates and post notices)

- V45 `boards.write_template`·`write_template_enabled`·`post_notice`·`post_notice_position`, `service/boardtext/{BoardWriteTextService, PostNotices}`, `service/board/text/WriteTemplates`, `dto/board/{BoardWriteTexts, PostNotice}`. 게시판 관리의 "양식" 버튼(대화상자 `#write-texts-dialog`, `board-write-texts.js`, `GET`/`PUT /api/admin/boards/{id}/write-texts`, 감사 `BOARD_WRITE_TEXTS_UPDATE` — 길이만, 글은 기록하지 않음).
- 양식 5,000자, 안내문 3,000자 이하. 글 없이 켜면 400.
- 입력 방식(사용자 요청 2027-01-02): 둘을 따로 텍스트(줄바꿈이 있는 일반 텍스트) 또는 웹편집기로 씁니다. 웹편집기로 쓴 것은 문서 JSON을 `write_template_doc`·`post_notice_doc`(V223, 텍스트면 null)에 두고, 그 글자를 늘 `write_template`·`post_notice`에 함께 둡니다(서버가 문서에서 뽑음, 보낸 글자는 쓰지 않음). 그래서 꾸민 모양을 못 쓰는 곳(본문이 TEXT인 게시판, 앱의 일반 글 상자, 상담 문의, 빈 양식 검사)은 글자를 그대로 씁니다.
  - 허용 기능은 글과 같고(`editor.features`) 사진만 못 넣습니다(사진은 글이나 팝업에 딸린 것이라 둘 곳이 없음, 400). 방식을 바꾸면 쓴 글자가 옮겨집니다.
  - 본문이 TEXT인 게시판에서 양식을 웹편집기로 고르면 막지 않고 단추 옆 상자로 주의만 줍니다(사용자 결정 2027-01-02).
  - 나중에 그 기능을 끄면 양식은 글자만, 안내문은 허용된 것만 나옵니다.
- 글쓰기 양식: 켜져 있으면 새 글의 본문 칸이 양식으로 시작합니다(`WriteTemplates.startingForm`; 웹편집기 게시판은 꾸민 양식 그대로, 텍스트 양식은 문단으로; 상담 문의 폼은 글자만). 답글·수정은 아닙니다. 글은 보낸 그대로 저장하고, 새 첫 글의 본문이 양식 그대로면(공백·줄바꿈 무시) 본문 칸 옆에 "양식의 빈 곳을 채워 주세요."(409, 저장 안 함; 편집기가 본문을 정한 뒤 검사, `EditorContentService.ORDER`).
- 안내문: 글 위(TOP, 위 이미지 앞)·아래(BOTTOM, 아래 이미지 뒤)·둘 다(BOTH)·안 보임(NONE). 글에 저장하지 않아 바꾸면 모든 글에 바로 반영됩니다. 텍스트 안내문의 웹 주소는 링크(새 탭, `rel=noopener nofollow ugc`), 나머지는 글자이고, 웹편집기로 쓴 것은 글 본문처럼 HTML로 보입니다(`PostNotices`, `fragments/board :: postNotice`). 글 화면이 없는 한줄 게시판에는 보이지 않습니다.
  - 글을 쓸 때도(사용자 요청 2026-12-26): 글쓰기·답글·수정 화면은 위·아래 어느 쪽을 골랐든 상자 맨 위의 띠로 한 번 보입니다(`postNotice(notice, 'form')`, 여섯 줄이 넘으면 그 안에서 스크롤, `PostFormPage`). 앱은 게시판 정보의 `postNotice`로 같은 자리에 보입니다. 자기 폼을 쓰는 상담 문의에는 없습니다.
- 기간·기기·통계가 필요한 광고는 배너로 합니다(글 위·아래 배너 위치는 다음 후보).
