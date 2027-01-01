# 아이디·비밀번호 찾기 (Account recovery)

- 새 테이블 없음: `email_verifications` 행(목적 `FIND_USERNAME`/`PASSWORD_RESET`). `service/member/recovery`, `AccountRecoveryController`, 템플릿 `find-id.html`, `find-password.html`, `reset-password.html`, `fragments/recovery`(두 탭과 로그인·회원가입 링크). 모양은 로그인 화면과 같습니다(칸 이름이 상자 안, `.sign-in-boxes`, 사용자 결정 2027-01-01).
- 메일(SMTP, [메일 설정](02-mail-settings.md))이 준비되면 열립니다(`AccountRecoveryService.available`). 메일은 인증된 이메일로만 가므로(`recoversWith`), **가입 이메일 인증**(`member.email_verification`)을 끈 사이트에서는 SNS가 확인한 이메일(아래 SNS 가입)이나 전에 인증한 이메일만 찾기에 쓰입니다(사용자 결정 2026-12-21, SNS를 탈퇴한 회원이 되찾을 수 있게). 그 전에는 화면이 404이고 사이드바에 "아이디·비밀번호 찾기 (준비 중)". 열리면 사이드바와 로그인 화면이 `/find-id`를 링크합니다.
- 찾기 메일은 **인증한 이메일**(`user_profiles.email_verified`)로만 보내고, 재설정 링크도 쓸 때 그 주소가 아직 프로필 주소이고 인증 상태인지 다시 봅니다(`AccountRecoveryService.recoversWith`). 잘못 쓴 주소·남의 주소로 계정을 가져가지 못하게 하려는 것입니다. 미인증이면 화면은 똑같이 "보냈다"이고 메일만 안 갑니다.
- `/find-id`(이메일)는 아이디를, `/find-password`(같은 계정의 아이디+이메일)는 재설정 링크를 그 이메일로 보냅니다. 활동 중인 회원에게만(관리자·차단·탈퇴 제외), 화면은 무엇을 넣어도 "보냈다"이고 메일은 백그라운드로 보내 응답 시간도 같습니다. 계정마다 종류별로 기본 1분에 한 통, 하루 10통(`MemberMailSettings`; 넘어도 화면은 같음. 남이 대신 눌러도 본인이 받을 여유를 둔 값).
- 링크 `/reset-password?token=`(무작위 32바이트, SHA-256만 저장, `Referrer-Policy: no-referrer`, `noindex`): 기본 1시간(`mail.password_reset_hours`) 동안 한 번, 가장 최근 것만, 그 계정이 아직 같은 이메일의 회원일 때만.
- 새 비밀번호(`PasswordResetService`)를 정하면 다른 세션이 끊기고, 틀린 비밀번호로 막힌 로그인이 모든 IP에서 풀려 새 비밀번호로 바로 로그인되며(`LoginAttemptLimiter.forget`), `MEMBER_PASSWORD_RESET`을 기록하고 `/login?reset`으로 갑니다. Turnstile 위치 `FIND_ACCOUNT`가 두 화면을 확인합니다.
