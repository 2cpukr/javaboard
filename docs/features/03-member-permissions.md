# 회원 대상 권한

- 규칙은 서버 메모리에 대상마다 둡니다(`AclRuleStore`, `javaboard.acl.rules-cache-ttl` 기본 60초, 0이면 매번 읽음; 규칙 없는 대상도 둠). 부하 테스트에서 요청마다 규칙 쿼리가 4~5번이었습니다. 규칙을 바꾸는 일(`replaceDefaultAllow`, `deleteBySubject`, `deleteByResource`)은 모두 이 클래스를 거쳐 바로 그리고 트랜잭션이 끝날 때 다시 모두 잊습니다(`AclRuleWritesTest`가 다른 곳의 저장소 쓰기를 막음, `AclRuleStoreTest`). 서버가 여러 대면 다른 서버는 그 시간 안에 반영하고, DB를 직접 고친 규칙도 그 시간 뒤에 보입니다. 테스트 설정은 규칙을 표에 바로 넣으므로 0초.
- 대상 종류마다 `service/acl`의 `AclResourceType` 빈 하나(상위를 찾는 데 쿼리가 들면 `parentsOf`를 재정의). 확인은 `MemberAclService.hasPermission`, 목록 화면은 `allowedKeys`(상속 단계마다 규칙 쿼리 하나, 행마다 확인하지 않음) 또는 `@PreAuthorize("hasPermission(#id, 'BOARD', 'READ')")`(`AclPermissionEvaluator`; 모르는 종류·권한 이름은 실패, `ADMIN_MENU`라는 종류나 선언되지 않은 `adminMenu()`는 기동 실패).
- 로그인한 회원의 등급은 세션 확인(`SessionAccountGuard`)이 비밀번호 지문과 함께 한 쿼리로 읽은 값(`security/CheckedAccount`, 그 요청에만)을 쓰고, 활성 그룹은 `service/member/ActiveGroups`가 요청마다 한 번 읽어 머리말 카드(`MemberCardService`)와 함께 씁니다.
  - 앱 토큰 요청은 토큰 확인(`AppSessionService.find`)이 같은 한 쿼리(`UserRepository.findActiveSessionAccount`)로 비밀번호 지문·관리자 여부·등급을 읽고 그 값으로 principal(`DatabaseUserPrincipal.activeMember`)과 `CheckedAccount`를 만듭니다(회원 행 전체를 네 번 읽던 것).
  - 그 밖의 요청(HTTP Basic 등)은 전처럼 읽습니다.
  - 화면마다 보이는 포인트와 안 읽은 알림·쪽지 수도 그 쿼리가 함께 읽어(`SessionAccount.Counters`, `CheckedAccount.countersOf`) 회원 행을 요청마다 한 번만 읽습니다(예전에는 세 번; `PointAdvice`, `UnreadCounters.current`; 그 요청이 수를 바꾼 뒤이거나 아직 세지 않은 계정·앱 요청은 전처럼 따로 읽음; `PageQueriesTest`).
- 주체는 `AclSubjectSource` 빈들(`service/acl/subject`, `@Order` = 표의 행 순서): 누구나 `LEVEL` 1(`LevelSubjectSource`), 레벨 2 이상인 `ACTIVE` 회원(관리자 세션·레벨 1 회원 제외)은 `LEVEL` 1..자기 레벨, `USER`(id), `GROUP`(활성 그룹 코드)도. 차단·탈퇴 회원과 비활성 그룹은 해당하지 않습니다. 새 주체 종류는 `AclSubjectType` 상수와 빈 하나입니다.
- 판정 규칙과 주체 값(`AclDecision`, `AclSubject`)은 `security/acl`에 있어 두 ACL(회원·관리자 메뉴)이 패키지 순환 없이 공유합니다. 그룹이 지워지거나(`MemberGroupDeletedEvent`) 회원이 완전 삭제되면 `AclSubjectCleaner`가 그 규칙을 지웁니다.
- 관리자 화면은 대상의 권한 표를 `AclRuleService`로 고칩니다(`GET/PUT /api/admin/acl/{type}/{key}`, 그 종류의 관리자 메뉴 READ/MANAGE — 대상이 있는지는 메뉴 권한 확인 뒤에만 알려 줌, 권한이 없으면 대상이 없어도 403; 감사 `ACL_UPDATE` 대상 `종류:키`, 상세 `added=GROUP:VIP:WRITE, removed=-`, 한쪽 최대 50개).
