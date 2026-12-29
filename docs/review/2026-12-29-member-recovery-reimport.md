# D02·D03 회원 파기 후 복원과 재이관 검토

**결정 완료(D02 현행 유지, D03 보류, 2cpu 안내 보완)** · 2026-12-29 · [javaboard 0.6.84-beta (#832)](https://github.com/2cpukr/javaboard/commit/00da34ca8f3aca6dc9ebd32cf6da50417bb02a43) · [2cpu-custom #113](https://github.com/2cpukr/2cpu-custom/commit/5cbdc1bc803f952f3f24fae50b55cf8c3fa6cb24)

[12월 28일 데이터 리뷰의 결정](2026-12-28-data-integrity-lifecycle.md#최종-결정)을 기준으로 두 가지를 다시 확인했다. **백업을 복원하면 기존 회원 번호에 파기 기록을 적용할 수 있다. 재이관으로 새 회원 번호가 생기면 종전 파기 기록이 그 계정을 처리하지 못한다.**

| 항목 | 이전 결정 | 이번 검토 의견 |
|---|---|---|
| [D02](#d02) 코어 · 가입 취소 후 복원 | [#816](https://github.com/2cpukr/javaboard/pull/816)에서 수정 | 확인한 범위에서 정상. 현행 유지 권장 |
| [D03](#d03) 2cpu-custom · 옛 아이디 보관 | 사이트 이관 전까지 보류 | 재이관하는 동안 회원 연결을 유지한다. 이관 종료 후 정리 조건을 사이트에서 결정한다. |

## D02

### 복원하면 어떤 닉네임을 다시 쓸 수 있는가

[가입 취소 정책](../features/02-email-verification.md#L9-L12)은 미인증 상태에서 가입이 취소되면 닉네임을 해제한다. 일반 탈퇴 회원은 글과 댓글에 닉네임이 남는다. [복원 정책](../features/02-member-management.md#L24-L26)은 복원한 DB의 가입 대기 상태를 기준으로 두 경우를 구분한다.

| 복원한 회원 상태 | 파기 기록을 적용한 결과 |
|---|---|
| 인증 대기, 레벨 1, 미인증 이메일 있음, 인증 이력 없음 | 닉네임이 가명으로 바뀌고 이전 닉네임의 중복 판정 키가 0건이 됐다. 다른 테스트 회원에게 같은 닉네임을 지정해 저장했다. |
| 인증 대기 아님, 그 밖의 조건은 동일 | 원래 닉네임과 중복 판정 키 1건이 유지됐다. |
| 파기 기록을 다시 적용 | 이미 처리한 회원은 추가 처리 0건이었다. |
| 일반 파기 기록이 있지만 백업에는 아직 가입 대기 상태인 경우 | 가입 취소로 판정해 닉네임을 해제했다. 다시 실행하면 추가 처리 0건이었다. |

[MemberPurgeService](../../src/main/java/com/javaboard/service/member/MemberPurgeService.java#L77-L135)는 상태를 바꾸기 전에 미완료 가입 여부를 판단하고 [UserProfile.setNickname](../../src/main/java/com/javaboard/domain/member/UserProfile.java#L126-L130)이 중복 판정 키도 갱신한다. [파기 기록](../../src/main/java/com/javaboard/service/member/MemberLedger.java#L47-L58)에는 시각·회원 번호·종류만 남으므로 백업 뒤에 인증을 마쳤는지까지 구분하지 않는다.

**권고** 마지막 행은 현행 기준에 부합한다. 이 예외를 위해 파기 사유를 추가로 보관할 필요는 낮다. [기존 복원 테스트](../../src/test/java/com/javaboard/service/member/MemberLedgerTest.java#L211-L243)에 향후 같은 닉네임을 다시 사용할 수 있는지까지 확인하면 좋다.

## D03

### 회원 연결을 언제까지 보관해야 하는가

[사이트 이관표](https://github.com/2cpukr/2cpu-custom/blob/5cbdc1bc803f952f3f24fae50b55cf8c3fa6cb24/src/main/resources/db/migration/V1000__Twocpu_legacy_ids.sql)의 `MEMBER` 행은 옛 아이디와 새 회원 번호를 연결한다. 코어에서 회원을 파기해도 이 행은 남는다. 이관 작업이 끝난 뒤에도 보관하면 가명으로 바뀐 계정과 옛 아이디를 계속 연결할 수 있다. 반대로 중간에 지우면 [회원 이관 단계](https://github.com/2cpukr/2cpu-custom/blob/5cbdc1bc803f952f3f24fae50b55cf8c3fa6cb24/src/main/java/com/javaboard/sites/twocpu/legacy/MemberImportStep.java#L98-L113)가 이미 처리한 사람을 구분하지 못한다.

**가상 이관으로 확인한 순서**

1. [사이트 테스트 자료](https://github.com/2cpukr/2cpu-custom/blob/5cbdc1bc803f952f3f24fae50b55cf8c3fa6cb24/src/test/java/com/javaboard/sites/twocpu/legacy/LegacyImportWebTest.java#L87-L119)를 이관했다. 원본에서 활성인 회원 한 명은 코어의 재파기 경로로, 이미 탈퇴한 회원 한 명은 탈퇴 기한 경과 경로로 파기했다. 두 회원의 연결 행은 각각 한 건 남았다.
2. 회원 연결을 유지하고 같은 자료를 다시 이관한 뒤, 가상 DB에서 두 회원의 연결 행만 제거하고 같은 이관을 반복했다. 매번 [LegacyIds의 메모리 목록](https://github.com/2cpukr/2cpu-custom/blob/5cbdc1bc803f952f3f24fae50b55cf8c3fa6cb24/src/main/java/com/javaboard/sites/twocpu/legacy/LegacyIds.java#L35-L53)을 비워 DB에서 다시 읽었다.
3. 새 번호로 회원이 생성된 뒤 코어의 파기 기록을 재적용하고, 같은 옛 작성자의 글 한 건을 원본에 추가해 한 번 더 이관했다.

| 확인한 결과 | 두 회원의 연결 유지 | 두 회원의 연결 제거 |
|---|---|---|
| 같은 자료 재이관 시 생성된 회원 | 0명 | 2명 모두 새 번호. 원본 상태에 따라 활성 1명과 탈퇴 1명 |
| 먼저 옮긴 글의 작성자 | 이전 회원 번호 유지 | 이전 회원 번호 유지 |
| 기존 글·댓글의 옛 주소 | 동일한 주소로 연결 | 회원 연결만 제거한 직후와 재이관 후 모두 동일한 주소로 연결 |

특히 **파기 기록 2건을 다시 읽었지만 추가 처리 0건, 실패 0건이었고 새 활성 계정은 그대로였다.** [MemberLedgerReplay](../../src/main/java/com/javaboard/service/member/MemberLedgerReplay.java#L88-L124)는 회원 번호로 대상을 찾는다. 나중에 옮긴 글은 새 회원 번호에 연결됐다. [LegacyAuthors](https://github.com/2cpukr/2cpu-custom/blob/5cbdc1bc803f952f3f24fae50b55cf8c3fa6cb24/src/main/java/com/javaboard/sites/twocpu/legacy/LegacyAuthors.java#L30-L55)는 이미 작성자가 있는 글의 번호를 바꾸지 않아 동일한 옛 작성자의 글이 두 번호로 나뉜다.

이 결과는 **회원 연결을 제거한 뒤 옛 원본을 다시 이관하는 경우**에 해당한다. 현재 연결을 유지한 상태의 반복 이관에서는 재생성을 관찰하지 않았다. 새로 생긴 탈퇴 계정은 [사이트 운영 안내](https://github.com/2cpukr/2cpu-custom/blob/5cbdc1bc803f952f3f24fae50b55cf8c3fa6cb24/MANUAL.md#L104-L113)에 따라 다음 기동에서 다시 파기될 수 있다. 여기서는 재이관 직후 상태와 기록 재적용까지 확인했다.

### 사이트 운영에 제안하는 기준

| 시점 | 제안 |
|---|---|
| 일부 게시판을 나중에 옮기거나 실패분을 재시도할 수 있는 동안 | 회원 파기 때마다 연결을 지우지 않는다. 이관 담당자와 종료 판단 시점을 정하고 옛 아이디를 열람할 수 있는 범위를 제한한다. |
| 마지막 이관 검증 | 누락된 게시판과 글·댓글, 비어 있는 작성자, 중복 계정 수동 연결이 남았는지 확인한다. 재실행 필요가 사라지면 옛 원본을 다시 투입할 수 없도록 변환기 실행 경로와 원본 접근을 정리한다. |
| 재이관 종료 확정 뒤 | 사이트에서 `MEMBER`만 일괄 정리하는 방안을 검토한다. [옛 주소 처리](https://github.com/2cpukr/2cpu-custom/blob/5cbdc1bc803f952f3f24fae50b55cf8c3fa6cb24/src/main/java/com/javaboard/sites/twocpu/legacy/LegacyUrls.java#L30-L55)에 필요한 `BOARD`·`ARTICLE`·`COMMENT`는 보존한다. 수동 연결 설정, 이관 결과 안내와 백업의 옛 아이디 보관 범위도 함께 확인한다. |
| 정리 전 백업을 복원할 때 | 이미 종료한 이관을 다시 실행하지 않도록 확인하고, 복원된 회원 연결에도 같은 정리 기준을 적용한다. |

**권고** 코어 파기 로직의 변경은 제안하지 않는다. 2cpu에서 실제 이관 일정을 정할 때 재이관을 종료할 조건과 회원 연결을 정리할 시점을 함께 합의한다. 종료를 보장할 수 없는 동안은 일괄 제거를 보류한다.

## 검증 범위

- 코어 H2에서 `MemberLedgerTest` 10건, `UnverifiedSignupTest` 3건, `MemberAutoPurgeTest` 2건, `PurgedMemberRecordsTest` 1건을 통과했다. 코어와 사이트를 함께 빌드해 `LegacyImportWebTest` 2건도 통과했다.
- 저장소 밖에서 D02·D03을 각각 임시 검사로 실행했다. D02는 백업 시점의 행을 구성하고 실제 기록 재적용과 프로필 저장을 확인했다. D03은 H2의 가상 원본과 대상 DB에서 실제 변환기를 실행했다. 검사 간 자료가 섞이지 않게 기존 사이트 테스트와 추가 검사를 별도 실행했다.
- 운영 자료·실제 백업 파일·서버 프로세스 재시작·실제 MySQL 및 PostgreSQL은 검증 범위에 포함하지 않았다. 운영 DB와 양쪽 저장소의 구현·테스트 파일은 변경하지 않았다.

## 교차 검토 요약

Claude Code가 두 저장소의 코드를 읽고 H2 임시 테스트로 다시 실행했다. 근거와 반례는 [PR #835의 댓글](https://github.com/2cpukr/javaboard/pull/835#issuecomment-8169862372)에 있다. 위 경로와 줄 번호는 검토 기준 커밋을 따른다.

| 항목 | 의견 | 결론 |
|---|---|---|
| D02 | 동의 | 현행 유지. 백업 뒤 인증하고 탈퇴했지만 아직 파기 전이면 닉네임이 남는데, 평소 탈퇴한 회원과 같은 결과라 고치지 않는다 |
| D03 | 동의, 종료 조건 보완 | 이관을 끝낼 때 다시 본다. `MEMBER`를 모두 지우고 재이관하면 살아 있는 회원도 건너뛰어 새로 옮긴 글이 글쓴이 없이 들어간다 |
| N1(새 발견) | 2cpu 안내 보완 | 이관 전 백업으로 되돌린 뒤 다시 이관할 때 회원 번호가 밀리면, DB 밖 기록 파일이 번호로만 회원을 찾아 다른 활성 회원을 완전 삭제한다. 이관한 회원의 가입 시각은 옛 가입일이라 번호 재사용 확인도 통과한다 |

이관을 끝낸 것으로 볼 조건(D03):

1. 옮기기로 한 단계(첨부, 포인트 내역, 쪽지 등)를 모두 돌렸거나 더 옮기지 않기로 정했다.
2. 마지막 이관을 한 번 더 돌려 새로 옮긴 회원·글·댓글과 실패가 모두 0이다.
3. "글쓴이를 못 찾은 글·댓글"과 "이미 있는 아이디" 안내를 처리했거나 그대로 두기로 했다.

그 뒤 `MEMBER`를 정리한다면, `ARTICLE` 행은 있는데 `MEMBER` 행이 없을 때 변환기가 이관을 거절하게 한다.

## 최종 결정

2026-12-29 메인테이너 결정: **안내만 보완한다.** 두 저장소의 코드는 바꾸지 않는다.

- D02는 현행을 유지한다. 파기 사유를 더 보관하지 않는다.
- D03은 [2026-12-28 결정](2026-12-28-data-integrity-lifecycle.md#최종-결정)대로 보류한다.
- N1은 2cpu-custom의 `MANUAL.md`에 되돌린 뒤 다시 옮기는 순서를 더한다.

## 구현·검증 결과

- [2cpu-custom #114](https://github.com/2cpukr/2cpu-custom/pull/114)에서 `MANUAL.md` "8"에 순서를 더했다: 변환기 없이 한 번 켜기 → `Member ledger:` 줄 확인 → 새로 백업 → 기록 파일을 지우고 이관.
- H2 임시 테스트에서 번호가 한 칸 밀리게 한 뒤 확인했다. 기록 파일을 두면 활성 회원이 완전 삭제됐고, 순서대로 하면 그 회원은 그대로 남고 옛 탈퇴 회원만 파기됐다. 실제 백업 파일과 PostgreSQL에서는 확인하지 않았다.
- 리뷰 PR #835는 병합하지 않고 닫으며, 이 문서만 옮겨 남긴다. 작업 기록은 [2026-12-29-member-recovery-review.txt](../prompts/2026-12-29-member-recovery-review.txt)이다.
