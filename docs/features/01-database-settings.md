# DB 설정 확인 (Database settings)

- DB 설정 확인(`config/DatabaseSettings`): `SPRING_DATASOURCE_URL`(`spring.datasource.url`)이 없거나 비어 있으면 빈을 만들기 전에 멈추고 무엇을 넣어야 하는지 콘솔에 알립니다(`Analyzer`, `META-INF/spring.factories`). 기본 주소는 없습니다. jar 안의 H2는 `javaboard-start.sh --prepare`와 `scripts/check-jar.sh`가 주소를 직접 적어 쓰는 것이고, 이 확인이 없으면 Spring Boot가 설정 없는 서버를 빈 메모리 DB로 켭니다. `main`에서만 붙으므로 테스트와 빌드(`processAot`)에는 해당 없습니다.
