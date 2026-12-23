# 먼저 찾아볼 공통 코드 (목차)

새 코드를 쓰기 전에(`AGENTS.md` "3") 작업 영역의 파일 하나에서 이미 있는 공통 코드를 찾아 씁니다. 한 항목은 "무엇을 할 때 → 무엇을 쓰나" 한 줄입니다. 공통 코드를 새로 분리하거나 바꾸면 그 파일도 고칩니다. 기능별 규칙은 `docs/FEATURES.md`.

| 파일 | 영역 |
|---|---|
| [common-code/base.md](common-code/base.md) | 상수·enum, 입력 규칙, 페이징, ▲▼ 순서, 그룹 화면, 목록 검색, 글 검색, 겹친 읽기 묶기, 스로틀링, 시각 표시, 통계, 따로 커밋하는 기록, 설정 읽기·저장, 관리자·사이트 컨트롤러 애너테이션, 감사, 권한(ACL), 요청 캐시, 바이트 크기, 치환어, 날마다 세는 수, 시스템 상태, 이미지 크기, CSP, 오류 응답 |
| [common-code/member.md](common-code/member.md) | 계정, 로그인 화면 분리, OTP, 본인 확인, 방문자 공개 화면, 옮겨 온 비밀번호, SNS, 가입 약관, 레벨, 회원 조회·변경, 약관 문서, 완전 삭제, 로그인 회원 정보, 방문자·User-Agent, 봇·IP 차단, 관리자 주소 보호, 메일 토큰, 가입 뒤 처리, Turnstile |
| [common-code/board.md](common-code/board.md) | 글 복사, 포인트, 미니 게임, 글 열기·확인, 비밀글, 게시판 요청자, 게시판 이름 목록, 게시판 화면, 스킨·스킨 값, 한줄·최신글 스킨, 글자 수 한도, 첨부, 웹편집기, 게시판 열기, 글 보기·목록 채우기(웹·앱) |
| [common-code/site.md](common-code/site.md) | 마이페이지 카드, MCP 도구, 사이트 쪽지, DB 파티션, 배너, 팝업, 알림, 쪽지, 금지어, 긴급 알림, 메일 보내기, 회원 앱 API |
| [common-code/screens.md](common-code/screens.md) | 토스트·올리기 진행, 상자 제목, 관리자 전용 표시, 관리자 폼 부품·폭, 레이아웃·조각, custom 덮어쓰기, 테마 색, 사이트·관리자 공통 스크립트 |
| [common-code/tests.md](common-code/tests.md) | 쿼리 확인, `WebIntegrationTest`와 가짜 서버들, 테스트 실행·준비 도우미, 브라우저 테스트 |
