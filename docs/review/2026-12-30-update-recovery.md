# 업데이트 실패와 백업 복구 검토

**결정 완료, U05만 빼고 고침** · 2026-12-30 · 리뷰 PR [#897](https://github.com/2cpukr/javaboard/pull/897)(닫음) · [재현 기준 0aafb275c](https://github.com/2cpukr/javaboard/commit/0aafb275c962e1cce75f24912379eb6f520d7ec6) · [등록 전 대조 4bacb8877](https://github.com/2cpukr/javaboard/commit/4bacb88772dfcc7458f1fe4933ae911fdcaba253)

**우선 확인할 것은 복원한 DB를 어느 버전이 처음 여는가이다.** 연속 실패 때 복원할 백업을 잘못 고를 수 있고(U01), 맞는 백업을 골라도 되돌리기 안내대로라면 실패한 새 버전이 먼저 실행될 수 있다(U03).

| 항목 | 적용 조건 | 영향 | 검토자 권고 |
|---|---|---|---|
| [U01](#u01) | DB 변경 후 두 번 연속 기동 실패 | 높음 · 이전 JAR과 복원용 백업 시점이 다름 | 복원할 백업을 이전 JAR과 함께 식별 |
| [U02](#u02) | 서비스 실행 중 상태 확인과 백업이 모두 실패 | 높음 · 서비스 중지 상태에서 점검 화면 해제 | 서비스 상태와 응답을 각각 확인 |
| [U03](#u03) | 설치 문서 10.3에서 8.7 전체를 수행 | 높음 · 복원 직후 새 버전의 마이그레이션 재실행 가능 | 문서의 기동 순서 수정 |
| [U04](#u04) | 자기 계정 설치에서 상대·절대 업로드 경로 혼용 | 중간 · 파일 위치 오류 또는 복원 실패 | 경로별 복원 안내와 검증 추가 |
| [U05](#u05) | #864 전후 같은 회원의 두 키가 집계 시간 안에 공존 | 낮음 · 일별 최대 동시접속 값에 영향 | 전환이 끝났다면 추가 개발 보류 권고 |

[2cpu-custom의 실행 스크립트](https://github.com/2cpukr/2cpu-custom/blob/356965a29d32cbe6d61d7607a60e69809c2f195e/update-switch.sh#L7-L13)는 사이트 폴더를 지정해 코어 스크립트를 호출한다. [설치 방식 분기](https://github.com/2cpukr/javaboard/blob/4bacb88772dfcc7458f1fe4933ae911fdcaba253/update-switch.sh#L57-L63)에 따라 U01~U03은 주로 `/opt/javaboard`의 systemd 설치, U04는 자기 계정으로 소스 폴더에서 실행하는 설치에 해당한다. 실제 운영 서버의 설치 방식은 확인하지 않았다.

## U01

### 연속 실패 뒤 이전 JAR과 백업 시점이 달라진다

[교체 스크립트](https://github.com/2cpukr/javaboard/blob/4bacb88772dfcc7458f1fe4933ae911fdcaba253/update-switch.sh#L93-L107)는 시도할 때마다 백업을 만들고, 직전 버전이 응답하지 않았으면 기존 `javaboard.jar.prev`를 보존한다. 그러나 [시간 초과 안내](https://github.com/2cpukr/javaboard/blob/4bacb88772dfcc7458f1fe4933ae911fdcaba253/update-switch.sh#L116-L123)는 방금 만든 백업을 사용하라고 한다.

실제 교체 스크립트에 모의 서비스와 백업 명령을 연결했다. 새 버전이 DB를 변경한 뒤 응답하지 않는 상황을 파일로 모의했다.

| 시도 | 결과 | 보관된 이전 JAR | 이번에 백업한 DB |
|---|---|---|---|
| 정상 A에서 B로 교체 | B가 DB를 변경한 뒤 기동 실패 | A | A 시점 |
| 중지된 B에서 C로 교체 | C도 기동 실패 | A | B 시점 |

두 번째 안내를 따르면 A가 B의 DB를 열게 된다. 변경 내용이 A와 호환되면 기동할 수도 있다. 이 실험에서 확인한 것은 버전과 백업 시점의 불일치다. 실제 DB 기동 실패나 데이터 손실까지 재현하지는 않았다.

**제안** 이전 JAR을 보관할 때 대응하는 백업 식별자도 함께 기록한다. 재시도 때 새 백업을 만들더라도 정상 버전 복원에 필요한 기존 연결은 유지한다. 대응 관계가 불분명하면 최신 백업 사용을 단정하지 않는다. [백업 파일명](https://github.com/2cpukr/javaboard/blob/4bacb88772dfcc7458f1fe4933ae911fdcaba253/deploy/javaboard-backup.sh#L7-L9)이 분 단위이고 [같은 경로에 교체](https://github.com/2cpukr/javaboard/blob/4bacb88772dfcc7458f1fe4933ae911fdcaba253/deploy/javaboard-backup.sh#L31-L34)하므로 같은 분에 두 번 백업할 때도 확인한다. 이 충돌 가능성은 코드에서 확인했다.

**검증 기준** [기존 재시도 테스트](https://github.com/2cpukr/javaboard/blob/4bacb88772dfcc7458f1fe4933ae911fdcaba253/src/test/java/com/javaboard/config/UpdateScriptsTest.java#L166-L179)의 실패 후 성공 외에 실패 후 재실패를 추가한다. A 시점 백업이 남아 있어야 하며 안내가 그 백업을 가리켜야 한다. 이미 DB가 변경됐을 수 있으므로 자동으로 되돌리지 않는 원칙은 유지한다.

## U02

### 백업 실패 뒤 이전 서비스가 꺼져 있고 점검 화면도 사라진다

[상태 확인](https://github.com/2cpukr/javaboard/blob/4bacb88772dfcc7458f1fe4933ae911fdcaba253/update-switch.sh#L53-L55)은 5초 안에 `/healthz`가 200을 반환해야 성공한다. [HealthController](https://github.com/2cpukr/javaboard/blob/4bacb88772dfcc7458f1fe4933ae911fdcaba253/src/main/java/com/javaboard/controller/site/HealthController.java#L30-L35)는 실행 중에도 DB가 응답하지 않으면 503을 반환한다.

실행 중인 모의 서비스가 503을 반환하게 한 뒤 백업도 실패시켰다. [교체 스크립트](https://github.com/2cpukr/javaboard/blob/4bacb88772dfcc7458f1fe4933ae911fdcaba253/update-switch.sh#L78-L98)는 `was_up=no`로 판단해 서비스를 중지하고, 백업에 실패한 뒤 이전 JAR을 그대로 두면서 재기동을 건너뛰고 점검 화면을 해제했다. [설치 안내](https://github.com/2cpukr/javaboard/blob/4bacb88772dfcc7458f1fe4933ae911fdcaba253/INSTALL.md#L1219-L1223)와 다른 결과다. 이전 시도의 점검 화면이 남아 있는 상황에서 재시도 중 백업이 실패해도 점검 화면이 해제됐다.

**제안** 중지 전 systemd의 실행 상태와 점검 화면이 이미 켜져 있었는지를 확인한다. 서비스 상태를 알 수 없으면 중지 전에 중단하는 방안도 검토한다. 이전에 실행 중이던 서비스를 다시 켰다면 정상 응답을 확인한 뒤 이번 시도에서 켠 점검 화면만 해제한다.

**검증 기준** 실행 중 200·503·시간 초과, 원래 중지된 경우를 구분한다. 백업 실패와 이전 버전 재기동 실패를 각각 시험하고 JAR, 실행 상태, 점검 화면을 함께 확인한다. 원래 중지된 서비스를 임의로 켜지 않는다.

## U03

### 되돌리기 중 새 버전이 복원한 DB를 먼저 열 수 있다

[설치 안내 10.3](https://github.com/2cpukr/javaboard/blob/4bacb88772dfcc7458f1fe4933ae911fdcaba253/INSTALL.md#L1284-L1296)은 8.7을 따라 복원한 뒤 이전 JAR을 복사하도록 안내한다. [8.7의 복원 단계](https://github.com/2cpukr/javaboard/blob/4bacb88772dfcc7458f1fe4933ae911fdcaba253/INSTALL.md#L1060-L1078)에는 서비스 시작이 포함된다. 두 절을 그대로 이어서 수행하면 새 버전이 먼저 실행되어 마이그레이션을 다시 적용할 수 있다. 실행 중인 서비스에 다시 시작 명령을 내려도 이전 JAR로 교체되어 실행된다고 보장할 수 없다.

**제안** 10.3에서 8.7을 따라갈 마지막 단계를 명시한다. 점검 화면 유지 → 서비스 중지 → 대응하는 DB와 필요한 파일 복원 → 이전 JAR 배치 → 한 번만 기동 → 실행 버전·정상 응답·탈퇴 및 파기 기록 재처리 결과 확인 → 점검 화면 해제 순서로 안내한다.

**검증 기준** 일반 복원과 버전 되돌리기를 각각 따라 읽는다. 되돌리기 때 복원한 DB를 처음 여는 프로세스가 이전 버전인지 확인한다. 이 항목은 문서 대조 결과다.

## U04

### 한 묶음 안에 있는 파일의 복원 기준 경로가 다르다

[자기 계정 백업](https://github.com/2cpukr/javaboard/blob/4bacb88772dfcc7458f1fe4933ae911fdcaba253/deploy/run-here.sh#L141-L158)은 사이트 안의 `data/`와 별도로 지정한 외부 폴더를 함께 묶는다. [8.0의 복원 안내](https://github.com/2cpukr/javaboard/blob/4bacb88772dfcc7458f1fe4933ae911fdcaba253/INSTALL.md#L570-L572)는 절대 경로가 있으면 전체 묶음에 `-C /`를 붙이도록 한다.

| 원래 파일 위치 예시 | tar 안에서의 이름 | 전체를 루트 기준으로 풀면 |
|---|---|---|
| 사이트 폴더 안 `data/attachments/photo` | `data/attachments/photo` | `/data/attachments/photo`로 풀리거나 권한 오류 |
| 외부 `/srv/icons/level.png` | `srv/icons/level.png` | `/srv/icons/level.png` |

임시 사이트 폴더와 외부 폴더에 파일을 만들고 GNU tar로 묶었다. 별도의 임시 폴더를 루트로 가정해 풀었을 때 `data/`가 그 바로 아래 생겼다. 실제 시스템 루트에는 풀지 않았다.

**제안과 검증 기준** 먼저 묶음 안의 경로를 확인하고 사이트 안의 항목과 외부 항목을 나누어 각 위치에 복원하도록 안내한다. [기존 테스트](https://github.com/2cpukr/javaboard/blob/4bacb88772dfcc7458f1fe4933ae911fdcaba253/src/test/java/com/javaboard/config/UpdateScriptsTest.java#L288-L318)는 백업 목록을 확인한다. 복원 시험에서는 두 파일의 위치와 내용까지 원본과 비교하고 잘못된 위치에 복사본이 없는지 확인한다.

## U05

### 회원 접속 키 전환이 최대 동시접속 통계에 남는다

[#864](https://github.com/2cpukr/javaboard/pull/864)에서 안내한 전환 중 중복 집계의 후속 확인이다. [새 접속 키](https://github.com/2cpukr/javaboard/blob/4bacb88772dfcc7458f1fe4933ae911fdcaba253/src/main/java/com/javaboard/service/presence/CurrentVisitors.java#L89-L95)와 앞자리가 `m`인 옛 키가 공존할 수 있다. [최대 동시접속 집계](https://github.com/2cpukr/javaboard/blob/4bacb88772dfcc7458f1fe4933ae911fdcaba253/src/main/java/com/javaboard/service/analytics/DailyPeakOnline.java#L47-L64)는 [기존 최댓값보다 클 때만](https://github.com/2cpukr/javaboard/blob/4bacb88772dfcc7458f1fe4933ae911fdcaba253/src/main/java/com/javaboard/repository/analytics/DailyVisitStatRepository.java#L22-L26) 갱신한다.

H2에서 한 회원의 옛 키를 넣고 같은 회원의 새 요청을 기록한 뒤 최대 동시접속 집계를 호출했다. 옛 키를 만료 처리하고 집계를 다시 호출했다.

| 조건 | 실제 인원 | 현재 접속자 | 당일 최대 |
|---|---:|---:|---:|
| 두 키 공존 | 1 | 2 | 2 |
| 옛 키 만료 | 1 | 1 | 2 |

중복되는 시간에 집계가 실행되고 그 수가 기존 최댓값을 넘을 때만 영향이 있다. 이후 실제 접속자가 그 수를 넘으면 다시 갱신된다. 격리한 Redis에서 같은 정렬 집합 연산을 확인한 결과 [새 정리 작업](https://github.com/2cpukr/javaboard/blob/4bacb88772dfcc7458f1fe4933ae911fdcaba253/src/main/java/com/javaboard/service/presence/RedisPresenceStore.java#L27-L38)이 처리하지 않는 옛 회원 전용 집합 `javaboard:presence:members`에는 항목이 남았고 만료 시간도 없었다.

**제안** 전환이 끝난 사이트는 일회성 오차를 감수하고 추가 개발을 보류할 수 있다. Redis 사용 사이트는 구버전 서버가 모두 종료된 뒤 옛 회원 전용 집합의 잔존 여부와 정리 필요성을 확인한다. 전체 접속자 집합과 구분한다. 실제 운영 통계가 잘못되었는지는 확인하지 않았다.

## 검증 범위

- 최초 리뷰에서 PostgreSQL 18 마이그레이션과 배포 스크립트를 포함한 기존 테스트 94건을 확인했다. 첫 실행에서 임시 사본에 예제 설정 파일이 없어 1건이 실패했다. 저장소의 예제 파일을 포함해 배포 테스트 12건을 다시 실행했고 모두 통과했다.
- 추가로 모의 서비스·백업 명령, 임시 폴더의 tar, H2 전환 시험, 격리한 Redis의 정렬 집합 연산을 사용했다. 운영 서버, 실제 systemd 교체 및 운영 DB 복구는 시험하지 않았다.
- 등록 전 기준 커밋과 최신 코드를 대조했다. 관련 스크립트와 접속자 집계 로직, 설치 문서의 해당 절차에는 변경이 없었다. 이번 문서 등록 때 실행 시험을 반복하지 않았다.

## 교차 검토 요약

Claude Code가 실제 스크립트와 실제 jar 두 버전(V189까지, V193까지), PostgreSQL 16, 가짜 데이터로 다시 실행했다. systemd와 sudo는 흉내 낸 것이다. 근거와 재현 결과는 [PR #897의 댓글](https://github.com/2cpukr/javaboard/pull/897#issuecomment-8210419770)에 있다. 위 링크의 줄 번호는 검토 기준 커밋을 따른다.

| 항목 | 의견 | 확인한 것 |
|---|---|---|
| U01 | 동의 | 이전 jar는 V189까지인데 가장 새 백업은 V193. 이전 jar가 V193 DB에서 오류 없이 켜져 알아채기 어렵다. 같은 분의 두 번째 백업은 첫 백업을 덮어쓴다 |
| U02 | 부분 동의 | DB가 돌아와도 사이트가 꺼져 있다. 다시 켤지(실행 중이었나)와 이전 jar로 남길지(정상으로 켜진 적이 있나)를 나눠야 한다. 하나로 합치면 계속 죽는 새 버전이 이전 jar 자리를 덮어 U01이 나빠진다 |
| U03 | 동의 | 새 버전이 켜지기는 하는 경우, 안내를 끝까지 따라도 실행 중인 것은 새 버전이었다. 이미 켜진 서비스에 `start`는 아무 일도 하지 않는다 |
| U04 | 부분 동의 | 일반 계정이면 `/data`를 만들 수 없어 오류로 끝난다. root로 풀 때만 조용히 다른 곳에 생긴다 |
| U05 | 사실은 동의, 개선은 불필요 | 업데이트 때 한 번뿐인 통계 오차이고 #864를 지난 사이트에는 다시 생기지 않는다 |

새로 찾은 문제:

| 항목 | 문제 |
|---|---|
| N1 | 소스 폴더에서 켜는 방식은 프로세스가 살아 있는지만 보고 이전 jar를 바꿔, 응답 없이 멈춘 새 버전 뒤에 다시 업데이트하면 마지막 정상 jar가 없어진다 |
| N2 | `/opt` 방식은 잘 돌던 사이트가 교체 순간 5초 안에 답하지 못하면 이전 jar를 새로 남기지 않아, 한 번만 실패해도 두 버전 전 jar와 바로 전 백업이 남는다 |
| N3 | 소스 폴더 방식에서 DB 장애 중에 교체하면 이전 버전도 다시 켜지지 않고, DB가 돌아와도 꺼져 있다 |
| N4 | 되돌리기 안내에 점검 화면을 끄는 단계와 다음 업데이트의 `git checkout main`이 없고, 다시 시도할 때 업데이트 전 위치를 덮어쓴다 |

## 최종 결정

2026-12-30 메인테이너 결정: **U05만 빼고 모두 고친다**(U01~U04, N1~N4).

- **U01·N1·N2**: 켜진 것을 확인한 jar의 체크섬을 `javaboard.jar.ok`에 적고, 지금 응답하거나 그 표시와 같은 jar만 `javaboard.jar.prev`로 남긴다. 실패하면 이전 jar에 맞는 백업을 알린다: `/opt` 방식은 이전 jar를 남긴 시각으로(백업 폴더는 root만 봄), 폴더 방식은 파일 이름으로. 백업 이름에 초를 넣는다.
- **U02**: 백업에 실패하면 처음 상태로 되돌린다. 실행 중이던 서비스는 다시 켜고, 이미 켜져 있던 점검 화면은 끄지 않는다. 정상 응답을 기다린 뒤 점검 화면을 끄는 방법은 쓰지 않는다(DB 장애 중에는 응답이 오지 않아, DB가 돌아와도 점검 화면이 남음).
- **N3**: 멈추기 전에 DB에 접속되는지 보고, 안 되면 바꾸지 않고 끝낸다.
- **U03·U04·N4**: `INSTALL.md` 8.0, 8.7, 10.1, 10.3을 고친다.
- **U05**: 현행 유지. Redis로 접속자를 세는 사이트만 `javaboard:presence:members` 키를 한 번 지운다([#864](https://github.com/2cpukr/javaboard/pull/864)에 안내함).
- 새 버전이 켜지지 않아도 자동으로 되돌리지 않는 원칙은 그대로 둔다. 자동 되돌리기, 백업 목록 관리, 복원 스크립트는 서버 한 대 운영에 지나쳐 만들지 않는다.

## 구현·검증 결과

- 개선 PR: [#PRNUM](https://github.com/2cpukr/javaboard/pull/PRNUM). 작업 기록: [2026-12-30-update-recovery.txt](../prompts/2026-12-30-update-recovery.txt).
- 테스트: `UpdateScriptsTest`(연속 실패, 느린 순간의 교체, 백업 실패 때 처음 상태, 멈춘 새 버전, DB 장애, 파일 되살리기)와 `BackupScriptTest`.
- 고친 스크립트를 실제 jar 두 버전과 PostgreSQL 16으로 다시 실행해 U01, U02, N1, N3이 기대한 결과로 끝나는 것을 확인했다. N2는 흉내 낸 서비스로 확인했다. 실제 systemd와 운영 서버에서는 확인하지 않았다.
