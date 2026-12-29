# 계정과 가입 (Sign-up)

- `users`가 계정 상태(`status`: `ACTIVE` 정상, `BLOCKED` 관리자 차단·로그인 불가, `WITHDRAWN` 탈퇴), 탈퇴 일시, 로그인 실패·잠금, OTP 칸을 가집니다.
  - 프로필·이메일 인증·동의·SNS 연동은 `user_profiles`, `email_verifications`, `user_consents`, `user_oauth_accounts`로 나뉩니다.
  - SNS 연동의 이메일 사본(`user_oauth_accounts.provider_email`)은 연결 화면에 어느 계정인지 보이는 데만 쓰여 가려서 저장합니다(`Masked.email`, `ab****@gmail.com`; 설계 검토 04 S02).
  - 메일은 회원 이메일(`user_profiles.email`)로 보냅니다.
  - 일회용 링크(`email_verifications`)는 만료 하루 뒤 매일 04:50 지우고(`EmailTokenCleanup`, `javaboard.member.email-token-cleanup-cron`; S04), 링크·코드 메일은 만료 시각과 함께 대기열에 넣어 기다리는 동안 만료되면 보내지 않습니다(`MailService.send(..., expiresAt)`; S03).
- `/register`: 아이디·비밀번호(확인 포함)·닉네임·이메일 필수. 아이디·이메일은 소문자로, 비밀번호는 BCrypt. 비밀번호 규칙은 공백 없이 8~72자, 영문·숫자·특수문자 각 1자 이상(관리자·회원 공통). 아이디·비밀번호·닉네임·이메일이 규칙에 안 맞거나 비밀번호 확인이 다르면 칸에서 나갈 때 바로 알립니다(`site-ui/box-check.js`, 내 정보·비밀번호 재설정·SNS 가입도 같음; 이미 쓰는 값인지는 보낼 때 서버만 봄). 가입하면 `ACTIVE`이고 로그인 화면으로 갑니다.
- 중복: 아이디·이메일·닉네임은 탈퇴 회원 것도 다시 못 씁니다. 아이디나 이메일이 쓰이고 있으면 어느 쪽인지 밝히지 않고 폼 위에 "이미 등록된 회원 정보(아이디 또는 이메일)가 포함되어 있거나, 입력 정보가 유효하지 않습니다."(409, `AccountService.requireNewSignup`, `SIGNUP_TAKEN`; 둘 다 찾아보고 비밀번호도 해시한 뒤 거부해 응답 시간이 가입과 같음). 닉네임은 글에 공개되므로 닉네임 칸에 "이미 사용 중인 닉네임", 아이디와 같은 닉네임도 닉네임 칸에서 막습니다. 같은 아이디·이메일·닉네임으로 동시에 가입하면 하나만 되고 나머지는 같은 폼 위 안내(`SIGNUP_TAKEN`)를 받습니다(`AccountService.create`가 바로 저장해 고유 제약 충돌을 바꿈, 앱 가입 API도 같은 문구의 409). 관리자의 회원 등록과 정보 수정은 칸별로 안내합니다.
- 없는 이메일 도메인(`MemberEmailCheck`, 웹·앱 공통): 회원이 직접 쓴 이메일의 `@` 뒤가 메일을 받지 않는 도메인이면 이메일 칸에 "메일을 받을 수 없는 주소입니다. 이메일 주소를 다시 확인하세요."(400 `email`). 가입, SNS 가입, 내 정보의 이메일 변경에서 봅니다.
  - DNS에 도메인만 묻습니다(`MailDomainLookup`): 메일 서버(MX)나, 없으면 주소(A·AAAA)가 있으면 통과. 없는 도메인, 둘 다 없는 도메인, 메일을 안 받는다고 알린 도메인(MX `.`)은 거부. DNS가 오류이거나 1초 안에 답하지 않으면(이름 서버마다) 통과시키고 도메인 없이 경고 로그만 남깁니다.
  - 실제로 있는 다른 도메인으로 잘못 쓴 것과 `@` 앞이 틀린 것은 못 거릅니다. SNS가 확인한 이메일, 바꾸지 않은 이메일, 관리자의 회원 관리는 묻지 않습니다.
  - DNS를 기다리는 동안 DB 연결을 잡지 않게 컨트롤러가 서비스(트랜잭션)보다 먼저 부릅니다. 바깥 도메인을 모르는 폐쇄망은 `JAVABOARD_EMAIL_DOMAIN_CHECK=false`. 테스트는 꺼 두고(`WebIntegrationTest`) `support/FakeDns`로 확인합니다.
- 제출 제한: 같은 IP의 가입 제출은 설정 `member.signup_limits`(그룹 회원, 한 줄에 "기간 개수" `RateRule`, 기본 `1분 3`·`1시간 10`, 비우면 없음, `security/SignupLimit`)까지. 틀린 제출도 세고 서버 메모리에 서버마다 셉니다. 테스트는 제한 없이 시작합니다(`javaboard.member.default-signup-limits=false`).
- 관리자가 가입을 막아 둔 동안 `/register`는 안내만 보입니다([이용 제한](01-site-restrictions.md)).
- 가입 회원그룹: 관리자가 코드 `INDIVIDUAL` 그룹을 만들어 두고 활성일 때만 넣습니다. 없거나 비활성이면 그룹 없이 가입(가입이 그룹을 만들지 않음).
- 감사: `MEMBER_REGISTER`(비밀번호는 남기지 않음).
