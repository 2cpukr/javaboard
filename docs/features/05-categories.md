# 게시판 카테고리 (Categories)

- 글의 분류(예: 서버·네트워크). 게시판마다 켜며 처음은 꺼짐(사용자 요청 2026-12-22, 시안 A안). V119 `boards.category_mode`(`domain/board/CategoryMode`: `OFF`·`OPTIONAL` 선택·`REQUIRED` 필수), `board_categories`(이름 30자 이하, 게시판마다 50개까지, 순서), `articles.category_id`.
- 회원 쪽은 `service/board/BoardCategories`(고를 목록, 폼 칸, 글 저장·복사 때의 처리), 관리자 쪽은 `BoardCategoryAdmin`(`BoardAdminService`와 같은 트랜잭션).
- 글쓰기: 첫 글의 폼만 제목 위에 "카테고리"를 보입니다(`dto/board/CategoryField`, 스킨 칸과 같은 `fragments/skin :: fields`, `extras[category]`에 **이름**). 그래서 스킨의 칸 이름으로 `category`는 쓸 수 없습니다(`BoardSkins`가 기동 때 거부).
  - 필수면 안 고른 글을 거부합니다(공지는 안 골라도 됨). 목록에 없는 이름은 늘 거부합니다.
  - 수정 때 칸이 아예 안 오면(이 칸을 모르는 앱) 지금 값을 둡니다.
  - 답글은 고르지 않고 첫 글의 것을 따르며, 첫 글의 카테고리를 바꾸면 답글도 함께 바뀝니다(답글의 수정 시각은 그대로).
- 목록: 위에 단추 줄(전체 + 카테고리, `fragments/board :: categories`), 제목 앞에 이름(`:: category`). `?category=<id>`로 좁히고(그 게시판에 없는 id는 전체), 공지는 그대로 첫 쪽 맨 위에 보이고, 그 카테고리의 글이면 제자리에도 있습니다. 쪽·검색·글 보기·목록으로 돌아가기가 카테고리를 지킵니다(`ArticleSearch.category`, `TextSearch.link`). 글 보기는 제목 아래 값 상자에 보입니다.
- 성능: 카테고리를 쓰는 게시판만 목록마다 쿼리 하나(안 쓰면 0, `PageQueriesTest`), 카테고리의 목록과 수는 색인 `idx_articles_category_order`로.
- 복사·이동: 대상 게시판에 같은 이름이 있으면 그것, 없으면 없음(필수 게시판이어도).
- 관리자(게시판 창 "글쓰기" 묶음, `boards-ui/board-categories.js`): 안 씀·선택·필수, 추가·이름 변경·▲▼·삭제. 저장을 눌러야 반영되고, 이름을 바꾸면 그 글도 새 이름으로 보입니다. 삭제한 카테고리의 글은 카테고리 없이 남습니다. 켜려면 하나 이상 있어야 하고 같은 이름(대소문자 무시)은 안 됩니다. 안 씀으로 바꿔도 목록과 글의 값은 남아 다시 켜면 그대로입니다.
  - 다른 게시판 설정 복사는 그 게시판의 이름 가운데 없는 것만 더합니다(있던 카테고리와 글은 그대로).
  - 글 폼을 쓰지 않는 스킨(한줄, 상담 문의)에서는 켤 수 없습니다.
- 앱: 게시판 정보 `fields`의 첫 칸으로 나와 앱이 스킨 칸처럼 그리고 `extras.category`로 보냅니다. `categories`(id·이름)와 목록의 `?category=`, 글 줄의 `categoryId`도 줍니다.
- 테스트: `BoardCategoryTest`, `PageQueriesTest`, `PostgresFlywayMigrationTest`(V119), 화면 `BoardFeaturesBrowserTest`·`AdminBoardsBrowserTest`.
