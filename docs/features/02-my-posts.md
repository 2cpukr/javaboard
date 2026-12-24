# 내 글·내 댓글 (My posts)

- `/my/articles`, `/my/comments`(회원만; `MyBoardActivityController`, `service/board/MyBoardActivityService`, `my/activity.html`, 마이페이지 메뉴 `fragments/my :: tabs`): 본인이 쓴 글과 지우지 않은 댓글을 최신순 20개씩, 사이트 첫 화면의 최근 게시글처럼 한 줄에 제목·댓글 수·게시판 이름(흐리게, 휴대폰은 뺌)과 날짜(조회수는 글 보기에서). 지금 READ할 수 있는 열린 게시판 것만(사이트 검색과 같음, 권한이 없어진 게시판은 빠짐), 게시판별 탭과 개수(`?board=`, `fragments/board :: boardTabs`, 사이트 검색과 공유). 첫 화면(`/my`)의 상자에는 최근 5개씩(`MyBoardActivityService.newest`). 댓글은 본문과 글 제목을 보이고 `?comment=<id>#comment-<id>`로 링크합니다(그 댓글의 페이지). `author_id` 인덱스(V9, V10, 게시판 파티션마다 유지)를 씁니다.
