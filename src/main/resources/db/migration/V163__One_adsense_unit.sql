-- 회원이 마이페이지에서 고른 "구글 광고 한 화면에 하나만 보기"(사용자 결정 2026-12-27, 처음에는 꺼짐 = 모두 보임).
ALTER TABLE user_profiles ADD COLUMN one_adsense BOOLEAN DEFAULT FALSE NOT NULL;
