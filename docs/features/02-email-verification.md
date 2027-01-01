# 가입 이메일 인증 (Email verification)

- `service/member/verification`, 새 테이블 없음: `email_verifications` 행, 목적 `SIGNUP`(레벨 2로 올림) 또는 `EMAIL`(인증만).
- 설정 `member.email_verification`(기본 끔, 켜려면 메일 필요), 링크 유효 `member.email_verification_hours`(1~168, 기본 24), 메일 양식 `mail.verification_subject`/`mail.verification_body`(일반 텍스트, 자리 표시는 {사이트이름}, {인증링크}(필수), {유효시간}만, 처음 글은 사용자가 정한 말투(2027-01-01, V210); 회원이 입력한 것은 메일에 넣지 않아 가입으로 스팸을 보낼 수 없음).
- 켜져 있고 메일이 되면: 새 회원(폼·SNS, `MemberRegisteredEvent`)은 레벨 2에서 1로 내려가 가입 인증을 기다리고(`users.signup_pending`, V114) `SIGNUP` 링크를 받습니다(SNS가 확인한 이메일로 SNS 가입해 이미 인증된 회원은 빼고). 내 정보에서 이메일을 바꾼 회원(`MemberEmailChangedEvent`)도 레벨 2면 1로 내려가 새 이메일의 인증을 기다리고(`users.email_change_pending`, V117) `SIGNUP` 링크를 받으며, 다른 레벨이면 인증만 하는 `EMAIL` 링크를 받습니다(관리자가 레벨 1로 둔 회원은 스스로 올릴 수 없음). 링크의 종류는 보낼 때 회원의 두 칸(`User.isLevelWaitingForEmail`)으로 정하므로, 잘못 적은 이메일을 인증 전에 몇 번 고쳐도, 오래된 링크 기록이 지워진 뒤에 다시 보내도 `SIGNUP` 링크를 받습니다. 두 칸은 인증하거나 관리자가 레벨을 바꾸면 꺼집니다. 가입 뒤 `/login?registered&verify`가 메일을 열라고 안내합니다.
- `GET /verify-email?token=`(누구나, `noindex`, `no-referrer`)은 "인증하기" 버튼만 보여 주고, `POST /verify-email`이 인증합니다(`user_profiles.email_verified`/`email_verified_at`, `SIGNUP` 링크의 레벨 1 회원을 2로, `MEMBER_EMAIL_VERIFY`, 올렸으면 `level=2`). 메일 검사기가 링크를 열어도 인증되지 않습니다.
  - 화면은 첫 화면 상자와 같은 모양의 상자 하나(사용자 결정 2027-01-01, 휴대폰에서는 다른 화면처럼 테두리 없음): 그림, 결과, 다음에 할 버튼 하나. 마친 뒤에는 로그인한 회원이면 "홈으로", 아니면 "로그인하기", 쓸 수 없는 링크면 "내 정보로 가기".
- 링크: 무작위 32바이트, SHA-256 저장, 한 번, 가장 최근 것만, 이메일이 아직 그 회원 것이고 활동 중일 때만.
- 마이페이지 첫 화면과 내 정보에 "이메일 인증 전입니다."와 "인증 메일 다시 보내기"(`POST /my/email-verification`, 기본 1분에 한 번, 회원마다 하루 5통(`MemberMailSettings`) — 새 이메일의 메일은 바로 가지만 셈).
  - 내 정보에서 이메일을 바꾸면 새 주소로 메일이 나갔을 때만 "새 주소로 인증 메일을 보냈습니다."(`?verificationSent=new`), 하루 통수를 다 썼으면 저장하고 `DAILY`를 그 자리에 보입니다(`EmailVerificationService.mailedTo`).
  - 너무 빨리 다시 누르면 "방금 인증 메일을 보냈습니다. 43초 뒤에 다시 보낼 수 있습니다."를 잠깐 알립니다(`waitMessage`, 1분부터는 분으로 올림). 앱도 같은 글을 받습니다(429의 `detail`). 남은 이유(`DAILY`, `NOT_NEEDED`)는 화면에 남습니다. 모두 플래시라 새로 고치면 사라집니다.
- 인증 메일이 되돌아오면(`MemberMailBounces`, V208 `user_profiles.email_bounce`·`email_bounced_at`, [메일 설정](02-mail-settings.md) "되돌아온 메일"): 그 안내 자리에 이유를 보여 줍니다(없는 주소, 메일함 가득 참, 받지 못하는 주소). 한 번도 인증한 적 없이 가입 인증을 기다리는 회원은 그 자리에서 비밀번호 없이 주소를 고치고 인증 메일을 받습니다(`POST /my/email-verification/address`, 하루 통수에 셈). 다른 회원은 내 정보에서 비밀번호를 넣고 바꿉니다. 메일함이 가득 찼으면 다시 보내기만. 처음 알게 된 이유는 알림(`MAIL_BOUNCED`)으로도 알립니다.
  - 관리자 회원 목록에는 "메일 되돌아옴: 이유"와 때가 보입니다(인증한 회원도). 이메일을 바꾸거나 인증하거나 다시 보내면 지웁니다(`UserProfile.forgetEmailBounce`). 아이디·비밀번호 찾기 화면은 되돌아왔다는 것을 말하지 않습니다.
- 인증 안 한 가입 취소(`service/member/UnverifiedMemberCleanup`, 설정 `member.unverified_purge_days` 기본 30, 0 = 안 함, 사용자 결정 2026-12-20): 인증이 켜져 있고 메일이 될 때(`EmailVerificationService.active`)만, 매일 04:25(`javaboard.member.unverified-purge-cron`) 가입하고 그 날 수가 지나도록 가입 인증을 기다리는 회원 — 활성, `signup_pending`, 레벨 1, 이메일 있음, `email_verified_at` 없음, 관리자 계정 아님(`UserRepository.findUnverifiedSince`) — 을 100명씩 따로 트랜잭션으로 완전 삭제합니다(`MemberPurgeService.cancelUnverified`: 탈퇴 처리 뒤 완전 삭제와 같고 닉네임도 가명으로 바꿔 다른 사람이 쓸 수 있음, 감사 `MEMBER_PURGE` `unverified=true`).
  - 이런 회원은 닉네임도 가명으로 바꿔 풀어 줍니다(탈퇴 회원은 닉네임을 남김).
  - `signup_pending`은 인증이 켜진 채 가입해 레벨 1로 시작할 때만 켜지고, 인증하거나(관리자의 "인증됨" 포함) 관리자가 레벨을 바꾸면(한꺼번에 바꾸기 포함) 꺼집니다. 그래서 인증을 켜기 전에 가입한 회원과 옮겨 온 회원은 나중에 이메일을 바꾸거나 레벨 1로 내려가도 취소되지 않습니다.
  - `email_verified_at`은 마지막으로 인증한 시각이라 이메일을 바꿔도 지우지 않으므로(`AccountService.changeEmail`), 한 번이라도 인증한 회원은 이메일을 바꾸고 인증하지 않아도 취소되지 않습니다.
  - 마이페이지 인증 안내에 "YYYY-MM-DD까지 인증하지 않으면 가입이 취소됩니다."(`MyInfoPage.summary`, 모델 `signupCancelDate`, 서비스 시간대 날짜).
