# 닉네임 아이콘 (Member icon)

- 관리자 설정 `member.icon_enabled`(`MemberIconSettings`, 기본 켬(새로 설치하는 사이트, 사용자 결정 2026-12-26; 그 전부터 쓰던 사이트는 저장된 값 그대로))가 켜져 있으면 회원이 내 정보 맨 위의 "아이콘 변경"에서 아이콘을 올리고 지울 수 있고, 글쓴이 이름(글 보기·댓글·목록·갤러리) 자리에 닉네임 대신 아이콘이 보입니다(`alt`·`title`은 닉네임, 누르면 회원 메뉴 그대로). 꺼지면 칸이 없고 `POST /my/icon`은 404, 이름은 닉네임(파일은 남김).
- 크기 설정: `member.icon_height`(표시 높이 기본 20px, 12~64), `member.icon_max_width`(최대 너비 기본 80px, 20~320). 파일은 PNG·JPEG·GIF·WebP(내용으로 판단, `ImageType`), 20MB까지(`MemberIconSettings.maxBytes`, 서버의 파일 한도가 더 작으면 그만큼)라 휴대폰 사진도 그대로 올립니다. 큰 사진은 필요한 크기로만 읽고(`UploadedPicture.read` → `ImageReaders.readScaled`), 한 번에 두 장씩만, 트랜잭션 밖에서 줄입니다. 화소가 너무 많으면(2억 5천만, WebP 1,600만) 거부.
- 비밀번호는 묻지 않습니다(바뀌어도 다시 올리면 되므로, 사용자 결정 2026-12-26).
- 저장(`MemberIconService.upload`): 2배(높이 40, 너비 160 안)로 비율대로 줄여 투명 배경 높이 꼭 2배의 PNG로 다시 그림(움직이는 GIF는 첫 장면만, 그림 안 숨은 내용 제거). 크기 설정은 그 뒤에 올리는 아이콘부터 적용. 파일은 `LevelIconStore`(공개 `/level-icons/<무작위>.png`, 1년 immutable 캐시)에, 이름은 V61 `user_profiles.icon_file`. 예전 파일은 커밋 뒤 지움, 감사 `MEMBER_ICON_UPDATE`, 회원 완전 삭제 때 `MemberAccountDataCleaner`가 파일도 지움.
- 큰 그림: 작은 아이콘 옆에 큰 화면용(너비 240·높이 120 안) PNG를 하나 더 둡니다. 이름은 작은 파일 이름에서 정해져(`PublicImageStore.nameBeside`) DB 칸이 없고, 파일이 없으면(이 기능 전에 올린 아이콘) `MemberIconService.largeUrl`이 작은 것을 줍니다. 지울 때도 둘을 함께. 쓰는 곳은 로그인 상자(닉네임 첫 글자 자리, 사용자 결정 2026-12-26; 긴 그림은 너비 80px까지 칸이 넓어짐)와 내 정보 맨 위. 로그인 상자의 아이콘은 프로필 카드 쿼리(`SessionAccount`)가 함께 읽어 추가 쿼리가 없습니다.
- 고치는 버튼(사진·저장·취소·지우기)은 모두 그림 바로 옆에 한 줄로 나오고, 그동안 이름은 숨습니다(휴대폰은 이름 아래 한 줄, 사용자 결정 2026-12-26).
- 안내 글에 닉네임 자리에 어울리는 비율을 알립니다("옆으로 긴 그림(4:1)이 잘 어울립니다", 최대 너비÷높이로 계산 `MemberIconSettings.wideShape`, 1.5:1보다 좁으면 안 보임). 올린 그림을 비율에 맞춰 자르는 기능은 만들지 않습니다(사용자 결정 2026-12-26).
- 로그인 상자의 그림(없으면 첫 글자)을 누르면 아이콘 고치는 칸이 열린 내 정보(`/my/profile?edit=icon`)로 갑니다. 아이콘을 끈 사이트와 최고 관리자에게는 링크가 없습니다.
- 고르면 바로 보이기: `site-ui/my-icon.js`가 고른 그림을 저장 전에 내 정보 맨 위에 보이고, "취소"하면 저장된 것으로 되돌립니다(브라우저가 못 읽는 그림이면 그대로 두고 서버가 판단).
- 표시: `fragments/member :: label(name, icon)`이 `<img srcset="주소 2x">`만 씀(src 없음 → 브라우저가 절반 크기로 그림; Tailwind가 `img{height:auto}`라 height 속성은 안 먹음). 쿼리: 글쓴이 이름 쿼리(`findNicknames`)가 `icon_file`도 같이 읽어 `Author.icon` → `ArticleRow`·`ArticleView`·`CommentView`의 `authorIcon`(없거나 꺼지면 `null`). 추가 쿼리 0개.
- 앱 API: 글·댓글 JSON에 `authorIcon`, `/api/v1/me/profile`의 `profile.iconUrl`. 앱에서 바꾸기는 `AppIconController`(`MemberIconService` 그대로): `GET /api/v1/me/icon`(`iconUrl`, `height`, `maxWidth`, `maxKb`), `POST /api/v1/me/icon`(multipart 칸 `file`, 거부는 400 problem detail), `DELETE /api/v1/me/icon`, 응답은 모두 같은 모양. 꺼지면 세 주소 모두 404(앱은 아이콘 칸을 숨김).
