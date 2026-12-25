# 화면 (템플릿·CSS·스크립트)

## 사이트 화면 스크립트·표시
- 짧은 알림(복사함·저장함 등): 화면 아래에 잠깐 보이고 사라지는 토스트 `window.javaboardToast(문구, 누른 요소)(요소를 주면 그 바로 아래, 요소가 화면 밖이면 그쪽 가장자리, 없으면 화면 아래)`(`site-ui/toast.js`, 모든 사이트 화면이 불러옴, 모양 `.site-toast`). 서버가 그린 확인 문구는 요소에 `data-toast`를 붙이면 토스트로 바뀌고 숨겨짐(스크립트 없으면 그대로 보임). 오류는 토스트로 하지 않고 화면에 남김
- 파일 올리기 진행 표시: `site-ui/upload-progress.js`의 `window.javaboardUpload(주소, FormData, 가까이 둘 요소, 헤더, 이름)`(XMLHttpRequest로 보내며 막대가 있는 토스트 `window.javaboardProgressToast(요소)`(`toast.js`, `.site-toast-bar`)에 "파일 올리는 중 45% · 5.4MB / 12.0MB"를 보임, 이름은 "파일" 대신 쓸 말(댓글은 "사진"), `{status, url, text}`를 돌려줌).
  - 글쓰기 폼의 첨부와 웹편집기 이미지가 씁니다.
  - 파일을 보내는 새 화면도 이것을 씁니다.
- 상자(카드) 제목: 사이트 화면의 화면·상자 제목(h1~h3)은 모두 `box-title`(작은 옅은 회색, 보통 굵기, `src/main/tailwind/site.css`). 글 제목·쪽지 제목 등 내용 제목은 쓰지 않음. 글 보기·게시판 목록의 게시판 이름은 상자 밖 위
- 테두리 없이 흐리게 두는 작은 아이콘 버튼(댓글의 답글·수정·신고, 글의 URL 복사): `faint-icon`(`src/main/tailwind/site.css`). 흐린 톤은 이 하나로 맞추고(사용자 결정) 새 회색을 만들지 않습니다. 다르게 할 것만 유틸리티로 더함(예: 삭제의 `hover:text-rose-600`).
- 관리자(게시판 "관리" 권한)만 보는 버튼 표시: 버튼 글자 앞에 `fragments/board :: adminMark`(작은 방패, 툴팁·화면 낭독 "관리자 전용"). 조건(`th:if`)은 감싸는 `th:block`에 둠(같은 요소의 `th:replace`가 먼저 돎). 댓글 메뉴는 이름·날짜 줄 오른쪽 끝 아이콘 버튼 `fragments/comment-actions :: actions`
- 공지 표시(i 아이콘, 관리자 화면도 함께 씀): `fragments/notice-mark :: icon(classes, label)`. 크기·색·자리는 `classes`로(예: `h-5 w-5 text-indigo-600`)
- 파일 크기 글자(사이트 JS): `site-ui/byte-size.js`의 `window.javaboardByteSize(bytes)`(서버 `ByteSizes`와 같은 글자, 올리는 중처럼 계속 바뀌는 수는 `(bytes, true)`)


## 템플릿
- 관리자 폼 부품 클래스(`src/main/tailwind/admin.css`의 `@layer components`): 입력칸 `admin-input`, 체크박스·라디오 `admin-checkbox`, 표 머리 `thead`에 `admin-table-head`, 폼의 주 버튼 `admin-button`, 흰 상자 `admin-card`, 화면 제목 `admin-title`, 목록 표 `admin-table`, 찾기·저장 줄 `admin-filter`(칸·고르기·단추의 높이를 모두 같게, 칸 옆 글자는 `admin-filter-text`; 고르는 칸이 앞, 입력칸은 단추 바로 앞. 높이가 다르면 `AllScreensBrowserTest`가 실패), 대화상자 `admin-dialog`(너비 `max-w-*`는 요소에).
  - 회원·관리자 계정 입력칸(아이디·닉네임·이메일·비밀번호)은 `admin/account-fields :: username|nickname(안내 문구 여부)|email|password`.
  - 같은 유틸리티 줄을 화면마다 적지 않고 이 클래스를 쓰며, 다르게 할 것만 유틸리티로 더함(예: `admin-checkbox mt-0.5`).
- 관리자 화면 폭: `<main>` 바로 안의 `div`에 늘 `admin-page`(왼쪽 정렬 최대 1200px, 표는 `min-w-full`로 꽉 참). 입력만 있는 상자는 `admin-form`을 더함(상자는 같은 폭, 머리를 뺀 안쪽 내용만 최대 900px).
  - 최소 폭은 `admin/layout.html`의 `body.admin-body`(md 이상 1264px, 넘치면 가로 스크롤).
  - `mx-auto`·`max-w-*`를 따로 쓰지 않음(`src/main/tailwind/admin.css`, `AdminPageWidthTest`)
- 공통 레이아웃: `admin/layout.html`(관리자), `layouts/default.html`(공개 화면: 헤더·본문·우측 사이드바·푸터), `layouts/narrow.html`(폼 화면: 사이드바 없음, 머리글 아래 간격은 `default.html`과 같고 `<main>`에 위아래 여백을 두지 않음), `layouts/popup.html`(쪽지 창: 탭과 본문만); 마이페이지 화면은 `<main class="my-page">` 맨 앞에 메뉴 `fragments/my :: tabs(current)`, 그 아래 상자(`src/main/tailwind/my-page.css`: 왼쪽 이름·오른쪽 내용 `my-section`·`my-label`, 한 줄 `my-line`·`my-end`, 목록 `my-rows`, 작은 버튼 `my-button`, 펼치는 줄 `my-fold`; 내 정보의 줄 `my-fact`와 그 자리에 열리는 폼 `my-row-form`은 `fragments/my :: fact`·`row`·`currentPassword`·`rowButtons`로), 새 화면은 `MyPagesBrowserTest`의 주소 목록에도 더함
- 공개·회원 화면 조각: `fragments/social.html`(SNS 버튼), `fragments/head.html`, `header.html`(로고=홈과 사이트 검색; 계정 링크는 사이드바 프로필 카드에만), `header-actions.html`(휴대폰 머리글 아이콘 `actions`: 로그인 또는 쪽지·알림, 메뉴 버튼 `#board-menu-toggle` — 사이트가 `header.html`을 바꿔도 이것을 씀), `sidebar.html`(사이드바 배치만),
  - `sidebar-parts.html`(사이드바 부품 `loginCard`·`profileCard`·`menuNav`·`menu`·`siteInfo`(휴대폰 메뉴 안 "사이트 정보")·`stats` — 사이트가 `sidebar.html`을 바꿔도 이것을 씀, 휴대폰에서 여닫기는 `site-ui/common.js`와 `site.css`), `profile-name.html`(프로필 카드 이름 줄 `name`, 사이트가 이 줄만 바꿀 때 덮어씀),
  - `attendance.html`(출석 화면 카드 `calendarCard`·`todayCard`·`rankingCard`·`rulesCard` — 사이트가 `templates/attendance.html`로 배치만 바꿔도 이것을 씀; 카드 안 게임 부분은 `attendance-games/<게임>.html`의 `form(view)`·`result(view)`·`rules(view)`, 출석 게임은 `service/attendance/AttendanceGame` 빈),
  - `footer.html`(링크는 `FooterLinkSource` 빈 → `@siteFooter.links()`를 `footer-links.html`의 `list(links)`로 그림 — 사이트 바닥글도 이것을 쓰고 일부만 넘길 수 있음), `message.html`(쪽지 창 탭 `tabs(현재)`, 안 읽은 수 `badge`, ✉ 링크 `link(클래스)`, 이름 옆 "쪽지" `sendTo(닉네임)` — 모두 `data-popup`으로 쪽지 창에 열림),
  - `board.html`(게시판 탭 `tabs`, 목록 행 `row(row, href)`, 제목 `title(row)`, 페이지 `pagination(nav, base, search)`, 댓글 폼 `commentForm(id, action, parentId, content, 버튼, 접힘, 거절 이유)`, 글 폼의 제목 칸 `titleField` — 여닫기는 `site-ui/board.js`의 `button[data-toggle]`, 답글은 `template#reply-form`에서 만듦; 나중에 넣은 폼의 글자 수·사진 버튼은 `window.javaboardCharCount(폼)`·`window.javaboardCommentMedia(폼)`), `policy.html`(약관·방침 본문 `document(policy)` — 공개 화면과 가입 팝업 공용),
  - `banner.html`(배너 자리 `slot(위치)`),
  - `form.html`(`field(이름, 라벨, 유형, autocomplete, 필수 여부, 도움말)` — 필수 항목은 라벨 옆 빨간 `*`, 폼 아래 버튼 줄 왼쪽(폭 가득한 버튼은 바로 위, 회원가입 화면은 폼 위 제목 줄(`form-rows-title`), 쪽지 쓰기는 창에 다 보이게 하려고 없음, 관리자 창은 `admin/dialogs :: requiredActions`)에 `requiredNote`; 관리자 폼은 `required` 입력의 라벨에 `requiredMark`를 직접 넣음(`RequiredFieldMarkTest`가 검사, 선택 항목에 "(선택)" 문구 금지); 폼에 `form-rows`를 붙이면 PC에서 라벨·입력칸·도움말이 한 줄에 놓이고 칸 높이는 36px(`site.css`, 노트북에서 스크롤 없이 가입하도록); 글자 칸처럼 보이지만 다른 것도 담는 상자(쪽지 받는 사람의 이름표)는 `field-box`(테두리·바탕·초점 선을 테마마다 글자 칸과 같게, 사이트 테마의 글자 칸 색을 바꾸면 `.field-box`도 함께); `globalErrors`, `policyConsent`(가입 약관 동의), `submit`, 관리자 폼의 정해진 선택지 하나 `adminRadio(name, value, label, checked)` — 값이 몇 개로 정해진 칸은 선택 상자·글자 칸 대신 이것을 `fieldset`에 늘어놓음, 스크립트는 `form.elements[name].value`로 그대로 읽고 씀) 여러 게시판에 걸친 목록의 게시판 탭(전체·게시판별 개수)은 `fragments/board :: boardTabs(base, filter, total, tabs, label)`(사이트 검색·내 글·내 댓글·스크랩, filter는 `board()`·`onBoard(id).link(page)`).
- 조각: `admin/nav.html`(관리자 메뉴 항목), `admin/pagination.html`, `admin/badges.html`(활성/비활성 `active`, 게시 상태 `showing` 포함), `admin/stats.html`(기간 입력 `period`, 기간 조회 폼 `periodForm`, 그룹·기간·이름으로 찾는 폼 `itemForm`), `admin/dialogs.html`(대화상자 오류 상자 `errors`, 버튼 줄 `formActions`·`confirmActions`), `admin/member-info.html`(가린 회원 정보: 한 줄에 하나씩 닉네임·아이디·이메일 `identity`, "정보 조회" 버튼 `reveal(url)`과 안내 줄 `note`, 스크립트 `admin/members-ui/member-info.js`의 `window.memberInfo.fetch`), `admin/personal-info.html`(가린 로그 줄의 "개인정보 보기" `reveal(url)`, 줄에 `data-personal-row`, 값 자리에 `data-personal="nickname"`·`"username"`·`"ip"`, 스크립트 `admin/common-ui/personal-info.js`), `admin/block-address.html`(가린 IP를 기록 번호로 차단하는 확인 창 `dialog`, 스크립트 `admin/common-ui/block-address.js`, 서버는 `RecordedAddress` 빈)

## 정적 파일·사이트 스크립트
- 사용자 화면 덮어쓰기: `config/custom/CustomFiles`(custom 폴더 위치와 jar 안 `custom/`(`packagedTemplates`·`packagedSiteAssets`), `isProtected`·`isProtectedAsset`, 사이트 관리자 화면 `isNewAdmin`, `hasStyle`·`hasScript`), 모든 사이트 화면 머리의 `custom.css`·`custom.js`는 `fragments/custom :: assets`(head를 직접 쓰는 화면도 이것을 넣음)
- 테마 색 공유: Tailwind 색·모서리 대응 `tailwind.theme.js`(사이트·관리자 두 빌드가 함께 씀), 변수 `src/main/tailwind/theme-variables.css`, 사이트 테마 변수만 관리자에 전하는 `config/custom/AdminThemeVariables`.
- 웹편집기 스타일: `static/site-ui/rich.css`(한 곳에만 둠: `site.css`가 가져오고, 관리자 팝업 폼은 직접 불러옴)
- 글 화면의 버튼을 새로고침 없이 처리하기(추천, 스크랩, 개인정보 보기): 폼에 `data-in-place`를 붙이고 `site-ui/board.js`의 `sendInPlace(폼, 누른 버튼)`(같은 주소를 `Accept: application/json`으로, 뜻밖의 답이면 `null` → 폼을 그냥 보냄; 다른 방법으로 보낸 답은 `inPlaceAnswer(글자)`로 읽음, 서버의 오류 화면은 JSON이어도 `null`)와 `showPressed(버튼, 눌림)`(`data-on`·`data-off` 모양, `aria-pressed`)를 씀. 서버는 같은 주소에 `produces = application/json`인 처리를 하나 더 둠. 테스트는 `WebIntegrationTest.submitInPlace`
- 목록의 한 줄을 지우거나 상태를 바꾸는 버튼(글 삭제, 한줄 삭제, 신고 처리): 폼에 `data-act`만 붙이면(물어볼 것이 있으면 `data-confirm`도) `site-ui/board.js`가 그 자리에서 보냄. 거절된 까닭은 누른 버튼 옆 토스트로 뜨고 화면은 그대로, 되면 같은 자리를 다시 불러와 토스트로 알림(다음 화면에 띄울 토스트는 `window.javaboardToastNext(문구)`). 지운 뒤 떠나야 하는 화면은 `data-act="leave"`("목록"이 여는 화면으로). 서버는 같은 주소에 `produces = application/json`인 처리를 하나 더 두고 `controller/board/ActAnswer.of(() -> 한 일 문구)`로 답함(거절은 `BusinessException`의 상태와 문구). 테스트는 `WebIntegrationTest.submitInPlace`
- 화면이 실제로 보일 때 실행하기: `window.javaboardWhenShown(함수)`(`site-ui/common.js`). 누르기 전에 미리 그려 둔 화면이면 보일 때까지 기다림(조회수, 읽은 글, 글에서 본 알림이 씀)
- 글 목록에 읽은 글 표시(흐린 제목, 댓글 수 뒤 "+3"): 줄은 `.article-row`(또는 `.recent-list`·`.board-widget` 안의 링크), 제목은 `.post-title`, 댓글 수와 N은 `fragments/board :: marks`(또는 `commentMark`·`newMark`)로 그리고 그 화면에서 `site-ui/read-posts.js`를 불러오면 됨(읽은 기록은 브라우저에만, [읽은 글](../features/05-recent-and-read-posts.md))
- 예·아니오로 묻기(공개·관리자 화면 공통, 사용자 결정 2026-12-24): `window.confirm` 대신 `await window.askBox(누른 단추, "물음")`(`static/site-ui/ask-box.js`, 모양은 편집기 주소 상자와 함께 `src/main/tailwind/ask-box.css`). 누른 단추 바로 옆에 뜨고 열린 관리자 창 위에도 보임. 브라우저 테스트에서는 `BrowserTestSupport.agree()`가 "확인".
- 공개·회원 화면 스크립트: `static/site-ui/common.js`(모든 공개 화면이 불러옴: `form[data-confirm]`은 `askBox`로 묻고 보냄, `a[data-popup]`을 쪽지 창으로 열기, 쪽지 창에서 원래 화면 ✉·알림 뱃지 갱신, 로그아웃 뒤 토스트), 로그아웃한 뒤 "뒤로"로 나온 옛 화면을 새로 열기는 `static/site-ui/kept-page.js`(사이트·관리자 공통, 브라우저 테스트는 `BrowserTestSupport.hidesWhenShownAgain(탭)`), 회원 로그인 화면(커서, 틀렸을 때 아이디·"로그인 유지" 그대로, SNS 버튼에 "로그인 유지")은 `static/site-ui/sign-in.js`, 등록하지 못한 글 지키기는 `static/site-ui/post-keep.js`(모든 공개 화면, 폼에 `data-keep-post`를 붙이면 보낼 때 이 탭에 보관하고 돌아오면 되살림),
  - 폼 뒤 다른 사이트로 넘어가기(CSP form-action 때문에 리다이렉트 대신 같은 사이트 화면의 `a[data-follow-link]`를 바로 따라감)는 `static/site-ui/follow-link.js`(AI 앱으로 돌아가기 `oauth/return.html`, SNS로 가기 `social/continue.html` — Java 쪽은 `security/social/SocialStart.page`),
  - 고르면 바로 보내는 폼은 `static/site-ui/send-when-picked.js`(폼에 `data-send-when-picked`, 스크립트가 없을 때의 버튼은 `<noscript>`에; 모음 꾸미기·AI 앱에 보이지 않기),
  - 비밀번호 칸 눈 버튼은 `static/site-ui/password-reveal.js`(사이트·관리자 공통, 설정 `@passwordReveal.enabled()`일 때만 불러옴; 새 비밀번호 칸은 `type="password"`면 자동), 글자 복사(클립보드, 안 되면 선택 후 복사)는 `static/site-ui/copy-text.js`(`window.javaboardCopy(글자)`, 버튼에 `data-copy`·`data-copy-status`; 글 공유 `share.js`·마이페이지 AI 연결 주소),
  - 글·댓글 폼의 거절 이유를 그 칸에 보이기는 `static/site-ui/form-errors.js`(보내기 전 최소 글자 수 확인은 `fragments/form :: minLength(종류, 칸 선택자, 비었을 때 문구)`를 폼 가까이에; 서버가 돌려보낸 폼의 오류를 지금 화면에 옮기기는 `window.javaboardFormErrors.take(form, html)`, 칸 하나에 보이고 지우기는 `show(칸, 문구)`·`clear(칸)`, 화면에 들어오게 옮기고 커서를 두기는 `reveal(오류, 칸)`),
  - 쓰던 글을 지우고 떠나기 전에 묻기(댓글, 쪽지 창)는 `static/site-ui/unsent-text.js`의 `window.javaboardUnsentText({boxes, unsent, question, note})`: 떠나는 링크와 폼을 누른 자리에서 묻고, `data-confirm` 폼은 그 물음에 `note`를 붙이고(`data-act`로 그 자리에서 보낸 것은 `board.js`가 떠나기 직전에 `javaboard:leaving`으로 알려 다시 묻지 않음), 새로 고침·닫기는 브라우저가 물음. 화면만의 다른 길은 돌려받은 `ask(누른 것, 떠나기)`로 물음,
  - 로그인 링크를 누른 그 자리로 돌아오게 하려면 링크에 `data-return-to="#자리"`(`common.js`가 `next=`에 붙임),
  - 칸에서 나갈 때 잘못된 것을 토스트와 칸 옆 안내로 알리기는 `static/site-ui/box-check.js`(`form-errors.js` 뒤에 불러옴). 칸의 규칙은 폼 가까이의 `fragments/form :: boxRules(종류, 칸 id)`(종류 `username`·`password`·`nickname`·`email`, `AccountBoxRules`; 서버 규칙 `AccountRules`를 바꾸면 함께, `AccountBoxRulesTest`가 비교), 비밀번호 확인은 id가 `<이름>`과 `<이름>Confirm`인 두 칸을 저절로 찾음, 한 줄 칸의 `minLength`도 저절로 알림(글 제목). 빈 칸과 그대로 둔 칸은 알리지 않음,
  - 글 상자에 준비한 글(답하는 쪽지 등)을 넣는 버튼: `site-ui/quote-button.js`, `button[data-quote-for="글 상자 id"]`에 `data-quote`(넣을 글), 넣은 글이 그대로 있는 동안 안 눌림, 처음에는 `hidden`. 웹편집기 위에서는 편집기가 넣음(글 상자의 `javaboardQuote`, `src/main/editor/editor.js`). 넣을 글을 한도에 맞춰 자르기는 `TextLengthLimit.quoted(머리, 글)`
  - 돋보기로 여닫는 목록 검색은 `static/site-ui/search-fold.js`(`fragments/search-fold`의 폼, 쪽지함·스크랩),
  - 화면별 스크립트(`board.js`, `messages.js`, `my-info.js` 등)는 그 화면에만

## 관리자 스크립트
- `static/admin/common-ui/`의 공통 파일(레이아웃이 모든 관리자 화면에 불러옴)
  - `api.js`: `adminApi.client(경로)`(요청·CSRF·오류 변환), `adminApi.showErrors`, 설정 폼 저장 `adminApi.saveForm`(버튼 끄기·오류 칸 비우기·보내기·완료 문구로 새로고침, 예: 출석·봇 차단·편집기·미니 게임), 이미지 바로 올리기·미리보기 `adminApi.imageUpload`(배너·팝업 배경)
  - `dialogs.js`: 닫기 버튼, 다른 화면의 링크로 창을 바로 여는 `adminDialogs.fromAddress`(`#board-<id>`, `#setting-<키>`), `adminDialogs.confirmEach`(행 버튼 → 확인 대화상자 → 요청 → 새로고침), 화면의 표준 삭제 대화상자 `#delete-dialog`를 쓰면 `adminDialogs.confirmDelete`(버튼·요청·완료 문구만)), `adminDialogs.editor`(등록·수정 겸용 폼 대화상자: 채우기·저장·완료 문구만 넘김, 완료 문구는 저장 응답도 받음, 수정 때 읽기 전용 칸), `adminDialogs.loaded`(행마다 서버에서 읽어 채우고 저장하는 설정 대화상자: 게시판 포인트·스킨 설정·양식·안내문, 새로고침 없이 완료 문구). 두 폼 대화상자는 저장하지 않은 내용이 있으면 Esc·닫기 버튼에서 먼저 묻고, 스크립트로 닫을 때는 `adminDialogs.close(dialog)`(닫혔는지 돌려줌)
  - `read-only.js`(레이아웃이 보기만 있는 메뉴에서만 넣음): 저장하는 폼(`action` 없음)의 칸 잠그기·제출 버튼 숨기기. 변경을 시작하는 버튼·링크에는 `data-manage`(관리자 CSS가 `.admin-read-only` 아래에서 숨김)
  - `acl.js`(권한 표가 필요한 화면만 불러옴): `adminAcl.attach(버튼)`
  - `tabs.js`(필요한 화면만 불러옴): `adminTabs.attach({nav, sections, idOf, address})`(긴 화면을 탭으로 한 묶음씩, `address`면 `#tab-<id>`에 남김; 사이트 설정, 약관·방침, 게시판 창). 탭 버튼은 `admin/tabs :: tab(id, 이름, 뒤에 붙일 조각)`·`note(글자)`
  - `notice.js`: `adminNotice.show`/`reloadWith`/`goWith(주소, 문구)`(다른 화면으로 가서 알림)
  - `nav.js`: 왼쪽 메뉴(사이드바 안에서 스크롤)에서 현재 화면 항목이 안 보이면 보이게 스크롤
- 화면 공통 기능은 여기에 두고 각 화면 스크립트는 그것을 씁니다.
