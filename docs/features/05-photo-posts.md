# 사진 글만 보기 (Photo posts)

- 목록을 사진이 있는 글로만 좁힙니다(사용자 요청 2026-12-24, 시안 B안). 게시판마다 켜며 처음은 꺼짐(V132 `boards.photo_filter`, 관리자 게시판 창 "목록" 묶음, 다른 게시판 설정 복사도 됨). 글 폼을 쓰지 않는 스킨(한줄, 상담 문의)에서는 켜도 단추가 안 나옵니다(`PostLister.offersPhotos`).
- 사진 있는 글: 이미지 첨부나 웹편집기 이미지가 있는 글(갤러리 목록이 그림을 찾는 `ArticleThumbnails`와 같은 기준). 댓글 사진은 세지 않습니다.
- `articles.has_photo`에 글을 저장할 때 적어 둡니다(`ArticlePhotos`, `ArticleSavedEvent.AFTER_FILES`). 단추를 끈 게시판도 적으므로 나중에 켜면 이미 쓴 글도 나옵니다. 복사·이동한 글은 원본의 값을 그대로 가집니다.
- 화면: 글 수 옆 "사진 글만" 단추(`fragments/board :: photoFilter`; 휴대폰과 세운 태블릿에서는 목록 맨 위 줄의 사진 아이콘, `board/list-box.html`), 다시 누르면 전체. 주소는 `?photos=true`이고 카테고리·검색과 함께 쓰며 쪽·글 보기·목록으로 돌아가기가 지킵니다(`ArticleSearch.photos`, `TextSearch.link`). 안 켠 게시판에서는 무시합니다.
- 좁힌 목록에는 공지 줄이 없습니다(사진이 있는 공지는 글 사이에 나옴). 남의 비밀글은 검색처럼 빠집니다(사진이 있는지 알리지 않음, 게시판 관리자는 모두 봄).
- 성능: 목록과 수는 색인 `idx_articles_photo`로 읽고 첨부 테이블을 보지 않습니다. 방문자 목록은 다른 목록처럼 몇 초 기억합니다.
- 앱: 게시판 정보의 `photoFilter`가 true면 단추를 두고 글 목록에 `photos=true`를 보냅니다.
- 테스트: `BoardPhotoFilterTest`, `PostgresFlywayMigrationTest`(V132), 화면 `BoardFeaturesBrowserTest`·`AdminBoardsBrowserTest`.
