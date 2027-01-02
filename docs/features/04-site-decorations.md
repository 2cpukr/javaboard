# 명절 장식 (Site decorations)

- V230 `site_decorations`, `domain|repository|dto|service|controller/admin/decoration`. 관리자 "명절 장식"(`/admin/site-decorations`, 메뉴 `site-decorations`, 그룹 "사이트"), API `/api/admin/site-decorations`.
- 사용자 결정(2027-01-02): 첫 화면이 사이트마다 달라도 모든 사이트에 걸리게 함. 맨 위 그림과 본문 양옆 그림을 다 두고 하나나 둘 다 고름. 맨 위 그림도 화면을 밀지 않고 겹침.
- 장식마다: 이름(관리자만 봄), 맨 위 그림(PC, 휴대폰), 본문 왼쪽·오른쪽 그림과 그 자리, 기간, 사이트에 보이기(`active`, 목록의 스위치). 맨 위나 양옆 가운데 한 곳은 그림이 있어야 하고, 휴대폰 그림은 PC 그림이 있을 때만. 복사는 이름과 그림만.
- 겹치면 나중에 시작한 장식 하나만 보임(로고와 같은 규칙, 공통 `domain/common/ShownForPeriod`). 가려진 것은 "다른 장식에 가려짐".
- 그리는 곳: `fragments/restriction :: bar`가 `fragments/decoration :: pictures`를 부름. 모든 레이아웃과 사이트 저장소의 첫 화면이 이미 부르는 자리라 사이트 저장소를 고칠 필요가 없음. 로그인·가입·오류 화면도 같음.
- 맨 위: `site-ui/decoration.js`가 `#site-header` 안으로 옮겨 머리글 바탕과 로고·메뉴 사이에 놓음. PC는 가로 1920px(더 넓으면 화면 너비)로 가운데 맞추고 위에서 15rem까지, 639px 이하는 휴대폰 그림을 화면 너비로 7.5rem까지(휴대폰 그림이 없으면 PC 그림의 가운데). `#site-top`을 숨기는 휴대폰의 글 화면에는 나오지 않음.
- 본문 양옆: 1120px 이상에서만. 머리글 아래부터 높이 없는 줄에 매달아 본문을 밀지 않음. 본문 옆의 빈 자리는 `--site-width`(기본 72rem)로 셈. 휴대폰(`@phoneRequest.phone()`)에는 보내지 않음.
- 양옆 그림의 자리(사용자 결정 2027-01-02, 좁은 창에서는 본문을 좀 가려도 되고 팝업처럼 위치를 정하게): `left_down`·`right_down` 머리글에서 아래로 0~2000px, `left_across`·`right_across` 본문 가장자리에서 바깥으로 -2000~2000px(음수면 본문에 걸침). 팝업처럼 화면 가운데에서 재지 않는 것은 창이 좁아져도 본문에 같은 만큼 걸치게 하려는 것. 비우면 빈 자리의 가운데이고, 모자라면 작아지며 본문에 2.5rem까지 걸침. `site-ui/decoration.js`가 CSSOM으로 놓음(style 속성 없음).
- 등록 창의 미리보기(사용자 요청 2027-01-02, `site-decorations-ui/decoration-preview.js`): 배너·팝업과 같은 `common-ui/site-page.js`로 진짜 첫 화면·게시판 목록·글 보기를 받아 PC(1280)·넓은 PC(1920)·휴대폰(390)으로 보임. PC에서 양옆 그림을 끌면 자리 칸이 채워지고 "자리 저절로"는 비움. 저장하지 않음. 놓는 계산은 사이트와 같은 `window.siteDecoration`.
- 둘 다 누르는 것을 막지 않고(`pointer-events: none`) 화면 낭독기와 인쇄에는 없음.
- 그림: 로고와 같은 `SiteIconStore`(PNG·JPEG·GIF·WebP를 다시 그려 PNG로, 작은 그림은 키우지 않음), 크기는 `DecorationPlace`(맨 위 2880×480, 휴대폰 1170×360, 양옆 400×1200 안). 안 쓰는 그림은 밤 청소가 지움(`DecorationPicturesInUse`).
- 보이기: `SiteDecorations`(빈 `siteDecorations`)의 `now()`. 켜 둔 장식을 `javaboard.site.decoration.cache-ttl`(30초) 기억하고 바꾸면 바로 비움(`SiteDecorationsChangedEvent`). 앱과 관리자 화면에는 나오지 않음.
- 감사 `SITE_DECORATION_CREATE`/`UPDATE`/`DELETE`(켜고 끄면 상세 `active=`), 같은 트랜잭션.
