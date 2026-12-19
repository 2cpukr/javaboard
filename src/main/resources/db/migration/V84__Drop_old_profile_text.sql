-- V1의 옛 자기소개 칸(user_profiles.profile)을 지웁니다. 자기소개는 V60부터 member_bios.content에 있고, 이 칸은 아무 곳에서도
-- 쓰지 않았습니다(사용자 결정, 2026-12-19).
ALTER TABLE user_profiles DROP COLUMN profile;
