# 회원 프로필 (Member bio)

- 관리자 설정 `member.bio_enabled`(`MemberBioSwitch`, 기본 끔)를 켜고, 회원이 "자기소개 공개"를 체크해야 보입니다. 꺼져 있으면 내 정보에 줄 없음, `POST /my/bio`·`GET /members/{id}/profile` 404, `Author.profile`은 늘 false(쿼리 결과를 무시, 추가 쿼리 없음), 저장된 프로필은 그대로 둠.
- V60 `member_bios`(`user_id` PK·FK, `content` TEXT, `is_public`, 시각)와 `user_profiles.bio_shown`(공개이고 글자가 있을 때만 true). 쓰기는 `MemberBioService.save`만(`markBioShown`으로 함께 맞춤), 감사 `MEMBER_BIO_UPDATE`(내용은 기록 안 함). 회원 완전 삭제 때 `MemberAccountDataCleaner`가 지움, 탈퇴 회원은 이름이 "탈퇴한 회원"이 되어 보이지 않음.
- 내 정보 "자기소개" `POST /my/bio`(`BioForm`: `@PlainText`·`@NoBannedWords`, 길이 `MemberBioLimit` 설정 `member.bio_max_length` 기본 200자 10~5,000, 빈 글 허용). 회원이 텍스트와 웹편집기 중에서 고릅니다(사용자 결정 2027-01-02, 서명은 텍스트만).
  - 웹편집기는 굵게·목록·형광펜·글자색·링크만(그중 관리자가 허용한 것, `EditorBioDocuments.TOOLS`). 문서는 V226 `member_bios.content_doc`(텍스트로 쓰면 null), 거기서 뽑은 글자는 `content`에 함께 둡니다. 글자 수·금지어는 그 글자로 보고, 금지어는 링크 주소에서도 찾습니다. 문서는 JSON 10만 자까지.
  - 회원 모듈은 편집기를 모르고 `service/member/BioDocuments`에 묻습니다(구현 `service/memberbio/EditorBioDocuments`).
  - 관리자의 회원 수정 창과 금지어 "저장된 것에서 찾기"는 글자 아래에 링크 주소를 줄마다 붙여 봅니다. 관리자가 글을 고치면 텍스트가 됩니다.
  - 화면(사용자 결정 2027-01-02): "변경"을 누르면 글 상자가 상자 폭만큼 넓게 펼쳐지고, 저장은 오른쪽 끝의 진한 단추입니다(`my-page.css`의 `.my-text-*`). 평소에는 앞의 두 줄만 보입니다.
- 쿼리: 글쓴이 이름 쿼리(`UserProfileRepository.findNicknames`)가 `bio_shown`도 함께 읽어 `MemberDisplayNames.Author.profile`이 됩니다. 프로필이 없거나 비공개면 추가 쿼리 0개. 자기소개는 글 아래에 보이지 않고 닉네임 메뉴 "프로필 보기"에서만 보입니다(그누보드처럼 자기소개와 서명을 나눔, 사용자 결정). 댓글·글쓴이 이름은 `authorProfile`만(내용 안 읽음). 목록은 프로필 메뉴를 넣지 않음.
- 서명(V73): 관리자 설정 `member.signature_enabled`(`MemberBioSwitch.signaturesEnabled`, 기본 끔).
  - 내 정보 "서명" `POST /my/signature`(`SignatureForm`, 길이 `MemberSignatureLimit` 설정 `member.signature_max_length` 기본 200자 10~2,000, 빈 글이면 안 보임), 공개 체크 없이 그 회원의 모든 글 아래 `#author-signature`(주소는 링크).
  - 저장은 `member_bios.signature`, `user_profiles.signature_shown`(글자가 있을 때 true)을 글쓴이 이름 쿼리가 함께 읽어 서명 없는 회원은 추가 쿼리 0개, 있으면 글 보기에서 서명 칸만 1번(`MemberBioService.signatureUnder` → `ArticleView.authorSignature`).
  - 감사는 자기소개와 같은 `MEMBER_BIO_UPDATE`.
  - 앱: `GET·PUT /api/v1/me/signature` `{signature, maxLength}`, 글 보기 JSON `article.authorSignature`(예전 `authorBio` 대신, 꺼지면 404·null).
- 회원 메뉴 "프로필 보기"(`fragments/member :: name(..., profile)`의 `data-member-profile`) → `site-ui/common.js`가 그때 `GET /members/{publicId}/profile`(JSON `{nickname, parts:[{text, href}], html}`, `html`은 웹편집기로 쓴 글을 서버가 만든 HTML, 아니면 null)을 읽어 `<dialog>`로 보임. 비공개·빈 프로필은 빈 `parts`(오류 아님), 없는 회원은 404(창은 빈 채로). 주소는 `dto/common/LinkedText`(http·https만, 뒤 문장부호 제외)가 조각으로 나누고, 화면은 `html`이 없으면 글자로만 넣음(`rel="nofollow ugc noopener noreferrer"`).
- 앱 API: 글 보기의 `article.authorProfile`, 댓글의 `authorProfile`. 프로필 쓰기·읽기 주소는 [앱 계정](11-app-accounts.md).
