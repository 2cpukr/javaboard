# 게시판 스킨 (Skins)

- V33 `boards.skin`(기본 `basic`), `service/board/skin`. 스킨은 코드에만 있고 올리지 않습니다. 목록 모양과 그 스킨의 기능만 바꾸고 글·쓰기·권한 규칙은 같습니다.
- `BoardSkins`가 `BoardSkin` 빈을 `@Order`(관리자 선택 순서)로 모읍니다. 8종: 기본 `basic`, 갤러리 `gallery`, Q&A `qna`, 1:1 문의 `inquiry`, 상담 문의 `guest_inquiry`, 중고장터 `market`, 구인 `jobs`, 한줄 `oneline`. 대화상자의 "스킨"은 이름 단추로 모두 펼쳐 두고(`admin/skin-choice.html`, 최신글 스킨도 같음), 고른 스킨의 설명(`Skin.description`)을 아래 한 줄로 보입니다. 스킨이 아닌 값은 400 "스킨을 다시 고르세요.", 없어진 스킨 값은 기본으로 보입니다.
- `board/list.html`이 화면 틀을 두고 스킨 조각을 넣습니다(`th:replace="~{__${skinList}__}"`, 이름은 코드에서만). 스킨을 고르면 권장 설정이 채워지고(`BoardSkin.suggestedSettings`, 스킨 단추의 `data-settings`, `board-skin-change.js`; 저장 전에 바꿀 수 있음), 꼭 필요한 설정은 저장 때 확인합니다(`BoardSkin.requireSettings`, 400).
- 갤러리: 공지는 위에 줄로, 글은 카드(휴대폰 2·태블릿 3·PC 4칸)로 첫 그림 — 첫 이미지 첨부, 없으면 글의 첫 편집기 이미지(먼저 올린 것), 없으면 빈 그림 — 과 제목(답글·댓글·N 표시; 휴대폰과 세운 태블릿은 두 줄까지, 카드의 글자 자리는 모두 같은 높이 `.gallery-text`), 레벨·닉네임, 날짜. 그림은 READ가 필요해 LIST만 있으면 빈 그림입니다. 그림은 따로 작은 사본이 아니라 게시판 너비 이미지입니다.
- 게시판에 글이 있는데 스킨을 바꾸는 것은 막지 않습니다. 새 스킨이 같은 여분 칸을 다르게 읽을 수 있으니 주의합니다.
