-- 로고 관리(docs/features/04-site-logos.md): 기본 로고의 그림. 나올 기간인 로고가 없을 때 보이고, 이 줄이 없으면 사이트의 원래 로고.
ALTER TABLE site_logos ADD COLUMN is_own BOOLEAN DEFAULT FALSE NOT NULL;
