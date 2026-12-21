# 옮겨 온 비밀번호 (Migrated passwords)

- 다른 게시판(예: 그누보드)에서 회원을 옮길 때 옛 비밀번호로 로그인되게 하는 자리입니다. 변환기는 옛 해시를 그대로 저장하지 않고 `{종류}` + bcrypt(옛 해시)로 감싸 `users.password_hash`에 넣습니다(`MigratedPasswordEncoder.migrated(종류, 옛 해시)`; DB가 새어도 옛 해시가 드러나지 않음). bcrypt 해시(`$2a$`·`$2y$`, 그누보드4·5의 bcrypt 포함)는 감싸지 않고 그대로 넣으면 됩니다.
- 로그인(웹 폼·앱 모두 `DaoAuthenticationProvider`)은 종류의 `MigratedPasswordHash` 빈으로 입력한 비밀번호의 옛 해시를 만들어 확인하고, 맞으면 그 자리에서 보통 bcrypt로 바꿔 저장합니다(`upgradeEncoding` → `MigratedPasswordUpgrade`, `UserRepository.updatePasswordHash`; 같은 비밀번호라 `updated_at`은 그대로). 비밀번호를 바꾸면 늘 보통 bcrypt. 모르는 종류는 맞지 않습니다.
- 코어 종류: `mysql`(MySQL 4.1+ `PASSWORD()`, `*`+40자, `MysqlPasswordHash`), `mysql-old`(`OLD_PASSWORD()`, 16자, `MysqlOldPasswordHash`). 옛 사이트 DB 연결의 문자셋(옛 한국 사이트는 `EUC-KR`)을 `javaboard.password.migrated-charset`(기본 UTF-8)에 둡니다(한글 비밀번호의 바이트가 달라짐). 사이트 저장소는 `MigratedPasswordHash` 빈을 더해 다른 종류를 붙입니다(DEVELOPMENT "7").
