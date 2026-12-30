# 기간마다 바뀌는 로고 (Site logos)

- V195 `site_logos`, `domain|repository|dto|service|controller/admin/logo`. 관리자 "로고 관리"(`/admin/site-logos`, 메뉴 `site-logos`, 그룹 "사이트"), API `/api/admin/site-logos`.
- 사용자 결정(2026-12-30): 로고를 여러 개 올려 두고 기간을 정함. 기간이 되면 저절로 바뀌고 끝나면 사이트의 원래 로고로 돌아옴. 목록은 배너·팝업과 같은 표.
- 로고마다: 이름(관리자만 봄), 그림, 기간(배너와 같은 칸, `common-ui/period.js`), 사이트에 보이기(`active`, 목록의 스위치). 복사는 이름과 그림만 가져오고 날짜는 비움(같은 그림 파일을 함께 씀).
- 겹치면 나중에 시작한 로고(시작이 없으면 가장 먼저, 같으면 새 것)가 보임. 가려진 것은 목록에 "다른 로고에 가려짐". 목록의 마지막 줄은 늘 사이트의 원래 로고.
- 그림: PNG·JPEG·GIF·WebP만(내용으로 확인, SVG는 스크립트를 담을 수 있어 안 받음), 900×168 안으로 줄여 PNG로 다시 그림(작은 그림은 키우지 않음, 움직이는 그림은 첫 장면). 사이트 아이콘과 같은 `SiteIconStore`(`/site-icons/<이름>`, 배너 이미지 폴더)에 두고, 여러 로고가 한 파일을 쓸 수 있어 지울 때 바로 지우지 않음: 어느 로고도 안 쓰는 그림은 밤 청소가 지움(`LogoPicturesInUse`).
- 보이기: `SiteLogos`(빈 `siteLogos`)의 `url()`을 `fragments/header`가 씀(없으면 `null` → 사이트의 원래 로고). 켜 둔 로고를 `javaboard.site.logo.cache-ttl`(30초) 기억하고, 바꾸면 바로 비움(`SiteLogosChangedEvent`). 시작과 끝은 화면을 열 때마다 봄. 그림 파일이 없는 로고는 없는 것으로 침. 관리자 화면 로고와 앱은 그대로.
- 사이트 저장소 설정 `javaboard.site.logo`: `own`(목록의 "기본 로고" 그림 주소, 비면 사이트 이름), `height`·`phone-height`(머리글에 그리는 높이, 등록 창의 미리보기에 씀).
- 감사 `SITE_LOGO_CREATE`/`UPDATE`/`DELETE`(켜고 끄면 상세 `active=`), 같은 트랜잭션.
