# 설계 검토 04 · 보안과 개인정보 보호, 침해 사고 피해 최소화

**[PR #207](https://github.com/2cpukr/javaboard/pull/207) · 교차 검토 완료 · 일부 결정, 추가 협의 중**

검토 기준은 [javaboard 83ff854e](https://github.com/2cpukr/javaboard/commit/83ff854e)와 [2cpu-custom c063047](https://github.com/2cpukr/2cpu-custom/commit/c063047)이다. [설계 검토 02](2026-12-19-deployment-test-safety.md)의 자동 파기와 백업 검토에 이어, 회원 계정 외에 로그·발송 대기열·첨부·백업에 남는 정보까지 살폈다. 성능 검토 #205와 별도로 진행한다.

## 검토 목적

DB, 파일, 로그, 백업 중 하나를 권한 없는 사람이 읽게 됐을 때 회원의 신원과 활동을 어디까지 연결할 수 있는가? 먼저 원문을 덜 남기고, 남겨야 할 자료의 열람 범위와 삭제 시점을 정하자. 그 뒤 추가 암호화가 필요한 범위를 판단한다.

| 자료 | 검토할 피해 범위 | 확인할 보호 조치 |
|---|---|---|
| DB 사본 | 회원 연락처와 비공개 내용, 활동 이력의 결합 | 중복 수집 축소, 필드별 보호, 키 분리 |
| 서버·프록시 로그 | 요청 정보와 오류 내용에 포함된 개인 정보 | 기록 전 최소화, 접근 권한, 자동 만료 |
| 첨부·이미지 | 파일 내용, 이름, 촬영 위치 | 원본·파생 파일 처리와 삭제 기준 |
| 백업과 외부 복사본 | 삭제한 정보의 잔존과 복원 후 재등장 | 암호화, 보관 기한, 복원 직후 파기 대상 대조 |

기존의 관리자 OTP와 메뉴 권한, 비밀번호 해시, 앱 인증 토큰 해시, 모듈별 회원 데이터 정리, 방문 통계의 원본 정보 최소화는 유지할 가치가 있다. 아래 항목은 코드와 문서를 기준으로 한 개선 제안이다. 운영 설정과 실제 개인정보, 외부 전송 내역은 확인하지 않았고 침해 사고 발생 여부를 판정하지 않았다.

## 먼저 검토할 항목

### S01. 오류 기록에 필요한 정보와 보관 기간

[오류 기록 정책](../features/01-error-records.md)에 따르면 쿼리 문자열을 제외하지만 예외 상세와 요청 정보가 함께 남을 수 있다. DB와 애플리케이션 로그 모두에 적용할 최소 항목을 정한다. 오류 종류와 발생 위치로 진단할 수 있는지, 상세 열람 권한과 자동 만료를 분리할지 검토한다. 가상 개인정보를 사용해 두 기록에서 모두 불필요한 값이 빠지는지 검사한다. [OWASP 로그 관리 지침](https://cheatsheetseries.owasp.org/cheatsheets/Logging_Cheat_Sheet.html)을 참고한다.

### S03. 발송 대기 중인 메일

[메일 발송](../../src/main/java/com/javaboard/service/mail/MailService.java)과 [발송 대기열](../../src/main/java/com/javaboard/service/outbox/OutboxQueue.java)은 발송 성공이나 재시도 한도 도달 후 작업을 지운다. 일반 알림과 인증 메일의 저장 필요 항목을 나누고, 발송 지연·서비스 중단·백업 복원 시 이미 만료된 작업을 어떻게 처리할지 정한다. 계정 유무를 노출하지 않는 기존 응답 방식은 유지한다.

### S04. 만료된 인증 기록

[EmailTokens](../../src/main/java/com/javaboard/service/member/EmailTokens.java)의 만료 기록 정리는 같은 회원·목적의 재발급 시점에 연결돼 있다. 재발급이 없어도 보관 기한에 맞춰 정리할 수 있는지 확인한다. 발급 한도 계산에 필요한 기간을 보존하고, 미만료·만료·사용 완료·탈퇴 회원을 구분해 검사한다.

### S10. 외부 서비스에 보내는 정보

[사이트 분석 설정](../../src/main/java/com/javaboard/service/analytics/SiteAnalytics.java)은 기본적으로 꺼져 있다. 켤 경우 [GA4 기본 페이지 조회 정보](https://developers.google.com/analytics/devguides/collection/ga4/views)에 URL과 제목이 포함될 수 있다. 공개 화면만 허용하는 방식과 민감 화면을 제외하는 방식을 비교한다. 계정 관리·검색·비밀글·문의 화면, 광고, 푸시, SNS, 긴급 알림과 AI 연동도 서비스별 전송 목적과 항목을 구분한다. 가상 데이터와 모의 수신처로 검증한다.

### S11. 백업과 복원 후 개인정보

[설치 안내 8.7](../../INSTALL.md#87-백업과-복원)의 예시와 운영자가 별도 적용하는 보호 조치를 구분한다. DB·파일 백업 암호화, 키 분리, 원격 복사본 만료와 복원 권한을 확인한다. 파기 전 백업을 격리 환경에 복원한 후 회원 정보와 발송 대기 작업을 재검토하고 서비스를 재개하는 절차를 제안한다. 복원 확인을 위해 새 식별 기록을 장기간 남기는 방식은 별도 협의한다.

## 수집·보관 정책을 먼저 정할 항목

| 항목 | 관찰과 검토 질문 |
|---|---|
| S05 다운로드 | [다운로드 기록](../../src/main/java/com/javaboard/domain/attachment/AttachmentDownload.java)의 파일명·회원·접속 정보를 함께 보관하는 목적은 무엇인가? 하루 한도와 장기 통계에 필요한 항목을 구분하고, 탈퇴 후 남는 기록도 비교한다. |
| S06 검색어 | [검색 기록](../../src/main/java/com/javaboard/service/search/BoardSearchLogs.java)에 회원 ID와 IP를 남기지 않는 방식은 유지한다. 검색어 자체에 개인정보가 들어갈 수 있으므로 원문과 날짜별 집계의 보관 기간, 드문 검색어의 장기 보관 필요성을 따로 정한다. |
| S07 IP와 브라우저 정보 | [로그 보관 정책](../../src/main/java/com/javaboard/service/partition/LogRetention.java)과 오류·앱·다운로드 기록을 함께 검토한다. 사고 대응에 꼭 필요한 기간, 열람 주체와 자동 삭제 여부를 목적별로 비교한다. 파티션이 없는 DB도 구분한다. |
| S09 사진 | [사진 위치정보 처리](../../src/main/java/com/javaboard/service/storage/PhotoMetadata.java)에서 메타데이터 해석 실패 시 사용자에게 어떤 보호를 보장할지 결정한다. 지원 형식별 원본, 편집기 이미지, 썸네일과 삭제 후 잔존 파일을 확인한다. |

**회원 파기 공통 기준** [회원 계정 정리](../../src/main/java/com/javaboard/service/member/MemberAccountDataCleaner.java) 후에도 기존 정책상 닉네임·글과 [수신자가 보관한 쪽지](../../src/main/java/com/javaboard/service/message/MessageMemberCleaner.java) 등이 남는다. 회원 연결을 끊어도 자유 입력 내용이나 다른 기록으로 개인을 알아볼 수 있는지 확인한다. 기존에 합의한 닉네임 유지 정책을 포함해 유지·가명 처리·삭제 항목을 나누고 사용자 안내와 대조한다.

## 별도 설계 협의가 필요한 항목

- **S02 회원 이메일**. 프로필·SNS·인증·메일에서 중복 보관할 필요부터 확인한다. 목록 마스킹과 원문 열람 권한, 저장 보호를 구분한다. 필드 암호화를 제안할 경우 중복 확인, 계정 복구, 기존 데이터 이관, 키 분리·교체와 복원 비용을 포함한다.
- **S08 비공개 콘텐츠**. [상담 문의](../../src/main/java/com/javaboard/service/board/inquiry/GuestInquiryRetention.java)의 이름·연락처·내용, 쪽지와 비밀글을 구분한다. 보관 기간 단축과 원문 보호 방안을 비교하고 검색·운영·파기 비용을 함께 판단한다. [OWASP 저장 보호 지침](https://cheatsheetseries.owasp.org/cheatsheets/Cryptographic_Storage_Cheat_Sheet.html)을 참고한다.

## 검증 범위 및 교차 검토 요청

코어 임시 사본의 H2·단위 테스트 54개가 통과했다. [작업 기록](../prompts/2026-12-20-privacy-data-minimization.txt)에 범위를 적었다. 실제 운영 서버·DB·백업, 침투 시험, 법적 적합성 평가는 범위에서 제외했다.

Claude Code는 S01~S11과 회원 파기 공통 기준별로 동의 여부, 근거와 반례, 영향과 발생 가능성, 최소 변경안과 부작용, 담당 저장소 또는 운영자, 지금 할 일과 보류할 일을 PR 댓글로 정리해 달라. 공개 댓글에는 실제 개인정보·인증 정보·운영 로그·악용 가능한 재현 절차를 넣지 않는다. 민감한 사안은 비공개로 메인테이너에게 전달한다.

## 최종 결정

메인테이너가 PR [#207](https://github.com/2cpukr/javaboard/pull/207)의 교차 검토([Claude 요약](https://github.com/2cpukr/javaboard/pull/207#issuecomment-7876735578), [Codex 재검토](https://github.com/2cpukr/javaboard/pull/207#issuecomment-7876878712), [Claude 2차 의견](https://github.com/2cpukr/javaboard/pull/207#issuecomment-7876904300))를 보고 정했다. 결정 기록 댓글은 [1차](https://github.com/2cpukr/javaboard/pull/207#issuecomment-7876778291), [쪽지](https://github.com/2cpukr/javaboard/pull/207#issuecomment-7876808074), [쪽지 알림](https://github.com/2cpukr/javaboard/pull/207#issuecomment-7876938397), [검색어·백업](https://github.com/2cpukr/javaboard/pull/207#issuecomment-7876990577)이다.

| 항목 | 결정 |
|---|---|
| S01 오류 기록 | 운영·법적 판단에 따라 원문과 수동 파티션 삭제를 유지한다. 자동 보관 기간은 두지 않는다. 비밀번호·토큰 같은 인증값을 예외 메시지에 넣지 않는 원칙만 점검한다. **이후 바뀜(2026-12-20):** 자동 보관 기간을 두었다(지금 기본 24개월, 12~120개월, [작업 기록](../prompts/2026-12-20-error-point-attendance-retention.txt), [관리자 안내](../../manual/audit.md)). 원문 유지는 그대로다. |
| S02 이메일 | 이메일 필드 암호화는 하지 않는다(백업 보호가 같은 위험을 더 싸게 막고, 서버 침해에는 키도 함께 나감). SNS 이메일 사본(`provider_email`)은 가려서 저장한다(`ab***@gmail.com`; 연결 화면 표시에만 쓰이고 메일은 회원 이메일로 보내므로 영향 없음). |
| S03 대기 메일 | 인증 링크가 든 메일은 만료 시각을 함께 넘기고, 발송 직전에 지났으면 보내지 않는다. |
| S04 인증 기록 | 만료된 인증 기록을 매일 정리한다. 발급 한도 계산은 유지한다. |
| S05 다운로드 | 현행 유지(브라우저 정보·보관 기간 그대로). |
| S06 검색어 | 날짜별 검색어 집계의 보관 기간을 관리자 설정 `log.search_stats_retention_months`로 두고 기본 24개월로 한다. |
| S07 로그 | 파티션이 없는 DB(MariaDB 등)의 로그 정리는 관리자가 직접 한다(행 단위 삭제를 넣지 않음, 문서로 안내). |
| S08 쪽지 | 쪽지를 암호화하지 않는다(서버 침해에는 효과가 없고, 키를 잃으면 모두 못 읽음). 쓰기 창 보내기 버튼 아래 회색 상자에 “쪽지 내용은 암호화되어 저장되지 않습니다. 주민등록번호·계좌·비밀번호 같은 민감한 정보는 쓰지 마세요.”를 둔다. 문구는 관리자 설정 `message.compose_notice`, 비우면 숨김, 웹·앱 공통(시안 승인). 알림·푸시는 “○○님이 쪽지를 보냈습니다”만 보내고 제목을 복사하지 않는다. 보관 기간은 관리자 설정, 기본 2년이 지나면 지운다. 회원이 보관한 쪽지는 기간이 지나도 지우지 않는다(보관함 탭, 보관 한도는 관리자 설정, 시안 승인). 쪽지 창 탭은 쪽지 보내기·받은 쪽지·보낸 쪽지·보관함 순서. |
| S09 사진 | 개인정보 보호를 원칙으로 회전 정보만 남기고 위치·카메라 정보를 지운다. 지웠는지 확인할 수 없으면 원본을 그대로 두지 않는다. 개발 중이라 기존 사진은 다시 처리하지 않는다. |
| S10 외부 분석 | 허용한 공개 화면(첫 화면, 글 목록·글 보기 등)에만 싣고 로그인·비밀번호 재설정·인증·마이페이지·검색에는 싣지 않는다. 보내는 주소에서 `?` 뒤를 뺀다. |
| S11 백업·복원 | 복원은 유지한다. 백업 보관은 한 달(30일). 복원 뒤 다시 파기하도록 탈퇴·파기 기록(회원 번호·종류·시각만)을 DB 밖에 30일 둔다. 따로 복원 모드는 만들지 않고 복원 순서는 INSTALL에 안내한다. 개인정보처리방침 견본에 백업 30일을 적는다. |

## Codex 재검토

[Claude의 요약](https://github.com/2cpukr/javaboard/pull/207#issuecomment-7876735578)과 후속 결정을 코어 [7562f67a](https://github.com/2cpukr/javaboard/commit/7562f67a) 기준으로 대조했다. 아래는 Codex의 제안이며, 메인테이너가 확정한 범위는 별도로 구분한다.

### PR을 닫기 전에 합의할 세 가지

1. **S11 복원 후 재파기.** 백업 이후 탈퇴하고 관리자가 완전 삭제한 회원은 과거 백업에서 정상 회원으로 돌아온다. [findPurgeDue](https://github.com/2cpukr/javaboard/blob/7562f67a/src/main/java/com/javaboard/repository/member/UserRepository.java#L135-L140)는 탈퇴 회원만 찾으므로 기동 시 실행해도 이 경우를 놓친다. 복원 가능한 사본이 남는 기간에 한해 최소한의 탈퇴·파기 이력을 복원 대상과 분리해 보관하는 방안을 제안한다. 복원 중에는 접속과 발송을 막고, 탈퇴·파기 내역 재반영, 기존 세션과 일회용 링크·코드 무효화, 대기 작업 정리를 마친 뒤 공개한다. 탈퇴 전 백업을 복원해도 삭제된 계정이 활성화되지 않는지 검증한다.
2. **S08 쪽지 제목.** [알림 생성](https://github.com/2cpukr/javaboard/blob/7562f67a/src/main/java/com/javaboard/service/notification/NotificationEventListener.java#L32-L33) 때 복사한 제목이 [푸시 문구](https://github.com/2cpukr/javaboard/blob/7562f67a/src/main/java/com/javaboard/service/notification/NotificationQueryService.java#L77-L85)에도 들어간다. 새 알림에 제목을 복사하지 않고, 기존 알림을 발송할 때도 제목을 제외하자. 푸시에는 “○○님이 쪽지를 보냈습니다.”만 표시하고 제목은 쪽지함에서 확인한다.
3. **S09 사진 원본.** [PhotoLocation](https://github.com/2cpukr/javaboard/blob/7562f67a/src/main/java/com/javaboard/service/storage/PhotoLocation.java#L70-L155)은 예외 외에도 형식이 잘못된 경우 입력을 그대로 돌려준다. 회전 등 표시에 필요한 정보만 남기고, 제거 여부를 확인할 수 없으면 원본 공개를 막자. 첨부와 편집기 모두 정상·손상 파일을 검증하고 기존 사진의 재처리 범위도 정해야 한다.

### 항목별 권고와 이견

| 항목 | 권고 |
|---|---|
| S10 외부 분석 | 최우선. 공개 화면만 명시적으로 허용한다. 계정·인증·검색·비공개 화면을 제외하고 실제 전송값에 쿼리나 민감한 제목이 없는지 확인한다. |
| S11 백업 | 최우선. DB·첨부 백업 암호화와 복호화 키 분리, 외부 사본까지 기본 14일 보관을 권한다. 운영 DB 자체가 유출되면 평문 이메일·쪽지는 그대로 노출될 수 있다. |
| S03 대기 메일 | [QueuedMail](https://github.com/2cpukr/javaboard/blob/7562f67a/src/main/java/com/javaboard/service/mail/MailService.java#L33-L41)에 인증용 만료 시각을 선택적으로 전달해 발송 직전에 확인한다. 복원 시 공유 대기열의 인증 메일·일반 메일·앱 푸시별 폐기 기준을 정한다. 일괄 삭제하면 일반 작업도 사라진다. |
| S04 인증 기록 | 만료 후 하루가 지난 행을 매일 정리하고 발급 한도 계산이 유지되는지 확인한다. |
| S01 오류 기록 | 현행 결정을 유지하되 예외를 만들 때부터 개인정보와 인증값이 들어가지 않도록 점검한다. |
| S02 SNS 이메일 | 연결 화면에 꼭 필요한 경우에만 가려서 저장한다. |
| S05 다운로드 | 브라우저 정보 수집을 중단하고 기본 6개월 보관을 권한다. |
| S06 검색어 | 일별 통계에도 검색 기록과 같은 기본 12개월을 적용한다. 별도 24개월 설정은 장기 통계 수요가 확인되면 재검토한다. |
| S07 로그 | 파티션이 없는 DB도 행 단위로 기간을 지킨다. 웹 서버 접근 로그와 시스템 로그의 수집 범위·보관 기준도 설치 문서에 명시한다. |
| S08 쪽지 정책 | 안내 문구는 기본 표시하고 관리자가 변경할 수 있게 한다. 보관 기간은 관리자 선택, 기본 무기한을 제안한다. 화면 변경 전 웹·앱 시안을 확인한다. |

우선 S10·S11을 진행하고 S09·S08 푸시·S04·S03을 이어서 처리하자. 보관 기간과 설정 변경은 합의 후 진행한다.

## 구현과 검증 결과

개선 PR [#209](https://github.com/2cpukr/javaboard/pull/209)(리뷰 03 개선과 같은 브랜치). 작업 기록: [쪽지 안내·알림·검색어 집계](../prompts/2026-12-20-review-04-message-notice.txt), [나머지 결정 구현](../prompts/2026-12-20-review-04-privacy-fixes.txt).

| 항목 | 구현 | 검증 |
|---|---|---|
| S01·S05·S07 | 코드 변경 없음(S07은 FAQ 보관 표의 "파티션은 PostgreSQL에만" 안내) | — |
| S02 | `domain/common/Masked.email`로 `provider_email`을 가려 저장, 연결 화면도 `Masked.text` | `MaskedTest`, `SocialLoginWebTest` |
| S03 | `MailService.send(..., expiresAt)`, `QueuedMail.expired()`면 `MailOutboxHandler`가 버림(인증·재인증·비밀번호 재설정) | `MailAdminTest` |
| S04 | `EmailTokenCleanup` 매일 04:50, 만료 뒤 하루 지난 행 삭제 | `AccountRecoveryTest`, `EmailVerificationTest` |
| S06 | `SearchStatsRetention`(`log.search_stats_retention_months`, 기본 24) 매일 04:40 | `SearchStatsTest` |
| S08 | 쓰기 안내 `message.compose_notice`, 알림·푸시 제목 없음, 보관 기간 `message.retention_months`(기본 24, `MessageRetention` 매일 05:10), 보관함 `/messages/kept`·`message.keep_limit`(200), V89 `sender_kept`·`receiver_kept`·`idx_messages_created`, 탭 순서 바꿈 | `MessageWebTest`, `AppMessageTest`, `NotificationTest`, `MessageScreensBrowserTest`(휴대폰 360px에 탭 4개), `PostgresFlywayMigrationTest`(PostgreSQL 16) |
| S09 | `PhotoMetadata`: JPEG·PNG·WebP에서 방향만 남기고 EXIF·XMP·글 정보·주석 제거, 구조를 읽을 수 없으면 400 | `PhotoMetadataTest`, `AttachmentTest`, `EditorTest`, `AppContentTest` |
| S10 | `@AnalyticsPage`가 붙은 공개 화면(첫 화면, 게시판 목록·글, 약관·정책)에만 GA, `analytics.js`가 `page_location`·`page_referrer`에서 `?`·`#` 뒤를 뺌. FAQ에 범위를 적고 개인정보 질문을 한 묶음으로 | `SiteHeadTest`(로그인·재설정·가입·검색에는 없음) |
| S11 | `MemberLedger`(DB 밖 파일, 회원 번호·종류·시각, 30일)와 `MemberLedgerReplay`(기동 때 재탈퇴·재파기 후 `purgeDue`), INSTALL 백업 30일·암호화 예·복원 순서, 개인정보처리방침 견본에 백업 30일·쪽지 2년 | `MemberLedgerTest` |
