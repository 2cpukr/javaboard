-- 회원이 게시판 이름 옆의 별로 고른 "내 게시판"(사용자 결정 2026-12-30): 게시판 번호를 넣은 순서대로 쉼표로(10개까지), 없으면 NULL.
-- 화면마다 이미 읽는 회원 줄에 함께 두어 조회가 늘지 않게 한다.
ALTER TABLE user_profiles ADD COLUMN my_boards VARCHAR(255);
-- 넓은 화면에서 내 게시판을 보일 모양: TOP(메뉴 맨 위)·FOLD(모은 것만 펼치기)·ROW(위쪽 한 줄), NULL이면 TOP.
ALTER TABLE user_profiles ADD COLUMN my_boards_shape VARCHAR(10);
