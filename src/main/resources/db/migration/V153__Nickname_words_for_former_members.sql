-- 닉네임 금지어의 기본 목록에 "탈퇴한 회원", "차단한 회원", "삭제된 회원"을 더함(사용자 결정 2026-12-26: 사이트가 이름 대신 보이는 말).
-- 기본 목록 그대로인 사이트만 바꾸고, 관리자가 고친 목록은 그대로 둠.
UPDATE site_settings SET setting_value = 'admin
administrator
webmaster
sysop
관리자
운영자
운영진
운영팀
탈퇴한 회원
차단한 회원
삭제된 회원'
WHERE setting_key = 'word_filter.nickname' AND setting_value = 'admin
administrator
webmaster
sysop
관리자
운영자
운영진
운영팀';
