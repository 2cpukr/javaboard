# 오래 안 온 회원 정리 (Idle members)

- 사용자 결정(2027-01-01): 오래 오지 않는 회원은 매일 새벽 4시 30분 작업 `IdleMemberCleanup`(`service/member/idle`, `javaboard.member.idle-cron`)이 탈퇴 처리하고 바로 완전 삭제합니다.
  - 글과 댓글을 하나도 쓰지 않은 회원: `member.idle_months`(기본 12개월). 쪽지나 추천만 한 회원도 여기에 듭니다. 지운 글과 댓글도 쓴 것으로 봅니다.
  - 글이나 댓글을 쓴 회원: `member.idle_months_writer`(기본 60개월).
  - 둘 다 0이면 안 함, 아니면 3~120개월(화면에서는 개월·년). 최고 관리자만 보고 바꿉니다.
- 온 것: 로그인, 로그인을 유지한 채 그날 처음 연 페이지, 앱의 로그인 갱신(`users.last_login_at`). 한 번도 로그인하지 않은 회원은 가입한 때부터 셉니다(`User.lastVisitAt`).
- 안내 메일은 30일 전에 한 번만 보냅니다(사용자 결정 "두 번 메일은 욕먹음"). 안내한 때는 V215 `users.idle_noticed_at`.
  - 회원마다 안내한 때부터 30일을 꼭 기다립니다. 기능을 처음 켜거나 기간을 줄여도 같습니다. 그 사이 오면 처음부터 다시 셉니다.
  - 메일을 보낼 수 없거나(메일 꺼짐, 주소 없음) 되돌아와도 30일 뒤 정리합니다(사용자 결정 "개인정보 보호를 위해서"). 이용약관 견본 제10조에 적혀 있습니다.
  - 안내한 지 60일이 지나도록 정리하지 않았으면(설정을 껐거나 서버가 꺼져 있었음) 다시 안내합니다.
  - 하루에 `member.idle_notice_daily`통까지(기본 50). 남은 회원은 다음 날.
  - 글은 메일 설정 화면의 "글 없는 회원 정리 메일"(`idle`)과 "글 쓴 회원 정리 메일"(`idle-writer`) 탭에서 고칩니다. 메일 요청 기록에는 종류 "정리 안내"로 남습니다.
- 정리하지 않는 회원: 관리자, 차단된 회원, 이미 탈퇴한 회원, 그리고 `IdleMemberKeeper` 빈이 남기라고 한 회원(사이트 저장소나 모듈이 더함. 남기는 동안에는 안내도 하지 않음).
- 정리(`MemberPurgeService.purgeIdle`): 회원 행을 잠그고 그 사이 왔는지 다시 확인합니다. 감사 로그는 `system=true, idle=true`. 글이 없는 회원은 닉네임도 풀리고, 글을 쓴 회원의 닉네임은 글과 함께 남습니다. 같은 아이디와 이메일로 바로 다시 가입할 수 있습니다. 한 명이 실패하면 나머지는 계속하고 다음 날 다시 합니다.
- 구성: `service/member/idle`(`IdleMemberCleanup`, `IdleMemberNotices`, `IdleMemberKeeper`), `repository/member/IdleMemberRepository`. 테스트 `IdleMemberTest`.
