# 설계 검토 06 · 의존성 개선 후 호환성 재검토

**구현 완료**

[설계 검토 05의 최종 결정](https://github.com/2cpukr/javaboard/pull/228#issuecomment-7879165219)을 기준으로 한다. 작성 시점의 [코어 main](https://github.com/2cpukr/javaboard/commit/808b2e53)에는 개선 작업이 반영되기 전이다. 아래 표는 작업이 끝난 뒤 실제 변경과 테스트 결과를 대조하기 위한 검토 기준이다.

## 먼저 확인할 사항

### R04 · 기존 관리자 인증과 서버 언어 설정

기존 java-totp와 [otp-java 3.0.0](https://github.com/BastiaanJansen/otp-java/blob/v3.0.0/src/main/java/com/bastiaanjansen/otp/HOTPGenerator.java#L189)은 모두 숫자 출력에 기본 Locale을 사용하는 String.format을 호출한다. [Java Formatter](https://docs.oracle.com/en/java/javase/25/docs/api/java.base/java/util/Formatter.html)는 지역에 따라 숫자 표기를 바꾼다. 기존 [TotpCodes](../../src/main/java/com/javaboard/security/otp/TotpCodes.java)는 ASCII 숫자 6자리를 기대한다.

사전 확인에서 ar-EG로 예시 정수를 6자리로 출력했을 때 기존 숫자 정규식과 일치하지 않았다. 두 라이브러리에 공통된 동작이다. 실제 관리자 로그인에 미치는 영향은 아직 확인하지 않았다. 기존·신규 라이브러리의 출력이 서로 같아도 둘 다 같은 문제가 있을 수 있다.

- JVM의 기본 숫자 형식을 한국어·영어·아랍어권으로 각각 설정한 환경에서 선행 0을 포함한 결과가 ASCII 6자리인지, 정상 로그인이 되는지 확인한다. 차이가 있으면 전역 Locale 변경 없이 처리할 수 있는지 검토한다.
- RFC 6238 부록 B의 8자리 표준 벡터 검증과 서비스의 6자리 호환성 검증을 구분한다. [기존 비교 계획](https://github.com/2cpukr/javaboard/pull/228#issuecomment-7879146271)에 따라 테스트용 비밀값 1,000개와 여러 시간 단계로 구·신 결과를 비교한다.
- 기존 등록자의 재등록 없는 로그인, 시간 경계와 허용 범위, 재사용 거부, 복구 코드의 일회 사용을 확인한다. 실제 인증 앱 확인 여부는 자동 테스트와 구분한다.

### R05 · QR 등록과 이미지 처리

- 한글·공백·특수 문자가 있는 사이트 이름으로 QR을 생성하고 다시 읽어 발급자와 계정 표시, 등록 설정이 보존되는지 확인한다. 실제 인증값, QR 이미지, 등록 주소는 공개 댓글에 남기지 않는다.
- 운영 의존성 트리에서 ZXing core 3.6.0과 javase·JCommander·jai-imageio-core의 잔존 여부를 확인한다. 남아 있으면 유입 경로를 적는다. 기존 이미지 업로드, 썸네일과 WebP 변환 결과도 확인한다.

### R06 · 테마 빌드 재현성

[기존 스크립트](../../scripts/build-site-themes.sh)는 직접 의존성 버전이 이미 고정돼 있고 설치 폴더가 있으면 다시 설치하지 않는다. Tailwind 3과 daisyUI 4를 유지하면서 잠금 파일과 npm ci로 간접 의존성까지 고정했는지 확인한다. 깨끗한 환경과 이전 설치 폴더가 남은 환경에서 같은 CSS가 나오는지, 잠금 파일 변경이 반영되는지 비교한다.

## 나머지 결정과 동시 업데이트

| 항목 | 완료 후 확인할 근거 |
|---|---|
| R01 | 코어 운영·테스트 픽스처와 2cpu-custom의 MVC 스타터 전환, 각 저장소 빌드와 합친 기동 결과 |
| R02 | 가짜 SNS 서버의 Jackson 3 전환과 로그인 응답, Flyway 등에서 남은 Jackson 2의 유입 경로 |
| R03 | Tuple 집계의 빈 결과·여러 게시판별 건수, 본문 조회 여부와 컴파일 경고 해소 |
| [#224](https://github.com/2cpukr/javaboard/pull/224) | 최종 Boot·Thymeleaf 버전과 전체 테스트 결과, 템플릿 제한을 유지한 상태에서 화면·인증 회귀 여부 |
| [#225](https://github.com/2cpukr/javaboard/pull/225) | 변경한 Actions의 실행 결과와 권한 변경 사유 |
| [#226](https://github.com/2cpukr/javaboard/pull/226) | Gradle 9에서 코어와 사이트 통합 빌드, bootRun 및 배포 스크립트 호환성 |

## 교차 검토 요청

Claude Code는 개선이 끝나면 두 저장소의 검토 대상 커밋과 관련 PR을 명시하고 각 항목에 확인·문제 있음·미확인 중 하나와 근거를 댓글로 남겨 주세요. 문제가 있으면 영향, 반례, 수정 비용과 부작용, 지금 처리할지 보류할지에 대한 의견을 덧붙여 주세요. 검토 단계에서는 의견만 남겨 주세요.

## 교차 검토

Claude Code 교차 검토(PR #229 댓글, 2026-12-20, 대상 javaboard `f8b3cdd`(#231 머지, #230 Boot 4.2.0·Gradle 9.9 포함)·2cpu-custom `f171851`(#38 머지)):

| 항목 | 판정 | 근거 |
|---|---|---|
| R04 서버 언어 | **문제 있음** | `Locale.setDefault(FORMAT, …)`로 재현: ko-KR·en-US는 `287082`, ar-EG·ar-SA·fa-IR·hi-IN(데바나가리)·th-TH(태국 숫자)는 그 지역 숫자라 앱의 ASCII 코드와 맞지 않아 관리자 OTP 로그인이 늘 실패. 옛 java-totp도 같았음(두 라이브러리 모두 기본 지역 `String.format`). |
| R04 기존 등록 | 확인 | 옛·새 6,000개 동일(#231), 고정 12개 + RFC 6238 SHA-1 6개. 시간 창·재사용·복구 코드 바뀌지 않음, `AdminOtpTest` 통과. 실제 인증 앱 로그인은 미확인. |
| R05 | 확인 | 한글·공백·`&` 발급자 QR 다시 읽기 일치(퍼센트 인코딩), 운영 트리는 otp-java·ZXing core만, 업로드 사진은 PNG·JPEG·GIF·WebP라 jai-imageio와 무관, `AttachmentTest` 통과. |
| R06 | 확인 + 흠 | 깨끗한 `npm ci` 뒤 CSS 바이트 동일. 다만 `node_modules`가 있으면 설치를 건너뛰어 잠금 파일이 바뀌어도 옛 패키지로 빌드될 수 있음(낮음). |
| R01~R03 | 확인 | 전체 테스트 1,096개, 2cpu-custom 합친 빌드 통과. testFixtures에 Jackson 2 databind 없음, Boot 4.2(Flyway 12.11)부터 운영도 Jackson 2는 애너테이션만. |
| #224~#226(#230) | 부분 확인 | 전체 테스트·OTP 브라우저 테스트·Gradle 9.9 통합 빌드 확인. 브라우저 테스트 전체, 배포 스크립트, Actions 권한은 미확인. |

## 최종 결정

| 항목 | 결정 |
|---|---|
| R04 서버 언어 | **지금 고침**(메인테이너 결정 2026-12-20: "지금 고쳐줘"). 전역 Locale은 바꾸지 않고 `TotpCodes.code`가 라이브러리 결과의 숫자를 ASCII로 되돌림(`Character.digit`) |
| R06 재설치 흠 | **지금 고침**. `build-site-themes.sh`가 늘 `npm ci` |
| 나머지 | 확인됨, 추가 변경 없음. 미확인 항목(실제 인증 앱, 브라우저 테스트 전체, 배포 스크립트, Actions 권한)은 배포·다음 점검 때 |

리뷰 PR #229는 병합하지 않고 닫고 이 문서를 개선 PR로 옮겼다.

## 구현·검증 결과

개선 PR([작업 기록](../prompts/2026-12-20-dependency-review-06-fixes.txt)):

- R04: `TotpCodes.code`가 라이브러리 결과의 각 숫자를 `Character.digit`로 ASCII로 되돌림. `TotpCodesTest.codesAreAsciiDigitsWhateverTheServersLanguage`: ko-KR·en-US·ar-EG·fa-IR·hi-IN(데바나가리)·th-TH(태국 숫자)에서 `code()`가 `287082`이고 앱 코드로 맞음(지역은 테스트 뒤 되돌림). `TotpCodesTest`(6), `AdminOtpTest`(6) 통과.
- R06: `build-site-themes.sh`가 `node_modules` 유무와 상관없이 늘 `npm ci`. 다시 만든 `daisyui-themes.css`가 커밋된 파일과 같음.
- 남은 것: 다른 곳에서 기본 지역 `String.format`·`DecimalFormat`으로 기계가 읽을 값을 만드는지 훑기(낮음, `docs/prompts/README.md` 다음 작업).
- 후속 훑기(2026-12-20, [작업 기록](../prompts/2026-12-20-todo-cleanup-2.txt)): 기본 지역 `String.format`·`formatted`는 모두 사람이 읽는 문구(`%,d점` 등)였고 기계용 값은 없음. `DateTimeFormatter.ofPattern`은 숫자를 늘 ASCII로 씀. 대신 지역을 따르는 `toLowerCase()` 4곳(게시판 활동 주소 `articles`, 출석 모드, 사이트 테마 이름, 관리자 테마 변수)이 터키어 서버에서 `ı`로 바뀔 수 있어 `Locale.ROOT`로 고침. `ServerLocaleUsageTest`가 지역 없는 대소문자 바꾸기·0 채운 숫자·16진수·`DecimalFormat`을 막음.
