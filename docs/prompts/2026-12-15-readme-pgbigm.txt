README.md에는 postgres의 pg_bigm 설치에 대한 것은 없는데?
(코디네이터: INSTALL과 같은 내용으로 넣고, 앞으로 INSTALL을 고치면 README 설치 절도 같이 맞출 것)

사용자 결정:
- README 설치 절에도 pg_bigm 설치(선택) 단계를 넣음. INSTALL을 고치면 README 설치 절도 함께 맞춤.

--- 답변, Claude Opus 5.5 (Claude Code)

## 결과 요약
- README 설치 6단계 "두 글자 검색 빠르게 하기(선택, 권장)": INSTALL 3.2와 같은 소스 빌드(build-essential, postgresql-server-dev-18, git clone, make USE_PGXS=1)와 CREATE EXTENSION, 나중에 설치하면 INSTALL 3.2 색인 명령. 뒤 단계 번호를 하나씩 밈.
- INSTALL 3.2의 DB 이름을 javaboard → app_db로 고침(3장에서 만드는 DB 이름과 맞춤).

## 변경 파일
- README.md, INSTALL.md

## 테스트
- 문서만 바꿈(테스트 없음).

## 남은 일
- 없음.
