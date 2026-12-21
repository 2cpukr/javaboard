# 계정과 가입 (Sign-up)

- `users`가 계정 상태(`status`: `ACTIVE` 정상, `BLOCKED` 관리자 차단·로그인 불가, `WITHDRAWN` 탈퇴), 탈퇴 일시, 로그인 실패·잠금, OTP 칸을 가집니다.
  - 프로필·이메일 인증·동의·SNS 연동은 `user_profiles`, `email_verifications`, `user_consents`, `user_oauth_accounts`로 나뉩니다.
  - SNS 연동의 이메일 사본(`user_oauth_accounts.provider_email`)은 연결 화면에 어느 계정인지 보이는 데만 쓰여 가려서 저장합니다(`Masked.email`, `ab****@gmail.com`; 설계 검토 04 S02).
  - 메일은 회원 이메일(`user_profiles.email`)로 보냅니다.
  - 일회용 링크(`email_verifications`)는 만료 하루 뒤 매일 04:50 지우고(`EmailTokenCleanup`, `javaboard.member.email-token-cleanup-cron`; S04), 링크·코드 메일은 만료 시각과 함께 대기열에 넣어 기다리는 동안 만료되면 보내지 않습니다(`MailService.send(..., expiresAt)`; S03).
- `/register`: 아이디·비밀번호(확인 포함)·닉네임·이메일 필수. 아이디·이메일은 소문자로, 비밀번호는 BCrypt. 비밀번호 규칙은 공백 없이 8~72자, 영문·숫자·특수문자 각 1자 이상(관리자·회원 공통). 가입하면 `ACTIVE`이고 로그인 화면으로 갑니다.
- 중복: 아이디·이메일·닉네임은 탈퇴 회원 것도 다시 못 씁니다. 아이디나 이메일이 쓰이고 있으면 어느 쪽인지 밝히지 않고 폼 위에 "이미 등록된 회원 정보(아이디 또는 이메일)가 포함되어 있거나, 입력 정보가 유효하지 않습니다."(409, `AccountService.requireNewSignup`, `SIGNUP_TAKEN`; 둘 다 찾아보고 비밀번호도 해시한 뒤 거부해 응답 시간이 가입과 같음). 닉네임은 글에 공개되므로 닉네임 칸에 "이미 사용 중인 닉네임". 같은 아이디·이메일·닉네임으로 동시에 가입하면 하나만 되고 나머지는 같은 폼 위 안내(`SIGNUP_TAKEN`)를 받습니다(`AccountService.create`가 바로 저장해 고유 제약 충돌을 바꿈, 앱 가입 API도 같은 문구의 409). 관리자의 회원 등록과 정보 수정은 칸별로 안내합니다.
- 제출 제한: 같은 IP의 가입 제출은 설정 `member.signup_limits`(그룹 회원, 한 줄에 "기간 개수" `RateRule`, 기본 `1분 3`·`1시간 10`, 비우면 없음, `security/SignupLimit`)까지. 틀린 제출도 세고 서버 메모리에 서버마다 셉니다. 테스트는 제한 없이 시작합니다(`javaboard.member.default-signup-limits=false`).
- 가입 회원그룹: 관리자가 코드 `INDIVIDUAL` 그룹을 만들어 두고 활성일 때만 넣습니다. 없거나 비활성이면 그룹 없이 가입(가입이 그룹을 만들지 않음).
- 감사: `MEMBER_REGISTER`(비밀번호는 남기지 않음).
