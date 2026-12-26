-- 관리자가 닉네임 아이콘을 못 쓰게 막은 회원(사용자 결정 2026-12-27: 아이콘으로 다른 회원인 척하는 등 문제를 일으킨 회원).
ALTER TABLE user_profiles ADD COLUMN icon_banned BOOLEAN DEFAULT FALSE NOT NULL;
