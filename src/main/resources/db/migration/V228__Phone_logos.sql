-- 로고 관리(docs/features/04-site-logos.md): 휴대폰 화면에 따로 보일 그림. 없으면 image_file이 휴대폰에서도 보인다.
ALTER TABLE site_logos ADD COLUMN phone_image_file VARCHAR(64);
