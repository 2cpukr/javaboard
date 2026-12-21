# 중고장터 게시판 (중고장터 boards)

- 스킨 `market`, `service/market/{MarketBoardSkin, MarketStatus, MarketTrades}`, `MarketController`, `board/skins/market.html`(글 머리 아래 `BoardSkin.postFragment`, 목록은 기본).
- 거래 상태는 글의 `extra_1`(비면 판매중, 보류 `HOLD`, 완료 `SOLD`, 미판매 `UNSOLD`; 폼으로는 정하지 않음), 제목 뒤에 보입니다(`rowBadges`, 판매중 제외).
- 글쓴이나 게시판 관리자가 글 화면에서 바꿉니다(`POST /boards/<code>/<id>/market-status` `status`; 다른 사람 403, 다른 스킨 404). 보류는 공개 그대로이고 판매중으로 되돌립니다. 완료·미판매는 거래를 끝내 되돌릴 수 없습니다(확인 뒤, 이후 변경은 409 "거래가 끝난 글은 상태를 바꿀 수 없습니다.", 버튼 위에 표시).
- 끝나면 글이 비밀이 되어 글쓴이, 게시판 관리자, 그 글에 댓글을 단 회원(열려 있을 때만 댓글 가능)만 봅니다(`BoardSkin.showsSecretTo`, `SecretReaders`; 이미지·파일·댓글·추천도). 포인트가 켜져 있고 게시판 글쓰기 포인트가 음수이면 쓴 포인트의 일정 비율(스킨 설정 마감 환급 비율(%) `refundPercent`, 0~100, 기본 50, 내림)을 글마다 한 번 돌려줍니다(`MARKET_REFUND`). 감사 `MARKET_STATUS_CHANGE`(게시판 로그, `from=`, `status=`, `refund=`).
- 끝난 거래는 고쳐도 비밀로 남습니다(작성자 선택 게시판이어도). 글쓴이가 지우면 환급을 회수합니다(지우기는 원래 쓰기 비용을 돌려줌). 가격 칸은 없습니다(한 글에 여러 물건).
- 아직 없음: 거래가 끝날 때 댓글 단 회원에게 알림, 댓글 단 회원의 사이트 검색에 끝난 거래 보이기.
