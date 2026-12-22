# 릴리스 jar와 DB 설정 확인 (Release, Database settings)

- 릴리스: main에 머지되고 전체 테스트(`tests.yml`)가 통과하면 `release.yml`이 그 커밋으로 `javaboard.jar`를 만들어 GitHub 릴리스 `v<version>`에 올립니다(SHA-256 함께, 이미 있는 버전은 건너뜀). jar의 `META-INF`에 `LICENSE`·`NOTICE`·`THIRD-PARTY-NOTICES.txt`·`BUNDLED-NOTICES.txt`가 들어 있는지 확인하고 올립니다(docs/LICENSES.md).
- DB 설정 확인(`config/DatabaseSettings`): `SPRING_DATASOURCE_URL`(`spring.datasource.url`)이 없거나 비어 있으면 빈을 만들기 전에 멈추고 무엇을 넣어야 하는지 콘솔에 알립니다(`Analyzer`, `META-INF/spring.factories`). 기본 주소는 없습니다. jar 안의 H2는 `javaboard-start.sh --prepare`와 `scripts/check-jar.sh`가 주소를 직접 적어 쓰는 것이고, 이 확인이 없으면 Spring Boot가 설정 없는 서버를 빈 메모리 DB로 켭니다. `main`에서만 붙으므로 테스트와 빌드(`processAot`)에는 해당 없습니다.
