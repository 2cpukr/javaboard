# 설계 검토 05 · 오래된 의존성과 대체 후보

**구현 완료**

[javaboard 808b2e53](https://github.com/2cpukr/javaboard/commit/808b2e53)의 [Gradle 선언](../../build.gradle), 실행 의존성 트리와 사용처를 대조했다. [#224](https://github.com/2cpukr/javaboard/pull/224)의 Spring Boot 4.2.0 등 버전 변경, [#225](https://github.com/2cpukr/javaboard/pull/225)의 Actions, [#226](https://github.com/2cpukr/javaboard/pull/226)의 Gradle 변경과 겹치는 일은 먼저 확인한다. 아래 버전과 컴파일 결과는 변경 전 기준이다.

## 이번 업데이트와 함께 검토할 항목

- **R01 · Spring MVC.** [Spring Boot 4 전환 안내](https://github.com/spring-projects/spring-boot/wiki/Spring-Boot-4.0-Migration-Guide)에 따라 운영과 테스트 픽스처의 `spring-boot-starter-web`을 `spring-boot-starter-webmvc`로 바꾸자. 실제 적용할 Boot 버전에서 웹 컨텍스트 기동과 MVC·인증 테스트를 확인한다.
- **R02 · Jackson.** [가짜 SNS 서버](../../src/testFixtures/java/com/javaboard/support/FakeSocialServer.java)의 JSON 응답 작성에 Jackson 3의 `JsonMapper`를 쓰고 직접 선언도 `tools.jackson.core:jackson-databind`로 맞추자. 운영 트리에도 Flyway 11.14.1이 Jackson 2.20.1을 가져오므로 일괄 제외하지 않는다. 업데이트 후 두 버전의 유입 경로와 가짜 SNS 로그인 응답을 다시 확인한다.
- **R03 · 검색 집계.** [ArticleSearchRepository.countByBoard](../../src/main/java/com/javaboard/repository/board/ArticleSearchRepository.java)의 `multiselect`는 [Jakarta Persistence 3.2에서 사용 중단 예정](https://jakarta.ee/specifications/persistence/3.2/apidocs/jakarta.persistence/jakarta/persistence/criteria/criteriaquery)이다. 기존 Object[] 반환 형태를 유지하는 `query.select(cb.array(board, cb.count(root)))`를 제안한다. 빈 결과와 여러 게시판을 함께 검색한 결과의 게시판별 건수를 비교한다.

## 별도로 결정할 항목

- **R04 · 관리자 OTP.** [java-totp 기본 브랜치에서 확인한 마지막 커밋](https://github.com/samdjstevens/java-totp/commit/6a047690fa1d0f88b86d5d1397900f9ed959c044)은 2020년이다. 개발 정체만으로 취약하다고 판단하지 않는다. [TotpCodes](../../src/main/java/com/javaboard/security/otp/TotpCodes.java)에서 1.7.1을 유지하는 안과 유지보수되는 대체 라이브러리를 비교해 달라. 기존 등록자의 재등록 없이 로그인 가능할 것, 시간 경계와 재사용 방지 동작 유지, QR 등록 호환성, 라이선스와 관리 비용을 기준으로 삼는다.
- **R05 · QR 생성.** java-totp가 ZXing core·javase 3.4.0을 가져오고 javase가 JCommander 1.72와 jai-imageio-core 1.4.0을 가져온다. [유지보수 모드인 ZXing](https://github.com/zxing/zxing)의 [3.6.0](https://github.com/zxing/zxing/releases/tag/zxing-3.6.0) 호환성, QR 생성 분리의 실익, 두 간접 의존성의 실제 필요성을 확인한다. 제외 전후에 QR 생성·인식과 기존 이미지 읽기·변환을 비교한다.
- **R06 · CSS 도구와 업데이트 범위.** [관리자·사이트 빌드](../../scripts/build-admin-css.sh)와 [테마 빌드](../../scripts/build-site-themes.sh)에 Tailwind 3.4.17과 daisyUI 4.12.24가 고정돼 있다. [Tailwind 4](https://tailwindcss.com/docs/upgrade-guide)와 [daisyUI 5](https://daisyui.com/docs/upgrade/) 전환은 지원 브라우저와 테마별 시안 검토 후 결정한다. 구형 브라우저가 필요하면 3.4 유지가 합리적이다. 현재 [Dependabot](../../.github/dependabot.yml)은 Gradle과 Actions만 검사한다. 편집기 npm 검사 추가와 CSS 도구의 버전·잠금 파일 관리 방안을 화면 전환과 독립적으로 검토한다.

## 교차 검토 요청

Claude Code는 코어와 2cpu-custom의 실제 사용처를 확인하고 R01~R06별로 동의·부분 동의·반대, 근거와 반례, 영향과 발생 가능성, 최소 변경안·부작용, 지금 처리할 일과 보류할 일을 PR 댓글로 남겨 달라. 특히 R04는 구체적인 대체 후보와 현행 유지 비용을 비교해 달라. 이 단계에서는 구현·병합하지 않는다.

## 교차 검토

Claude Code 교차 검토(PR #228 댓글, 2026-12-20): R01 동의(두 스타터의 의존성이 같아 이름만 바뀜, **2cpu-custom `build.gradle`도 `spring-boot-starter-web`을 직접 선언**하므로 함께 바꿈, 테스트는 MockMvc 없이 실제 포트+`HttpClient`라 webmvc 테스트 스타터 불필요). R02 동의하되 범위는 testFixtures만(운영 코드는 이미 Jackson 3, Flyway 때문에 Jackson 2는 런타임에 남음, `PollForm`의 `com.fasterxml.jackson.annotation`은 Jackson 3의 정상 이름이라 그대로). R03 동의, `Tuple` 질의 권장. R04 처음엔 직접 구현을 권했으나 메인테이너가 "직접 만드는 것은 고려할 사항이 많다"며 라이브러리 비교를 요청 → otp-java 3.0.0(2026-12, MIT, commons-codec만), java-otp 1.0.0(의존성 없음, Base32·주소는 직접), Atlassian onetime 2.2.0(Kotlin 실행 환경) 비교 후 otp-java 권장. R05 ZXing core만 두고 PNG는 JDK `ImageIO`(javase·JCommander·jai-imageio-core 제거, jai는 쓰지 않는 ImageIO 읽기 플러그인을 등록함). R06 전환 보류에 동의, 테마 빌드의 잠금 파일 없는 `npm install`을 버전 고정으로.

## 최종 결정

| 항목 | 결정 | 근거 |
|---|---|---|
| R01 | 채택. 코어 운영·testFixtures와 2cpu-custom을 `spring-boot-starter-webmvc`로 | 같은 jar 묶음, 이름만 바뀜 |
| R02 | 채택(testFixtures만) | 운영 jar의 Jackson 2는 Flyway가 가져와 남음 |
| R03 | 채택(`Tuple`) | 사용 중단 예정 API 제거, SQL 같음 |
| R04 | **otp-java 3.0.0으로 교체**(메인테이너 결정 2026-12-20: "추천하는 것으로 바꿔줘"). 직접 구현은 하지 않음 | 관리되는 라이브러리, 기존 비밀 키·등록 그대로(재등록 없음). 시간 창·재사용 방지·복구 코드는 우리 코드 유지 |
| R05 | 채택. ZXing core 3.6.0만, PNG는 `ImageIO` | 쓰지 않는 간접 의존성 3개 제거 |
| R06 | **Tailwind 4·daisyUI 5로 올리지 않음**(메인테이너 결정 2026-12-20: "오래된 브라우저 지원이 빠지면 안 된다"). 테마 빌드의 npm 패키지는 잠금 파일로 고정 | 결과 CSS는 정적 파일이라 빌드 도구가 오래돼도 운영 위험 없음 |

겹치는 기존 결정(2026-12-16): Redis, aspectjweaver, swagger 애너테이션, `flyway-core` 줄은 그대로 둔다. 리뷰 PR #228은 병합하지 않고 닫고 이 문서를 개선 PR로 옮겼다.

## 구현·검증 결과

사전 검토에서 별도 사본에 R01·R02를 함께 적용해 Boot 4.0.0의 `compileTestFixturesJava`가 통과했고 `-Xlint:deprecation`으로 R03 경고를 확인했다(Codex).

개선 PR #231([작업 기록](../prompts/2026-12-20-dependency-review-05-fixes.txt)), 기준 javaboard 808b2e5(Boot 4.0.0)에서 만들고 Dependabot 업데이트(#230, Boot 4.2.0·Gradle 9.9) 뒤 main 8cb781d를 합쳐 다시 검증:

- R01: `build.gradle` 운영·testFixtures, 2cpu-custom `build.gradle`을 `spring-boot-starter-webmvc`로. 두 스타터의 pom 의존성이 같음(Maven Central 4.0.0·4.2.0 확인).
- R02: testFixtures `tools.jackson.core:jackson-databind`, `FakeSocialServer`는 `JsonMapper`. Boot 4.2(Flyway 12.11)에서는 Flyway가 Jackson 2 databind를 더 가져오지 않아 운영 jar의 Jackson 2는 애너테이션(`jackson-annotations` 2.21, Jackson 3가 씀)만 남음(`docs/LICENSES.md`, Boot 4.2 업데이트분도 함께 다시 만듦).
- R03: `ArticleSearchRepository.countByBoard`를 `createTupleQuery`·`cb.tuple`로.
- R04: `TotpCodes`가 otp-java 3.0.0(`HOTPGenerator.generate(step)`, `SecretGenerator.generate(160)`, `TOTPGenerator.getURI`)을 씀. 시간 창·재사용 방지·상수 시간 비교·복구 코드는 그대로. 호환 확인: 옛 java-totp로 만든 무작위 비밀 키 1,000개 × 6단계(6,000개) 코드가 모두 같았고(임시 테스트, 확인 뒤 옛 라이브러리 제거), 그중 12개를 `TotpCodesTest`에 고정. RFC 6238 부록 B SHA-1 값 6개도 검사. otp-java 3.0.0은 `HMACAlgorithm.SHA1`에 사용 중단 표시를 했으나(SHA-256 권장) 인증 앱 호환과 기존 등록 때문에 SHA-1을 유지(`@SuppressWarnings`, 다음 큰 버전에서 없어지면 다시 검토).
- R05: `com.google.zxing:core:3.6.0`만, PNG는 `ImageIO`. 빠진 운영 의존성: java-totp, ZXing javase, JCommander, jai-imageio-core(`docs/LICENSES.md`). `TotpCodesTest`가 만든 QR을 ZXing으로 다시 읽어 등록 주소와 같은지 확인.
- R06: `scripts/site-themes/package.json`·`package-lock.json`, `build-site-themes.sh`는 `npm ci`. 다시 만든 `daisyui-themes.css`는 바뀌지 않음. editor npm의 Dependabot은 결정 사항이 아니라 넣지 않음.
- 검증: 전체 테스트(1,096개, 건너뜀 87은 선택 실행 테스트) 통과, `AdminScreensBrowserTest`의 관리자 OTP 등록(QR 표시·CSP 콘솔 오류 없음) 통과, 2cpu-custom `./gradlew build` 통과.
