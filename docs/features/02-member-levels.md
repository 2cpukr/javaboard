# 회원 레벨 (Member levels)

- V32 `member_levels`, `users.member_level`; `domain/member/MemberLevel`, `service/member/level`, 관리자 `/admin/member-levels`(메뉴 `member-levels` "회원 레벨", 그룹 회원).
- 레벨은 1부터 최고 레벨까지(기본 10, 2~100; 표가 비어 있으면 `MemberLevelInitializer`가 1 "비회원", 나머지 "레벨 n"으로 채움). 레벨 1 = 비회원, 새 회원(가입·SNS·관리자 등록)은 레벨 2(엔티티 기본값, 설정 없음), 관리자 계정은 항상 최고 레벨로 보입니다(사이트 ACL에서는 회원으로 보지 않음). 다른 회원의 레벨은 관리자가 정합니다.
- 레벨 1 회원은 로그인은 되지만 비회원과 같습니다: `MemberAclService.subjectsOf`가 회원 id를 넘기지 않아 레벨 2+·개인·그룹 규칙이 적용되지 않고, `MemberLevelGuard.requireMember`(403 "이용이 제한된 회원입니다.")가 쪽지(`PostingLimits.requireMessageWaited`), 추천, 투표, 신고를 막습니다.
  - 쪽지는 접근 자체를 막습니다(사용자 결정 2026-12-20): `MessageAuthorizationManager`가 레벨 1 회원(`CheckedAccount` 레벨)을 쪽지 쓰는 사람으로 보지 않아 사이드바 쪽지 버튼·안 읽은 수·이름 메뉴 "쪽지 보내기"가 빠지고, `MessageLevelInterceptor`가 `/messages/**`와 앱 `/api/v1/messages/**`(차단 목록 `/api/v1/messages/blocks` 제외)를 403 "이용이 제한된 회원입니다."로 막으며(쪽지 팝업은 `MessageErrorAdvice`가 탭 없이 그 문구만), 받는 쪽지는 저장되지만 알림·푸시를 보내지 않습니다(`NotificationEventListener`).
  - 레벨이 2 이상이 되면 그동안 받은 쪽지가 보입니다.
  - 글·댓글 작성 제한(새 회원 기간 등)은 레벨과 무관하고, 레벨별 작성 제한은 없습니다.
  - 회원그룹도 레벨과 무관합니다.
- 표시: `MemberLevels`(빈 `memberLevels`, `javaboard.member.settings-cache-ttl` 캐시, `MemberLevelsChangedEvent`로 비움)가 레벨, 최고 레벨, 닉네임 옆 표시(`fragments/level :: mark(level)`: 아이콘, 없으면 이름)를 줍니다. 게시판 목록, 홈 최근 글, 글 보기, 댓글, 사이드바 카드, 관리자 회원 목록에 보이고 설정 `member.show_level`(그룹 회원, 기본 켬)로 끕니다. `MemberDisplayNames.authors`가 닉네임 조회에서 이름과 레벨을 함께 돌려줍니다.
- 관리자 화면: 이름(1~30자)과 아이콘(`POST /api/admin/member-levels/icons`, `LevelIconStore` = `service/storage/PublicImageStore`: 내용으로 PNG·JPEG·GIF·WebP 확인, SVG 불가, `javaboard.member-level.max-icon-size` 200KB 이하, 폴더 `javaboard.member-level.icon-dir`/`JAVABOARD_LEVEL_ICON_DIR`, `/level-icons/{name}`에서 누구나 1년 캐시, `UserAgentFilter`가 세지 않음), `PUT /{level}`, 최고 레벨(`PUT /highest`). 최고 레벨을 낮출 때는 없어지는 레벨을 쓰는 곳마다 옮길 레벨을 고르게 하고 같은 트랜잭션에서 모두 옮깁니다(사용자 결정 2026-12-24: 하나씩 고름, `GET /highest/{n}/uses` → `PUT /highest`의 `moves`, `MemberLevelMoves`). `MemberLevelUsage` 빈들: 탈퇴 포함 회원 `MembersAtLevels`(레벨마다), LEVEL 권한 규칙 `AclLevelUsage`(대상·레벨마다, 옮긴 곳에 같은 규칙이 있으면 합치고 DENY가 남음), 예약된 발송 `MailingLevelUsage`(보내는 중이면 409로 기다리게 함), 최저 레벨 설정 `LevelSettingUsage`(`BlockLevelUsage`, `GiftLevelUsage`). 고르지 않은 곳이 있으면 409, 그 곳의 메뉴를 고칠 권한이 없으면 403. 높이면 "레벨 n"을 더합니다.
- 회원 관리: 레벨 표시, `?level=` 필터, 정보 대화상자에서 한 명의 레벨(`PATCH /api/admin/members/{id}/level`, 1..최고, 관리자·탈퇴 회원 불가), "레벨 n 이상인 회원을 m으로" 일괄 변경(`POST /api/admin/members/levels`, `MemberLevelChangeService`; 창의 두 레벨은 비어 있고 둘 다 골라야 보냄, 사용자 결정 2026-12-24).
- 감사 `LEVEL_HIGHEST_UPDATE`, `LEVEL_UPDATE`, `MEMBER_LEVEL_UPDATE`(from/to), `MEMBER_LEVEL_BULK_UPDATE`(from/to/count).
- 아직 없음: 조건에 따른 자동 레벨 변경.
