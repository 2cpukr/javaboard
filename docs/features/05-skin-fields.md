# 스킨 여분 칸 (Skin fields)

- V44 여분 칸; `domain/board/ExtraColumn`, `ArticleExtras`, `service/board/skin/SkinField`, `SkinFields`, `fragments/skin.html`.
- 글마다 자기 값을 두는 스킨(중고장터 상태, Q&A, 구인 정보)은 `BoardSkin.fields()`에 선언합니다 — `SkinField.text`/`number`/`date(name, label, column)`와 `mandatory()`, `maxLength(n)`(255 이하, 기본 100), `choices(...)`, `range(min, max)`(숫자, 기본 0 이상), `matching`, `explained`(이름을 칸 안에 적은 좁은 칸과 옆의 작은 안내). 저장 칸: 텍스트 `TEXT_1..5`(`articles.extra_1..5`), 정수 `NUMBER_1..2`(`extra_num_1..2`, 정렬·범위용), 날짜 `DATE_1`(`extra_date_1`). 한 스킨의 이름과 칸은 겹치면 안 됩니다(`BoardSkins`가 기동을 멈춤).
- 글 폼은 제목 아래에 칸을 보이고(`extras[name]`, 숫자는 쉼표 허용, 날짜는 날짜 선택; 등록하지 못한 글에도 남음), 서버는 저장 때(`ArticleSavedEvent`, 같은 트랜잭션) 필수·목록·길이·제어 문자·금지어·숫자 범위·날짜를 검사합니다(칸 옆 409, 저장 안 함). 글 화면은 정한 값을 제목 아래 보입니다(숫자는 천 단위 쉼표). 스킨이 `rewardBox`를 주면 그 줄 대신 제목 오른쪽 끝에 작은 상자를 보입니다(Q&A). 목록에 보일지는 스킨의 목록 조각이 정합니다.
- 선언하지 않은 칸은 그대로 둡니다. 복사·이동은 두 게시판의 스킨이 같을 때만 값을 두고 아니면 비웁니다. 스킨은 게시판마다 칸을 좁힐 수 있습니다(`BoardSkin.fields(Board)`, 예: Q&A 포인트는 포인트가 켜졌을 때만, 게시판 한도 안에서).
- **규칙:** 글마다 값이 필요한 스킨은 먼저 여분 칸을 씁니다. 새 칸은 여분 칸이 못 담는 것만(DB가 지켜야 하는 FK, 글마다 여러 값 → 자기 테이블, 더 많은 정렬용 숫자·날짜). FK 없이 둔 id(Q&A 채택 댓글, 1:1 문의의 답변할 것이 없는 댓글)는 행이 없어도 견뎌야 합니다. 개인정보 칸(예: 구인 연락처)은 비회원에게 숨기고 회원 완전 삭제 때 비워야 합니다(`MemberDataCleaner`).
