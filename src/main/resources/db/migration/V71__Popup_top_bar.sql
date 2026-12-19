-- 팝업 여는 방식에 "사이트 맨 위 띠"(TOP_BAR)를 더합니다: 화면 맨 위에 가로 가득 들어와 본문을 아래로 밀어내는 띠.
-- 크기·위치 칸은 그대로 두고 띠에서는 쓰지 않습니다.
ALTER TABLE popups DROP CONSTRAINT ck_popups_type;
ALTER TABLE popups ADD CONSTRAINT ck_popups_type CHECK (popup_type IN ('WINDOW', 'LAYER', 'TOP_BAR'));
