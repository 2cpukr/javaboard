# 먼저 찾아볼 공통 코드 (목차)

새 코드를 쓰기 전에(`AGENTS.md` "3") 작업 영역의 파일 하나에서 이미 있는 공통 코드를 찾아 씁니다. 한 항목은 "무엇을 할 때 → 무엇을 쓰나" 한 줄입니다. 공통 코드를 새로 분리하거나 바꾸면 그 파일도 고칩니다. 기능별 규칙은 `docs/FEATURES.md`.

| 파일 | 영역 |
|---|---|
| [common-code/base.md](common-code/base.md) | 상수·enum, 입력 규칙, 옛 값으로 되돌리지 않기, 페이징, ▲▼ 순서, 켜고 끄는 스위치, 그룹 화면, 목록 검색, 글 검색, 겹친 읽기 묶기, 스로틀링, 시각 표시, 게시 기간, 링크 주소, 통계, 따로 커밋하는 기록, 관리자·사이트 컨트롤러 애너테이션, 요청 캐시, 바이트 크기, 치환어, 날마다 세는 수, 오류 응답, 다시 보내도 한 번만, 잠깐 메모리에 두기 |
| [common-code/settings.md](common-code/settings.md) | 사이트 설정 더하기, 값 읽기(`CachedSetting`), 종류(숫자·고르기·비밀), 최고 관리자 전용, 저장 조건과 경고 |
| [common-code/audit-permissions.md](common-code/audit-permissions.md) | 감사 기록, 코드의 화면 이름, 권한(ACL), 관리자 메뉴 권한 |
| [common-code/services.md](common-code/services.md) | 시스템 상태, 정기 작업 이름, 첨부 폴더의 사진 표, 이미지 크기·줄이기, CSP, 회원이 적은 주소 열기, 구글·바깥 서버, 비밀값 암호화(SecretBox), AI에 묻기, 커밋 뒤 할 일 |
| [common-code/member.md](common-code/member.md) | 계정, 로그인 화면 분리, OTP, 본인 확인, 방문자 공개 화면, 옮겨 온 비밀번호, SNS, 가입 약관, 레벨, 회원 조회·변경, 약관 문서, 완전 삭제, 로그인 회원 정보, 방문자·User-Agent, 봇·IP 차단, 관리자 주소 보호, 메일 토큰, 가입 뒤 처리, Turnstile |
| [common-code/board.md](common-code/board.md) | 글 복사, 회원이 쓴 주소, 포인트, 미니 게임, 글 열기·확인, 비밀글, 게시판 요청자, 맡은 사람이 할 일(메뉴의 남은 수)과 알리기, 게시판 이름 목록, 게시판 화면, 글자 수 한도, 첨부, 웹편집기, 게시판 열기, 글 보기·목록 채우기(웹·앱), 여러 게시판의 글을 한 목록으로 |
| [common-code/skins.md](common-code/skins.md) | 게시판 스킨 더하기, 스킨 값(`SkinField`·`SkinOption`), 목록·글 화면의 스킨 표시, 한줄 게시판, 최신글 스킨 |
| [common-code/site.md](common-code/site.md) | 마이페이지 카드, MCP 도구, 사이트 쪽지, DB 파티션, 배너, 팝업, 알림, 쪽지, 금지어, 긴급 알림, 메일 보내기, 회원 앱 API |
| [common-code/screens.md](common-code/screens.md) | 토스트·올리기 진행, 상자 제목, 작은 단추·아이콘, 버튼 이름과 색, 관리자 전용 표시, 공지 표시, 레이아웃·조각 |
| [common-code/site-scripts.md](common-code/site-scripts.md) | custom 덮어쓰기, CSS와 테마 색, 그 자리에서 처리하는 버튼, 화면이 보일 때 실행, 읽은 글 표시, 기간 칸, 사진 창, 묻는 창, 휴대폰의 이름 줄과 설명 글, 쓰던 글 지키기, 사이트·관리자 공통 스크립트 |
| [common-code/admin-screens.md](common-code/admin-screens.md) | 관리자 글자 크기·폼 부품·틀·폭, `adminApi`, 창(`dialogs.js`), 빠뜨린 칸 알리기, 설정 줄, 저장해도 열려 있는 폼, 탭, 메뉴 |
| [common-code/tests.md](common-code/tests.md) | 쿼리 확인, `WebIntegrationTest`와 가짜 서버들, 테스트 실행·준비 도우미, 브라우저 테스트 |
