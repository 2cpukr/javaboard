# 중고장터 게시판 (중고장터 boards)

- 스킨 `market`, `service/market/{MarketBoardSkin, MarketStatus, MarketTrades}`, `MarketController`, `board/skins/market.html`(글 머리 아래 `BoardSkin.postFragment`, 목록은 기본).
- 거래 상태는 글의 `extra_1`(비면 판매중, 보류 `HOLD`, 완료 `SOLD`, 미판매 `UNSOLD`; 폼으로는 정하지 않음), 제목 뒤에 보입니다(`rowBadges`, 판매중 제외).
- 글쓴이나 게시판 관리자가 글 화면에서 바꿉니다(`POST /boards/<code>/<id>/market-status` `status`; 다른 사람 403, 다른 스킨 404). 보류는 공개 그대로이고 판매중으로 되돌립니다. 완료·미판매는 거래를 끝내 되돌릴 수 없습니다(확인 뒤, 이후 변경은 409 "거래가 끝난 글은 상태를 바꿀 수 없습니다.", 버튼 위에 표시).
- 끝나면 글이 비밀이 되어 글쓴이, 게시판 관리자, 그 글에 댓글을 단 회원(열려 있을 때만 댓글 가능)만 봅니다(`BoardSkin.showsSecretTo`, `SecretReaders`; 이미지·파일·댓글·추천도). 포인트가 켜져 있고 게시판 글쓰기 포인트가 음수이면 쓴 포인트의 일정 비율(스킨 설정 마감 환급 비율(%) `refundPercent`, 0~100, 기본 50, 내림)을 글마다 한 번 돌려줍니다(`MARKET_REFUND`). 감사 `MARKET_STATUS_CHANGE`(게시판 로그, `from=`, `status=`, `refund=`).
- 끝난 거래는 고쳐도 비밀로 남습니다(작성자 선택 게시판이어도). 글쓴이가 지우면 환급을 회수합니다(지우기는 원래 쓰기 비용을 돌려줌). 가격 칸은 없습니다(한 글에 여러 물건).
- 다시 올리기(사용자 결정 2026-12-26, `MarketRelistController` `/boards/<code>/<id>/relist`, `MarketRelisting`): 글쓴이가 끝난 글의 제목·내용·사진·첨부·카테고리로 채운 글쓰기 화면에서 새 글을 올립니다. 새 글과 똑같이 셉니다(하루 한도, 알림, 감사). 옛 글은 끝난 채로 남고, 올린 새 글 번호를 `extra_2`에 적습니다.
  - 지난 글 하나는 한 번만(`MarketRelists`; 새 글을 지우면 다시 할 수 있음). 옛 글의 행을 잠가 두 번 눌러도 하나만 올라갑니다. 아직 안 되면 409와 까닭.
  - 포인트는 스킨 설정 재등록 포인트(새 글의 %) `relistPercent`(0~1000, 기본 100)로 새 글 포인트의 그만큼(`MarketRelistPoints`, `WritePointRule`), 재등록 간격(일) `relistDays`(0~365, 기본 0)는 글을 쓴 때부터. 화면 위에 "올리면 N점을 씁니다."
  - 사진과 첨부는 새 글의 사본입니다(`AttachmentService`, `EditorContentService`). 옛 글을 지워도 새 글에 남습니다.
- 판매중만: 목록 위 게시판 이름 줄의 단추(`BoardSkin.states`의 첫 상태, `?state=selling`; 사진 글만과 함께 쓸 수 있고 공지 줄은 빠짐). 색인 `idx_articles_state`(V158).
- 끝난 글을 못 보는 사람이 목록에서 누르면 그 자리의 토스트로, 주소로 열면 화면으로 "거래가 끝난 글입니다. (완료)"를 보이고, 화면에는 그 게시판 목록으로 가는 단추가 있습니다(`BoardSkin.endedNotice`, `EndedPostException`; 응답은 다른 비밀글과 같은 403).
- 거래가 끝나면 그 글에 댓글을 단 회원에게 한 번씩 알림(`TradeClosedEvent` → `TradeClosedNotifications`, `TRADE_CLOSED`, 요약은 완료·미판매).
- 글 화면의 "이 판매자가 완료한 거래 N건"은 이 게시판에서 그 회원이 완료로 바꾼 글 수입니다(지운 글은 빠짐). 판매자가 스스로 누르는 값이라 거래를 증명하지는 않습니다.
- 글에서 이름을 눌러 쓰는 쪽지는 글 제목으로 시작합니다(`BoardSkin.messagesNamePost`).
- 글쓴이와 댓글 단 회원은 닉네임 아이콘이 있어도 닉네임을 함께 보입니다(`BoardSkin.namesBesideIcons`, [닉네임 아이콘](02-member-icon.md)).
- 테스트: `MarketBoardTest`, `MarketSellerTest`.
- 아직 없음: 댓글 단 회원의 사이트 검색에 끝난 거래 보이기.
