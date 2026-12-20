# 설계 검토 06 · 의존성 개선 후 호환성 재검토

**개선 작업 완료 후 교차 검토 대기**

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

## 최종 결정

추가 변경 여부는 구현 결과와 교차 검토 의견을 본 뒤 메인테이너가 정한다.

## 구현·검증 결과

이번 문서는 사전 검토 기록이다. 개선 PR과 실행한 테스트, 남은 미확인 항목은 작업 완료 후 연결한다.
