README.md에도 반영을 해줘야 하는거 아냐?
(INSTALL.md에 Java 25 설치·Gradle 안내를 넣은 뒤의 질문. 코디네이터: 최근 기능도 빠져 있으면 함께 반영)

사용자 결정:
- README 설치 절에도 Java 25 설치와 gradlew 안내를 넣고, 빠진 최근 기능을 기능 목록에 넣음.

--- 답변, Claude Opus 5.5 (Claude Code)

## 결과 요약
- README "설치": 1 Java 25 설치(apt openjdk-25-jdk-headless, 그 밖에는 Adoptium Temurin 25, java -version, JAVA_HOME), Gradle은 설치 안 함(./gradlew가 받음, 첫 빌드 인터넷 필요), 2 나머지 프로그램(PostgreSQL·git·htpasswd)으로 나누고 뒤 번호를 하나씩 밀고 INSTALL 1.1~1.3 링크.
- README "주요 기능"에 빠진 최근 기능 추가: 회원 프로필, 닉네임 아이콘, 스크랩 제목 검색, SNS 계정 본인 재확인, 알림 안 읽음 탭, 인증 이메일로만 찾기, 댓글 페이지, URL 복사·Open Graph, 글자 수 한도, 첨부 미리보기·WebP 사본·GPS 제거, 신고 처리 상태, 오류 기록, 업로드·다운로드 한도, 포인트 정책 페이지, 시스템 상태, 부하를 줄이는 설정과 부하 테스트 스크립트, 봇 추천 목록 버튼.
- 업로드 폴더 설명에 닉네임 아이콘(data/level-icons)을 더함(README, INSTALL 4.2·4.3).

## 변경 파일
- README.md, INSTALL.md

## 테스트
- 문서만 바꿈(테스트 없음).

## 남은 일
- 없음.
