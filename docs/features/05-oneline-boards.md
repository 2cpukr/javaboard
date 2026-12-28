# 한줄 게시판 (한줄 boards)

- 스킨 `oneline`, `OneLineBoardSkin`, `board/skins/oneline.html`. 글은 한 줄 텍스트(100자 이하 `OneLineBoardSkin.MAX_LENGTH`, 제목과 본문에 같이 저장)이고 목록 위 상자에서 씁니다(`POST /boards/<code>/lines`, `OneLineController`, Turnstile 글쓰기).
- 글쓴이는 자기 줄에서 고치고("수정"이 그 줄의 폼을 엶, `site-ui/board.js`; `POST /boards/<code>/lines/<id>`, 목록 페이지 유지), 글쓴이나 게시판 관리자가 그 자리에서 지웁니다(일반 `/delete`, 확인 뒤; 지운 뒤에도 보던 페이지 `?deleted&page=N`).
- 게시판 관리자(MANAGE)는 줄마다 "공지로"/"공지 해제"(관리자 표시, 일반 `/notice`)로 그 줄을 목록 위 공지로 올리거나 내립니다.
- 글 화면이 없습니다(`BoardSkin.postPages()` false): 목록에 글쓰기 링크가 없고, 쓰기·답글·수정 화면은 404, 글 링크(검색·알림·최근 글)는 그 줄이 있는 페이지의 `#line-<id>`를 엽니다(`ArticleListPage`, `?page=N#line-<id>`). 거부된 줄(빈 줄, 너무 김, 제어 문자, 금지어, 작성 제한)은 이유와 글을 보낸 상자 옆에 돌려줍니다(플래시 `lineError`, `lineText`, `lineEditing`). 댓글·답글은 없습니다.
- 줄의 모양은 다른 글 목록과 같습니다(작고 흐린 날짜, 휴대폰에서는 글쓴이도 작게 글 아래에 두고 줄 사이 선 없음).
- 사이드바의 바로가기 아이콘 줄 맨 앞(출석체크 왼쪽)에 아이콘으로 나옵니다(`OneLineBoardSkin.shortcutIcon`, `BoardShortcuts`, 휴대폰은 "게시판" 화면). 보는 사람이 목록을 볼 수 있는 한줄 게시판 중 메뉴 순서로 첫 하나이고, 볼 수 있는 것이 없으면 아이콘도 없습니다. 메뉴바(`site.menu`)에 적지 않아도 나옵니다.
- 권장 설정: 텍스트 편집기, 비밀글 끔, 전체 목록, 30개씩, 첨부·투표·추천·신고·스크랩·인기글 끔.
