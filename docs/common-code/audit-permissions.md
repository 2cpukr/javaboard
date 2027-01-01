# 감사 로그와 권한

- 감사: 기록은 `service/audit/AuditRecorder`(`recordAdminAction`, 회원 본인 작업은 `recordMemberAction`, 회원의 글·댓글 작업은 `recordBoardAction`(게시판 id·대상 id), 로그인·보안 실패는 `recordLoginSuccess`·`recordSecurityFailure`).
  - 감사 테이블은 목적별 4개(`AuditLogKind`: 관리자·회원·게시판·보안, 작업 상수의 `kind()`로 결정), 엔티티 공통은 `domain/audit/AuditLogEntry`, 화면 조회는 `service/auditlog`의 테이블별 `AuditLogReader` 하위 클래스(기록 쪽 `service/audit`는 다른 기능 패키지를 쓰지 않음), 화면은 `admin/audit-logs.html` 하나를 `AuditLogScreen`으로 나눠 씀
  - 코드로 저장된 것의 화면 이름을 글 파일에 두기(`setting-names`, `audit-names`): `service/common/NameFiles`(클래스패스의 그 폴더 파일을 모두 읽음, 사이트는 파일을 더함). 감사 로그 대상의 지금 이름은 `AuditTargetName` 빈
- 권한(ACL): 회원 대상 권한(게시판·게시판 그룹 등)은 새 대상 종류마다 `service/acl/AclResourceType` 구현 빈만 추가(상위 대상 `parentOf`로 상속), 권한을 받는 새 주체 종류(회원 등급 등)는 `AclSubjectType` 상수 + `service/acl/subject/AclSubjectSource` 구현 빈(요청자 해당 여부·키 검증·권한 표 행), 판정 규칙·주체 값은 `security/acl`(`AclDecision`, `AclSubject`),
  - 다른 모듈의 삭제에 따른 규칙 정리는 이벤트(`MemberGroupDeletedEvent`) + `AclSubjectCleaner`, 판정은 `MemberAclService.hasPermission`(목록 화면은 `allowedKeys`로 한 번에, 상위 찾기에 쿼리가 들면 `parentsOf` 재정의) 또는 `@PreAuthorize("hasPermission(#id, '종류', '권한')")`, 규칙 읽기(메모리에 둠)와 바꾸기는 `service/acl/AclRuleStore`(저장소에 직접 쓰지 않음),
  - 관리자 화면 권한 표는 `AclRuleService`(`/api/admin/acl/{종류}/{키}`)를 그대로 사용하고 화면은 `admin/acl :: scripts`(assets에) + `admin/acl :: dialog`(`common-ui/acl.js`의 `adminAcl.attach`, 상위 대상은 `data-parent-*`, 대상 이름·설명은 `acl.js`의 `kinds`), 대상을 지울 때 규칙은 `AclRuleService.forget`, 목록에 자기 권한 여부는 `keysWithOwnRules`.
  - 게시판 권한 대상 이름·권한 목록·새 그룹 기본 권한은 `service/board/BoardAcl`.
  - 어떤 권한을 받은 회원을 찾기(알려 줄 사람)는 `service/acl/AclMembers.allowed(종류, 키, 권한, 최대 수)`: 이름과 회원 그룹으로 받은 활동 회원, 레벨은 빼고. 새 주체 종류가 사람을 가리키면 `AclSubjectSource.membersOf`를 구현.
  - 한 대상에 대한 요청자의 권한 전체는 `MemberAclService.permissionsOn`(상속 단계마다 쿼리 1번).
  - 권한 관리 화면에 대상을 보이려면 `AclResourceType`의 `label()`·`entries()`(표시 순서, 상위 대상)만 구현.
  - 어떤 규칙이 결정했는지는 `AclDecision.deciding`, 회원이 로그인했을 때의 주체는 `MemberAclService.subjectsOfMember`, 권한 이름은 `AclPermission.label()`.
  - 관리자 메뉴 권한: 새 관리자 컨트롤러에는 `@AdminMenu(키, label = 이름)`(같은 메뉴의 다른 컨트롤러는 키만, 서비스가 직접 검사하면 `AdminMenu.CHECKED_BY_SERVICE`)를 붙이고, 메뉴 항목 키를 같게 맞추면 권한 없는 관리자에게 숨겨짐.
  - 서비스 안에서 검사는 `AdminMenuAccess.require(메뉴, 권한)`
- 서버가 스스로 한 관리자 작업의 감사(예약 작업): `AuditRecorder.recordSystemAction`(관리자 없이 `system=true`)
