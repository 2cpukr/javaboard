# 구글 애널리틱스 화면 (Google Analytics)

관리자 `/admin/google-analytics`(메뉴 `google-analytics`, 통계 그룹의 방문자 통계 다음, 사용자 결정 2026-12-31 A안 "통계에 따로 한 화면"). 사이트에 측정 코드를 넣는 쪽은 `analytics.script`(FAQ "구글 애널리틱스는 어느 화면에 들어가나요?")이고, 여기는 쌓인 숫자를 읽어 오는 쪽입니다.

- 코드는 `service/analytics/google`: `GoogleAnalyticsApi`(Data API v1beta `batchRunReports` 호출과 거절을 쉬운 말로), `GoogleAnalyticsReader`(보고서 → 화면 값), `GoogleAnalyticsNames`(기기·지역·들어온 곳의 한국어 이름), `GoogleAnalyticsScreen`(기간, 기억, 연결). 토큰은 공통 `service/google/GoogleServiceAccount`.
- 연결에 필요한 것 셋: 측정 ID(`analytics.script`), 키 파일(`JAVABOARD_GA_CREDENTIALS_FILE`, 화면을 열 때 읽고 틀리면 다음에 다시), 속성 ID(`analytics.property_id`). 하나라도 없으면 연결 안내(`admin/google-analytics-setup`)가 나옵니다. `PUT /api/admin/google-analytics/property`는 구글에 먼저 물어보고 답이 올 때만 저장합니다.
- 숫자는 DB에 두지 않고 기간(7·28·90일, 기본 28)마다 메모리에 한 시간(`javaboard.analytics.google.keep`) 둡니다. 구글이 답하지 않으면 전의 숫자와 까닭을 함께 보입니다. 속성 ID를 바꾸면 버립니다.
- 어제까지의 하루 전체만 셉니다(앞 기간과 비교가 맞게). 날짜는 구글 속성의 시간대입니다.
- 많이 본 글은 `/boards/<코드>/<번호>` 주소만 셉니다. 제목은 구글에 보낸 것을 그대로 쓰고, 보내지 않은 제목은 "글 번호"로 보입니다(DB의 제목을 찾아 붙이지 않음). 구글에서 온 글자는 글자로만 보입니다.
- 누가 보았는지는 구글이 주지 않고 묻지도 않습니다(모두 합계). 키 파일의 내용과 토큰은 화면·로그에 나오지 않고 서비스 계정 이메일만 보입니다.
