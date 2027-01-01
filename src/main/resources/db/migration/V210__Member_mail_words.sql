-- New words for the members' mails: sign-up verification, 본인 확인 code, username and password reset (사용자 결정
-- 2027-01-01). The initializer stored the old defaults on every site, so a site still on one moves to the new one; a
-- subject or text of the site's own stays.
UPDATE site_settings SET setting_value = '[{사이트이름}] 회원가입 이메일 인증 입니다'
WHERE setting_key = 'mail.verification_subject' AND setting_value = '[{사이트이름}] 이메일 인증';

UPDATE site_settings SET setting_value = '안녕하세요.

{사이트이름} 입니다.

회원가입 이메일 인증은 아래 링크를 클릭하면 됩니다.
링크는 {유효시간}시간 동안 한 번만 쓸 수 있습니다.

{인증링크}

가입하지 않았다면 이 메일을 무시하면 됩니다.'
WHERE setting_key = 'mail.verification_body' AND setting_value = '{사이트이름} 회원가입 이메일 인증입니다.

아래 링크를 열어 인증을 마치세요. 링크는 {유효시간}시간 동안 한 번만 쓸 수 있습니다.

{인증링크}

가입하지 않았다면 이 메일을 무시하세요.';

UPDATE site_settings SET setting_value = '[{사이트이름}] 본인 확인 코드 입니다'
WHERE setting_key = 'mail.reauth_subject' AND setting_value = '본인 확인 코드';

UPDATE site_settings SET setting_value = '안녕하세요.

{사이트이름} 입니다.

본인 확인 코드는 {확인코드} 입니다.
코드는 {유효분}분 동안 한 번만 쓸 수 있습니다.

요청하지 않았다면 다른 사람이 로그인했을 수 있으니 비밀번호를 바꿔 주세요.'
WHERE setting_key = 'mail.reauth_body' AND setting_value = '회원 정보를 바꾸거나 탈퇴하려면 아래 코드를 입력하세요. 코드는 {유효분}분 동안 한 번만 쓸 수 있습니다.

확인 코드: {확인코드}

직접 요청하지 않았다면 누군가 내 계정에 로그인했을 수 있습니다. 비밀번호를 정하거나 관리자에게 알리세요.';

UPDATE site_settings SET setting_value = '[{사이트이름}] 아이디 안내 입니다'
WHERE setting_key = 'mail.find_username_subject' AND setting_value = '아이디 안내';

UPDATE site_settings SET setting_value = '안녕하세요.

{사이트이름} 입니다.

요청하신 아이디는 {아이디} 입니다.
로그인: {로그인링크}

요청하지 않았다면 이 메일을 무시하면 됩니다.'
WHERE setting_key = 'mail.find_username_body' AND setting_value = '요청하신 아이디입니다.

아이디: {아이디}

로그인: {로그인링크}

직접 요청하지 않았다면 이 메일을 무시하세요.';

UPDATE site_settings SET setting_value = '[{사이트이름}] 비밀번호 재설정 입니다'
WHERE setting_key = 'mail.password_reset_subject' AND setting_value = '비밀번호 재설정';

UPDATE site_settings SET setting_value = '안녕하세요.

{사이트이름} 입니다.

비밀번호 재설정은 아래 링크를 클릭하면 됩니다.
링크는 {유효시간}시간 동안 한 번만 쓸 수 있습니다.

{재설정링크}

요청하지 않았다면 이 메일을 무시하면 됩니다. 비밀번호는 바뀌지 않습니다.'
WHERE setting_key = 'mail.password_reset_body' AND setting_value = '아래 링크에서 새 비밀번호를 정하세요. 링크는 {유효시간}시간 동안 한 번만 쓸 수 있습니다.

{재설정링크}

직접 요청하지 않았다면 이 메일을 무시하세요. 비밀번호는 바뀌지 않습니다.';
