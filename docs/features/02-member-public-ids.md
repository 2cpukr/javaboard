# 회원 공개 ID와 회원 메뉴 (Member public ids)

- V52 `users.public_id`(VARCHAR(22), 유일 `uk_users_public_id`): 16바이트 무작위 값의 URL-safe Base64(`domain/member/MemberPublicId`). 새 계정은 저장할 때(`User.@PrePersist`), 그 전 계정은 기동 때 500개씩(`MemberPublicIdInitializer`) 채웁니다.
- 사이트 화면과 앱 API는 다른 회원을 공개 ID로만 가리킵니다. 로그인 아이디와 숫자 id(`users.id`)는 화면·링크·`data-*`에 넣지 않습니다(자기 아이디는 내 정보·사이드바에만). 값을 바꿔 넣어 회원을 훑을 수 없습니다.
- 찾기: `MemberDisplayNames.byPublicId`(형식이 틀리거나 없거나 탈퇴한 회원은 없음 → 404). 글쓴이 이름(`MemberDisplayNames.Author.key`)에 함께 실려 `ArticleView`·`ArticleRow`·`CommentView`의 `authorKey`가 됩니다(방문자 이름·탈퇴 회원·프로필 없는 관리자는 `null`).
- 회원 메뉴: 글 보기의 글쓴이, 댓글 글쓴이, 목록(기본·갤러리·한줄·문의 스킨)과 사이트 검색 결과의 글쓴이 이름(`fragments/member :: name(name, key, messaging, boardCode, nameClass, profile, icon, gone, level)`, `role="button"` span)을 누르면 `site-ui/common.js`가 메뉴 하나를 띄웁니다. 메뉴 맨 위에 닉네임과 레벨("Lv n" 또는 레벨 이름)이 나와, 아이콘만 보이는 회원도 누구인지 알 수 있습니다(사용자 결정 2026-12-26; 메뉴의 낭독기 이름도 같음). 휴대폰(768px 미만) 목록에서는 닉네임을 눌러도 글이 열립니다([휴대폰 화면](02-phone-pages.md)).
  - 로그인한 계정에게만(`siteMember`): 비로그인 방문자에게는 이름이 그냥 글자이고 눌러도 아무것도 없습니다(사용자 결정 2026-12-19, 예전 "방문자에게도 쪽지 쓰기"를 바꿈; 앱도 로그인하지 않으면 이름을 눌러도 프로필 팝업 없음).
  - "쪽지 쓰기"(자기 이름이 아닐 때, `MessageBadgeAdvice`의 `messageMenu`: 최고 관리자를 뺀 모두), "작성글 보기"(그 게시판), "차단하기"(쪽지를 쓰는 로그인 계정, `GET /members/{publicId}/block` → 마이페이지 차단 화면에 닉네임을 채움; 차단한 회원이면 "차단 풀기" → 차단 화면), "프로필 보기"(공개 프로필이 있을 때, [회원 프로필](02-member-bio.md)).
  - 링크는 `MemberMenuController`의 `GET /members/{publicId}/message`(→ `/messages/write?to=<닉네임>`)와 `GET /members/{publicId}/posts?board=<code>`(→ 게시판 글쓴이 검색 `field=AUTHOR&q=<닉네임>`).
  - 닉네임은 화면에 이미 보이는 값입니다.
- 앱 API: 글·목록·댓글 응답의 `authorKey`가 공개 ID입니다. 작성글 보기는 `GET /api/v1/boards/{code}/articles?author=<공개 ID>`(그 게시판 글쓴이 검색, `field`·`q` 대신), 쪽지 쓰기는 `GET /api/v1/messages/compose?toKey=<공개 ID>`(받는 사람 닉네임을 채움), 쪽지 차단 풀기는 `DELETE /api/v1/messages/blocks/{공개 ID}`. 없거나 탈퇴했거나 형식이 틀린 값(숫자 id, 아이디 포함)은 404(`MemberDisplayNames.nicknameByPublicId`). 앱 응답에 다른 회원의 아이디·숫자 id는 없습니다(`AppMemberKeyTest`).
