# 체험판과 릴리스 jar (Trial, Release)

- 릴리스: main에 머지되고 전체 테스트(`tests.yml`)가 통과하면 `release.yml`이 그 커밋으로 `javaboard.jar`를 만들어 GitHub 릴리스 `v<version>`에 올립니다(SHA-256 함께, 이미 있는 버전은 건너뜀). jar의 `META-INF`에 `LICENSE`·`NOTICE`·`THIRD-PARTY-NOTICES.txt`·`BUNDLED-NOTICES.txt`가 들어 있는지 확인하고 올립니다(docs/LICENSES.md).
- 체험판(`com.javaboard.trial`): jar로 실행했고 DB 설정(`SPRING_DATASOURCE_URL`·`spring.datasource.url`)도, 실행 폴더의 `.env`도, `prod` 프로필도 없으면 `TrialMode.startIfApplies`(main)가 H2 파일(`./javaboard-trial`, PostgreSQL 모드, 실제 Flyway 마이그레이션)과 `server.address=127.0.0.1`을 시스템 속성으로 정하고 콘솔에 알립니다. `bootRun`·테스트는 jar가 아니라 해당 없음. `TrialWelcome`이 최고 관리자가 없으면 `--create-admin`과 같은 질문(`FirstAdminCommand.ask`)을 하고 사이트 주소를 보여 줍니다. 모든 사이트 화면 맨 위에 안내 줄(`fragments/trial :: notice`, `layouts/default`·`narrow`). 관리자 OTP는 새 설치와 같이 꺼져 있습니다(`security.admin_otp_required`).
- 체험판에서 따로 처리하지 않는 것: 두 글자 검색(pg_bigm 없음, 3글자), 월 파티션 정리(파티션 없음). 지우는 방법은 `trial/package-info.java`.
