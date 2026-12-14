-- 두 글자 검색 색인(pg_bigm)을 나중에 켤 때 씁니다(INSTALL.md "두 글자 검색"). 서버에 pg_bigm을 설치한 뒤,
-- javaboard 저장소 폴더에서 슈퍼유저로 javaboard DB에 실행합니다:
--   sudo -u postgres psql -d <javaboard DB> -f scripts/search-bigram-indexes.sql
-- 글이 많으면 몇 분 걸리고 그동안 글쓰기가 기다립니다. 다시 실행해도 됩니다.
CREATE EXTENSION IF NOT EXISTS pg_bigm;
\ir ../src/main/resources/db/vendor/postgresql/V56__Search_bigram_indexes.sql
