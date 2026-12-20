# 설계 검토 02 · 데이터 보호와 배포 안정성

**2026-12-19 초안 · Claude Code 교차 검토 · 2026-12-19 메인테이너 결정 · 구현 완료**

[설계 검토 01](2026-12-18-core-site-separation.md) 구현 후 다음 기능 개발에 앞서 데이터 손실, 개인정보 보관, 접근 권한, 장애 복구와 처리량에 영향을 주는 부분을 살폈다. 기준은 [코어 e3119ee](https://github.com/2cpukr/javaboard/commit/e3119ee)와 [사이트 1b7eb02](https://github.com/2cpukr/2cpu-custom/commit/1b7eb02)다. 아래 순서는 검토 우선순위다. 운영 장애나 실제 유출을 확인한 사례는 없다.

| 순서 | 검토 항목 | 근거 | 담당 |
|---|---|---|---|
| 우선 | R01 테스트 DB 보호 | 가드 단위 검사 | 양쪽 |
| 우선 | R02 배포 조합과 복구 | 이전 코어에서 홈 렌더링 실패 재현 | 사이트 빌드·운영 |
| 우선 | R03 백업 시점과 복원 | 운영 지침과 파일 삭제 코드 대조 | 코어 운영 문서 |
| 우선 | R04 탈퇴 회원 완전 삭제 진행 | 실패를 가정한 모의 시험 | 코어 |
| 정책 확인 | R05 첨부 사용량과 권한 | H2 집계 검사와 권한 테스트 | 코어 |
| 부하 시험 전 | R06 홈 캐시와 동시성 | 코드에서 확인한 실행 순서 | 코어 |
| 보완 | R07 관리자 인증 회귀 검사, R08 빈 메뉴 | HTTP 응답 확인 | 사이트 테스트·코어 화면 |

## R01. 테스트 DB 보호 범위

[코어 가드](../../src/testFixtures/java/com/javaboard/support/TestDatabaseGuard.java)와 [사이트 가드](https://github.com/2cpukr/2cpu-custom/blob/1b7eb02/src/test/java/com/javaboard/sites/twocpu/support/TestDatabaseGuard.java#L15-L26)는 빈 생성 전에 URL을 검사한다. 사이트에서 메모리 H2는 허용하고 PostgreSQL·MariaDB 예시는 거부했다. 추가 단위 검사에서는 파일 H2와 URL 누락도 통과했다. 파일 H2에 테스트의 `create-drop`이 적용되면 기존 테이블을 잃을 수 있다. URL 누락만으로 실제 DB 연결을 단정할 수 없다. 검사는 문자열만 전달했다.

**제안** 일반 테스트는 메모리 H2만 허용하고 누락·파일·서버형 URL의 거부를 검증한다. 코어의 PostgreSQL 마이그레이션 검사는 전용 임시 스키마 예외가 필요하다. 이 예외와 DB를 사용하지 않는 컨텍스트를 어떻게 구분할지 검토해 달라. 운영 DB로 확인하지 않는다.

## R02. 배포할 두 버전을 함께 검사

| 코어 | 사이트 | 관찰 |
|---|---|---|
| e3119ee | 1b7eb02 | 외부 화면 폴더를 비운 조건에서 사이트 테스트 9개 통과, 통합 JAR 생성 및 포함 파일 확인 |
| 4b62008 | 1b7eb02 | 컴파일 성공, 홈 응답은 200이었으나 [사이드바](https://github.com/2cpukr/2cpu-custom/blob/1b7eb02/custom/templates/fragments/sidebar.html#L6)가 요구한 `fragments/sidebar-parts`를 찾지 못해 렌더링 중단 |

[사이트 README](https://github.com/2cpukr/2cpu-custom/blob/1b7eb02/README.md#L58-L62)의 업데이트 절차는 이미 테스트를 포함한다. [홈 테스트](https://github.com/2cpukr/2cpu-custom/blob/1b7eb02/src/test/java/com/javaboard/sites/twocpu/TwoCpuScreensWebTest.java#L91-L98)는 바닥글까지 검사해 이 실패를 잡았다. `bootJar`만 실행하거나 HTTP 상태만 검사하면 놓칠 수 있다.

**제안** 배포할 두 커밋과 검증된 JAR을 연결해 보관하고 배포 경로에서 결합 테스트와 홈 끝까지의 렌더링 검사를 수행한다. [CustomFiles](../../src/main/java/com/javaboard/config/custom/CustomFiles.java)는 외부 화면을 먼저 읽으므로 외부 파일이 있으면 해당 버전도 연계한다. DB 변경이 있는 복구는 R03과 함께 판단한다. 별도의 최소 버전 선언이 더 필요한지, 현재 테스트를 배포 조건으로 삼으면 충분한지 의견을 요청한다.

## R03. 일상 백업에서 DB와 첨부파일의 시점 차이

[INSTALL 8.7](../../INSTALL.md#L739-L815)의 일상 백업 예시는 DB 덤프 후 파일을 복사한다. [AttachmentService](../../src/main/java/com/javaboard/service/attachment/AttachmentService.java#L57-L79)는 삭제 커밋 후 파일을 지운다. 덤프에 남은 첨부가 파일 복사 전에 삭제되면 복원한 글에서 파일이 빠질 수 있다. [업데이트 직전 백업](../../INSTALL.md#L914)은 이미 앱을 멈추도록 안내한다.

**제안** 운영 규모에 따라 쓰기를 잠시 멈추거나 같은 시점을 복원할 수 있는 저장소 스냅샷을 검토한다. 격리한 복원 환경에서 마이그레이션 상태, 앱 기동, DB의 첨부 참조와 파일 존재, 대표 글의 다운로드까지 대조한다. 허용할 데이터 손실 시간과 복구 소요 시간은 운영자가 정한다. 실제 PostgreSQL 복원은 이번에 수행하지 않았다.

## R04. 탈퇴 회원 자동 삭제가 뒤쪽 대상까지 진행되는가

[MemberAutoPurge](../../src/main/java/com/javaboard/service/member/MemberAutoPurge.java#L69-L95)는 [탈퇴일이 오래된 순서](../../src/main/java/com/javaboard/repository/member/UserRepository.java#L123-L127)로 첫 100건을 반복 조회한다. 한 묶음에서 처리한 수가 0이면 종료한다. 첫 묶음 전체가 계속 실패하면 이후 회원의 개인정보도 정해진 대기 기간을 넘어 남을 수 있다.

**모의 시험** 대상 101건을 순서대로 돌려주는 저장소와 앞 100건에 예외를 내는 삭제 서비스를 구성했다. `purgeDue()` 실행 후 101번째 호출을 기대했으나 호출되지 않았다. 한 건의 실패만으로 전체가 멈춘다는 뜻은 아니다. 실제 운영 실패 빈도는 확인하지 않았다.

**제안** 탈퇴 시각과 ID로 다음 묶음을 찾아 한 실행에서 같은 대상을 계속 재시도하지 않도록 한다. 다음 실행의 재시도와 실패 건수 확인 방법도 검토한다. 개인정보나 예외 원문을 새로 기록하지 않는다. 일부 실패, 첫 묶음 전체 실패, 같은 탈퇴 시각, 다음 실행에서 정상 복구를 시험한다.

## R05. 게시판·댓글·첨부 권한과 다운로드 집계

[BoardAccess](../../src/main/java/com/javaboard/service/board/BoardAccess.java#L106-L121)는 목록과 읽기 권한을 구분한다. [CommentService](../../src/main/java/com/javaboard/service/board/CommentService.java#L56-L75)는 댓글 권한, 원글 가시성, 비밀 댓글 답글 조건을 확인한다. [AttachmentFileService](../../src/main/java/com/javaboard/service/attachment/AttachmentFileService.java#L58-L112)는 본문 이미지에 읽기, 원본과 다운로드에 읽기 및 다운로드 권한을 요구한다. 관련 웹 테스트에서 권한 위반을 확인하지 않았다. 웹과 앱에서 본인 글만 보이는 게시판, 비밀 댓글, 권한 변경 직후의 결과가 일치하는지 추가 대조를 요청한다.

**H2에서 재현** [기존 첨부 삭제 시험](../../src/test/java/com/javaboard/controller/board/AttachmentTest.java#L357-L388)에 같은 회원의 `totalsOfMember` 비교를 추가했다. 1바이트 파일을 한 번 받은 뒤 원글을 삭제하면 횟수는 1회로 유지되지만 용량은 1바이트에서 0으로 줄었다. [집계 쿼리](../../src/main/java/com/javaboard/repository/attachment/AttachmentDownloadRepository.java#L18-L28)는 현재 남아 있는 첨부 행의 크기를 더한다.

**결정 요청** 하루 용량을 전송 당시의 기록으로 유지할지 정해야 한다. 유지한다면 기존 통계 재사용 가능성, 추가 저장량과 보관 기간, 이전 기록 처리 방식을 먼저 비교한다. [다운로드 한도](https://github.com/2cpukr/javaboard/blob/e3119ee/docs/FEATURES.md#L530)는 동시 요청 시 초과 가능성을 이미 설명한다. 이 한도를 엄격히 지켜야 하는지도 별도로 결정한다. 이번 검토에서 스키마 변경을 전제하지 않는다.

## R06. 대규모 목록과 홈 캐시의 동시 갱신

[BoardHomeService](../../src/main/java/com/javaboard/service/board/BoardHomeService.java#L91-L114)는 캐시에 없으면 DB에서 읽고 결과를 넣는다. [HomeCache](../../src/main/java/com/javaboard/service/board/HomeCache.java)는 변경 커밋 후 해당 게시판 항목을 비운다. [RecentCache](../../src/main/java/com/javaboard/service/common/RecentCache.java#L36-L64)의 개별 연산은 동기화되어 있다.

**검증할 가설** 한 요청이 이전 목록을 읽은 직후 다른 요청이 글을 삭제하고 캐시를 비우면, 첫 요청이 이전 목록을 다시 넣을 수 있다. 한 서버에서도 가능한 순서다. 실제로 오래된 글이 표시되는지는 아직 재현하지 않았다. 여러 서버의 캐시 전파 지연은 [운영 안내](../../INSTALL.md#L818-L828)에 이미 명시돼 있다.

**제안** 조회와 저장 사이에 다른 트랜잭션의 커밋을 완료시킨 뒤 다음 홈 요청에서 삭제·비밀 전환한 글이 어떻게 보이는지 확인한다. 재현되면 변경 전 조회 결과의 재저장을 막는 방식을 비교한다. 큰 게시판의 첫 조회와 반복 조회는 쿼리 수, 지연 시간 분포, 메모리 사용량을 함께 측정한다. 기존 쿼리 수와 조회 칼럼 검사는 통과했으나 대규모 부하 시험은 하지 않았다.

## R07. 로그인과 관리자 접근 거부를 구체적으로 검증

[SecurityConfig](../../src/main/java/com/javaboard/config/SecurityConfig.java)는 관리자와 회원의 로그인 체인을 분리한다. 관리자 OTP·메뉴 권한·세션 계정 검사 테스트가 통과했다. [사이트 관리자 테스트](https://github.com/2cpukr/2cpu-custom/blob/1b7eb02/src/test/java/com/javaboard/sites/twocpu/TwoCpuScreensWebTest.java#L150-L172)에서 실제 응답은 비회원 302(경로 `/admin/login`), 일반 회원 403, 최고 관리자 200이었다. 현재 거부 검사는 200이 아니고 관리 화면 표시가 없으면 500도 통과할 수 있다. 상태와 이동 경로를 검증하고 제한된 관리자 계정의 메뉴 권한별 결과도 확인하자.

## R08. 볼 수 있는 항목이 없는 모바일 메뉴

[메뉴 조각](../../src/main/resources/templates/fragments/sidebar-parts.html#L49-L54)은 구성된 목록이 비어 있어도 null이 아니면 버튼을 출력한다. 사이트 테스트의 회원 전용 게시판만 `site.menu`에 지정하고 비회원으로 홈을 요청했다. 해당 링크는 없었고 빈 메뉴와 버튼은 남았다. 설정이 없을 때만 기본 게시판 목록을 사용하고, 설정 후 표시할 항목이 없으면 버튼과 목록을 모두 숨기는 방안을 제안한다.

## 검증 범위와 교차 검토

코어 기존 테스트 64개와 사이트 기존 테스트 9개가 통과했다. PostgreSQL 전용 13개는 환경이 없어 건너뛰었다. 재현용 검사는 임시 사본에서 실행했다. [작업 기록](../prompts/2026-12-19-deployment-test-safety.txt)에 시험 범위를 남겼다.

Claude Code는 R01~R08별로 동의 여부, 코드 근거와 반례, 영향 범위, 먼저 할 일과 보류할 일을 PR 댓글로 남겨 달라. 특히 R01~R04에서 다음 개발 전에 처리할 항목을 구분해 달라. 운영 데이터 접근, 구현, 병합은 검토 범위에서 제외한다.

## 교차 검토 (Claude Code)

[리뷰 PR #139](https://github.com/2cpukr/javaboard/pull/139)에 항목별 의견을 남겼다([요약](https://github.com/2cpukr/javaboard/pull/139#issuecomment-7860892823)). Codex가 다루지 않은 것은 다음과 같다.

- **A1 템플릿 부분 출력:** `spring.thymeleaf.servlet.produce-partial-output-while-processing`이 기본값 `true`라서, 화면을 그리다 오류가 나면 상태 200과 잘린 HTML이 나갔다. R02에서 본 "200인데 렌더링 중단"의 원인이다. 배포 조합 오류뿐 아니라 모든 템플릿 오류가 감시와 테스트에서 정상으로 보였다.
- **A2 자동 파기 실패 로그:** 실패 로그의 `e.toString()`에 DB 제약 위반 값(이메일·닉네임)이 담길 수 있었다.
- **A3 홈 캐시의 개인정보 측면:** 지운 글보다 비밀로 바꾼 글의 제목이 최대 10분 보이는 것이 문제다. 그래서 R06을 부하 시험 전이 아니라 지금 고칠 일로 올렸다.

## 최종 결정 (2026-12-19)

메인테이너는 Claude Code 요약의 "지금 할 일"만 채택했다. Claude Code가 반대한 의견은 타당하다고 보아 개선하지 않는다. 보류 항목도 그렇게까지 복잡하게 할 필요가 없다고 보아 개선하지 않는다([결정 댓글](https://github.com/2cpukr/javaboard/pull/139#issuecomment-7861103408)). 리뷰 PR #139는 병합하지 않고 닫았고, 이 문서는 개선 PR에 옮겨 결정과 결과를 함께 기록한다.

| 항목 | 결정 | 근거 |
|---|---|---|
| A1 부분 출력 | 채택 | 설정 한 줄로 화면 오류가 500 오류 화면이 되어 감시·배포 확인·결합 테스트가 상태로 잡는다 |
| R04 + A2 자동 파기 | 채택 | 실패한 회원이 뒤 회원의 파기를 막으면 "탈퇴 후 30일 안에 파기" 약속을 어긴다. 로그에 개인정보를 남기지 않는다 |
| R06 홈 캐시 | 채택 | 비밀로 바꾼 글이 홈에 다시 보이는 것은 개인정보 문제다. 숫자 하나(세대 번호)로 막을 수 있다 |
| R08 빈 메뉴 | 채택 | 템플릿 조건 한 줄 |
| R07 관리자 거부 검사 | 채택 | 500도 통과하던 검사를 302·403으로 정확히 하고, 메뉴 권한 없는 관리자 거부를 더한다 |
| R01 DB 가드 | 채택(한 줄씩) | 메모리 H2만 허용한다. URL 누락은 설정 파일에 늘 값이 있어 생기지 않으므로 그대로 둔다 |
| R02 배포 조합 | 문서만 | 사이트는 코어 소스를 함께 빌드하고 결합 테스트가 조합 오류를 잡는다. 테스트를 통과한 jar만 올린다. 최소 버전 선언과 build-info 커밋 기록은 하지 않는다 |
| R03 백업 시점 | 문서만 | 첨부 삭제를 미루면 지운 파일이 더 오래 남아 개인정보 원칙과 부딪힌다(Claude 반대 채택). INSTALL 8.7에 주의만 적는다 |
| R05 다운로드 용량 | 현행 유지, 문서만 | 지운 글의 파일이 용량에서 빠져도 그것으로 더 받을 길이 사실상 없다. 스키마는 바꾸지 않는다. 권한 교차 감사는 하지 않는다 |

**하지 않는 것:** 첨부 삭제 지연, 다운로드 용량 칸 추가, 최소 코어 버전 선언, build-info 커밋 기록, URL 누락·PG 예외 재설계, 스냅샷·복원 도구, 실패 알림, 권한 교차 감사, 서버 여러 대 캐시, 대규모 부하 측정, 다른 예약 작업 로그의 `e.toString()` 정리(대부분 DB 연결 같은 기반 오류라 원문이 운영에 필요함).

## 구현과 검증 결과

| 항목 | 구현 |
|---|---|
| A1 | `application.yml` `spring.thymeleaf.servlet.produce-partial-output-while-processing: false`. `CustomFilesTest`: 응답 버퍼보다 긴 출력 뒤 오류가 나는 화면이 500이고 앞부분이 나가지 않음 |
| R04 + A2 | `UserRepository.findPurgeDue`가 (탈퇴 시각, id) 다음부터 읽고(`PurgeDue`), `MemberAutoPurge`는 실패한 회원을 그 실행에서 한 번만 시도한 뒤 다음 날 다시 시도한다. 로그에는 회원 id와 예외 종류만, 마지막에 성공·실패 수를 남긴다. `MemberAutoPurgeTest`: 앞 100명 실패 뒤 101~250번째 처리, 같은 탈퇴 시각, 다음 실행에서 복구 |
| R06 | `HomeCache.generation()`: 게시판을 버릴 때마다 +1. `BoardHomeService`가 글을 읽기 전에 받아 두고, 그사이 바뀌었으면 읽은 것을 캐시에 넣지 않는다. `HomeCacheTest` |
| R08 | `fragments/sidebar-parts :: menu` 조건. `BoardArticleTest`: 비회원이 볼 수 없는 게시판만 메뉴에 있으면 버튼과 메뉴가 없고, 읽을 수 있는 회원에게는 보임 |
| R01 | 코어·2cpu `TestDatabaseGuard`가 `jdbc:h2:mem:`만 통과시킨다. 각 `TestDatabaseGuardTest`에 파일 H2 거부 |
| R07 | 2cpu `TwoCpuScreensWebTest`: 비회원 302(`/admin/login`), 회원 403, 메뉴 권한 없는 관리자 403 |
| R02·R03·R05 | 2cpu README(테스트 통과 jar만, 외부 화면 폴더 두지 않음), INSTALL 8.7, FEATURES |
| 리뷰 처리 규칙 | `docs/DOCS_GUIDE.md` "설계 검토"(처리 순서와 `docs/review` 반영), `AGENTS.md` "7"에 한 줄 |

개선 PR과 실행한 테스트는 [작업 기록](../prompts/2026-12-19-review-02-fixes.txt)에 적는다.

**설계 검토 종료 · 구현 완료.**
