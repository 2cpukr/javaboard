# DB 설계 및 이관 기준

## 테이블 구성 (134개: 앱 132개 + 세션 2개, Flyway 기록 테이블과 pgvector가 있을 때만 생기는 `post_vectors` 제외)
- 회원/인증: `users`, `user_profiles`, `email_verifications`, `user_consents`, `user_oauth_accounts`, `member_levels`(V32), `member_bios`(V60)
  - `email_verifications.purpose`: `FIND_USERNAME`(아이디 안내 메일 발송 기록, 1분 뒤 만료), `PASSWORD_RESET`(재설정 링크, 토큰의 SHA-256만 저장, 1시간, `verified_at` = 사용한 때), `SIGNUP`(가입·이메일 변경 인증 링크, 사용하면 레벨 1→2), `EMAIL`(이메일만 인증). 만료 하루 뒤 지움(하루 발송 한도 계산에 씀). 새 마이그레이션 없음
  - `user_profiles.nickname_key`(V91, 유일, NULL 가능): 닉네임을 비교하는 값(`NicknameLook.key`: 대소문자·전각·공백·숨은 글자를 없앤 것). 앱이 닉네임과 함께 쓰고, 전의 행은 기동 때 채움
- 그룹/권한/차단: `user_groups`, `user_group_members`, `admin_users`, `acl_policies`, `access_blocks`
- 포인트/감사/통계/설정: `point_histories`, `point_once`(V29), `board_point_settings`(V29), `attendance_checks`(V37, 가위바위보 V65), `minigame_plays`(V78), `daily_votes`·`daily_vote_candidates`·`daily_vote_marks`·`daily_vote_ballots`(V171), `daily_vote_photos`(V174), `daily_vote_questions`(V184), `sutda_rounds`(V170), `request_keys`(V118), `visit_logs`, `daily_visit_stats`, `site_settings`, `site_setting_groups`(V27)
- 관리자 메뉴 배치(V28): `admin_menu_groups`, `admin_menu_positions`, `admin_menu_pins`(V169)
- 감사(V11, 목적별): `admin_audit_logs`, `member_audit_logs`, `board_audit_logs`, `security_audit_logs`
- 오류 기록(V47): `error_logs`(서버 오류 500), `not_found_logs`(없는 주소 404와 권한 없음 403, IP·날·종류마다 한 행)
- 공격 시도(V205): `attack_logs`(공격 흔적이 있는 요청, IP·날·종류마다 한 행)
- 느린 쿼리 기록(V109): `slow_query_logs`(DB가 취소한 쿼리와 느린 쿼리, 값 없는 쿼리 문장)
- 메일 요청 기록(V122): `mail_request_logs`(인증·본인 확인·찾기 메일 요청의 결과·실패 이유·회원·IP, 이메일은 해시만)
- 관리자의 회원 차단 이유·끝(V124): `member_suspensions`(차단된 회원만 한 행, 풀면 지움)
- 최근 레벨 변경 되돌리기(V131): `member_level_changes`(가장 최근 하나), `member_level_change_items`, `member_levels_before`(다음 변경이나 30일 뒤 지움)
- 댓글 사진·동영상 링크(V111): `comment_images`, `article_comments.image_id`·`video_url`, `boards.comment_photos`·`comment_videos`
- 약관·방침의 쓰던 글과 지난 판(V112): `policy_drafts`, `policy_versions`
- 메일 서비스마다 하루에 보낸 수(V208): `mail_service_usage`, 돌아온 메일은 `user_profiles.email_bounce`·`email_bounced_at`
- 마케팅·공지 발송(V72): `marketing_campaigns`, `marketing_failures`
- 회원순위(V76): `member_ranking_periods`, `member_rankings`
- 관리자 알림과 정기 작업 기록(V80): `admin_alerts`, `job_runs`, 긴급 알림 `emergency_recipients`(V219, 메일 주소와 받을 종류), `emergency_alert_sends`(V87)
- 스로틀링 기록(V82): `rate_limit_logs`
- 이동한 글의 옛 주소(V90): `article_moves`
- 비회원 상담 문의를 다시 여는 열쇠(V105): `guest_inquiry_keys`
- 회원 앱 로그인(V49, V115): `app_sessions`(기기마다 한 행, 토큰은 SHA-256만)
- 앱 SNS 로그인 코드(V50): `app_sign_in_codes`(1회용, 몇 분, SHA-256만)
- 앱 푸시(V51): `app_sessions.push_token`, 알림 방법 `APP_PUSH`
- 게시판: `board_groups`, `boards`(V8), `articles`(V9), `article_comments`(V10), 카테고리 `board_categories`·`boards.category_mode`·`articles.category_id`(V119), 사진 글만 보기 `boards.photo_filter`·`articles.has_photo`(V132)
- 배너(V12): `banner_groups`, 그룹이 화면(PC 웹·모바일웹·앱)마다 나오는 위치 `banner_group_slots`(V146, `screen` V154), `banners`, 배너가 속한 그룹들 `banner_group_banners`(V232), `banner_daily_stats`(V136 PostgreSQL 파티션, 위치마다 한 행 V146), 지운 배너 `deleted_banners`(V135), 노출 비율 `banners.show_share`와 통계에 적는 그날의 그룹(V145)
- 쪽지(V13): `messages`, `message_blocks`, 사진 `message_photos`(V141)
- 현재 접속자(V14): `current_visitors`
- 검색어 통계(V15, V42 결과 건수): `search_logs`, `daily_search_stats`
- 알림(V18): `notifications`, `notification_channel_settings`, `notification_group_offs`(V168)
- 로그인 실패 시간 창(V19): `users.login_failed_since`
- 게시글 투표(V20): `polls`, `poll_options`, `poll_votes`, `poll_vote_options`, `boards.use_poll`
- User-Agent 통계(V21): `user_agent_daily_stats`, IP마다 `user_agent_ip_stats`(V152)
- 앱 통계(V166·V167): `app_daily_traffic`, `app_daily_screens`, `app_visit_logs`
- 첨부 파일(V22): `article_attachments`, `attachment_downloads`, `boards.use_attachment`·`attachment_*`
- 업로드 사용량(V54): `upload_usage`
- 미뤄 둔 사진 사본(V58): `thumbnail_jobs`
- 글 속 링크의 AI 요약(V188): `link_summaries`, `link_summary_removals`, 해외 링크의 자세히 보기(V193): `link_details`, 어느 글에 있는 링크인지(V205): `post_links`
- AI 사용 통계(V189): `ai_usage_days`
- 추첨(V77): `giveaways`, `giveaway_entries`
- 선착순 신청 때 낸 포인트(V194): `giveaway_entries.paid_points`
- 추첨 취소 알림(V192): `ck_notifications_type`에 GIVEAWAY_CANCELED
- AI로 광고 글 찾기(V190, V204): `ad_check_days`, `ad_check_waiting`, `boards.find_ads`, `board_reports.by_ai`·`holds_post`·`objected_at`
- AI 답 보기(V197, V198): `answer_boards`, `answer_uses`, `post_vectors`(pgvector가 있을 때만)
- 보낼 메일·푸시(V59), 요약할 링크: `outbox_jobs`
- AI 연결 MCP(V63, V64 PostgreSQL 파티션): `mcp_clients`, `mcp_auth_codes`, `mcp_usage`, `boards.mcp_open`, `app_sessions.mcp_client_id`, `user_profiles.mcp_hidden`, 글·댓글을 쓴 AI 앱(V159) `articles`·`article_comments`·`board_audit_logs`의 `mcp_client_id`, `mcp_clients.has_written`, AI 앱의 쓰기 허락(V160) `mcp_auth_codes.write_allowed`·`app_sessions.mcp_write`·`boards.mcp_writable`
- 웹편집기(V23): `editor_images`, `boards.content_editor`, `articles.content_format`·`content_doc`
- 새 글 표시(V24): `boards.new_mark_hours`
- 게시판 스킨(V33): `boards.skin`, 최신글 스킨(V36): `boards.latest_skin`
- 검색(V34·V35·V56): `search_logs.search_field` 값 확장, PostgreSQL pg_trgm 인덱스, pg_bigm이 있으면 pg_bigm 인덱스로 교체
- 파티셔닝(V25 공통, V26 PostgreSQL 전용): 글에 딸린 행의 `board_id`(댓글·추천·첨부·투표), 게시판별·월별 파티션 — 아래 "DB 생성 규칙: 파티셔닝"
- 신고(V17): `board_reports`, `boards.use_report`
- 추천·비추천(V16): `article_votes`, `boards.use_recommend`·`use_disrecommend`·`show_votes_in_list`, `articles.recommend_count`·`disrecommend_count`
- 스크랩(V38): `article_scraps`, `boards.use_scrap`
- 내 글 모음(V127): `post_collections`, `post_collection_items`, `post_collection_images`, `boards.use_collection`, 방문 수(V128) `post_collection_visit_stats`, 예전 주소(V130) `post_collection_old_addresses`
- 구글 애널리틱스 연결(V218): `google_analytics_connections`. 행은 많아야 하나이고 `refresh_token`은 `JAVABOARD_GA_CLIENT_SECRET`으로 암호화
- 모음(V129, V225부터 하나): `site_collections`, `site_collection_managers`, `site_collection_takedowns`(모양·글·사진은 `post_collections` 묶음)
- 댓글 수(V57): `articles.comment_count`(삭제되지 않은 댓글 수, 댓글 쓰기·삭제 때 앱이 고침)
- 사이트가 다는 댓글(V181): `article_comments.site_writer`
- 댓글 닫기(V179): `articles.comments_closed`, `boards.author_closes_comments`·`close_comments_from`
- 비밀글(V39): `boards.secret_mode`, `articles.is_secret`, `article_comments.is_secret`, 댓글 단 회원도 보는 비밀글(V178) `boards.secret_posts_shared`, `articles.secret_shared`, 비밀 댓글을 더 볼 수 있는 사람(V177) `boards.secret_comments_shared`, `article_comments.secret_writer_id`·`secret_to_id`
- 목록 범위(V40, 1:1 문의): `boards.list_scope`
- 팝업(V41, 여는 방식은 V220부터 LAYER·TOP_BAR): `popups`, `popup_images`, `popup_daily_stats`(V136 PostgreSQL 파티션, 팝업을 지우면 함께 지움 V227)
- 기간마다 바뀌는 로고(V195): `site_logos`, 휴대폰에 따로 보일 그림(V228) `site_logos.phone_image_file`, 기본 로고의 그림인 줄(V231) `is_own`
- 명절 장식(V230): `site_decorations`
- 목록의 체크 버튼(V196): `board_list_choices`
- 지운 중고장터 글의 수(V200): `market_deleted_sales`
- 인기글(V43): `popular_articles`, `boards.popular_enabled`·`popular_min_recommends`·`popular_min_views`
- 스킨 여분 칸(V44): `articles.extra_1`~`extra_5`(`extra_1`은 색인 `idx_articles_state (board_id, extra_1)`, V158)·`extra_num_1`·`extra_num_2`·`extra_date_1`, `boards.skin_options`
- 글쓰기 양식·안내문(V45): `boards.write_template`·`write_template_enabled`·`post_notice`·`post_notice_position`, 웹편집기로 썼을 때의 문서 `write_template_doc`·`post_notice_doc`(V223)
- 세션: `SPRING_SESSION`, `SPRING_SESSION_ATTRIBUTES`

마이그레이션마다 바뀐 것은 [DB_MIGRATIONS.md](DB_MIGRATIONS.md)에 번호순으로 있습니다.

## 이미 있는 표를 그대로 쓰는 것
- IP 차단은 V1의 `access_blocks`를 그대로 사용(새 마이그레이션 없음): `block_type` = `IP`, `block_value` = `a.b.c.d/대역`(대역의 첫 주소, 예 `192.168.1.0/24`), `reason`, `expires_at`(서비스 시간대 종료일의 다음 날 0시, NULL이면 계속), `uq_access_block`으로 같은 대역은 한 번만
- 이메일 도메인 차단도 `access_blocks`를 그대로 사용(새 마이그레이션 없음): `block_type` = `EMAIL_DOMAIN`, `block_value` = 소문자 ASCII 도메인(한글 도메인은 퓨니코드, 최대 100자), `reason`, `expires_at`은 IP 차단과 같음
- 일별 방문자는 V1의 `visit_logs`·`daily_visit_stats`를 그대로 사용(새 마이그레이션 없음). `visit_logs`에는 `visit_date`·`visitor_key`(회원 id 또는 비회원 IP+브라우저(앱은 안드로이드·아이폰)의 SHA-256 64자)·`user_id`만 둠(IP·주소·리퍼러·User-Agent 칸은 V106에서 지움). `uq_visit_logs_date_visitor`로 하루 한 번만 세고, 31일 지난 행은 앱이 삭제. `daily_visit_stats`는 날짜별 `unique_visitors`·`logged_in_visitors`를 수정 후 없으면 추가(방언 upsert 없음, 앱이 메모리에 모아 10초마다 한 번). 최대 동시접속 칸은 V103

## DB 생성 규칙: 파티셔닝 (PostgreSQL)
처음 만드는 DB도 V1부터 차례로 적용되므로 V26(포인트 이력은 V30)까지 가면 이 구조가 됩니다. 테스트용 H2에는 파티션이 없습니다(실제 확인은 `PostgresFlywayMigrationTest`).
- 게시판별(LIST `board_id`): `articles`, `article_comments`, `article_votes`, `article_attachments`
  - 게시판마다 테이블별 파티션 `<테이블>_b<게시판 id>`, 빠진 게시판의 행은 `<테이블>_default`
  - 게시판을 만들 때 같은 트랜잭션에서 만들고(`BoardCreatedEvent`), 지울 때 떼어 내고 삭제(`BoardDeletingEvent`, 글이 있는 게시판은 지울 수 없어 비어 있음). 서버 시작 때 기존 게시판 파티션 확인(`service/partition/BoardPartitions`)
  - 조회 규칙: 이 테이블들을 읽고 고치는 쿼리는 글·댓글 id와 함께 `board_id`를 조건에 넣음. 그래야 PostgreSQL이 한 게시판 파티션만 읽음(파티션 프루닝; 게시판 50개에서 글의 댓글 수 세기가 50곳 → 1곳, EXPLAIN에서 "Subplans Removed: 49"). 댓글·추천·첨부 저장소의 글 단위 쿼리는 모두 게시판을 받음. 추천 엔티티(`ArticleVote.boardId`)는 Hibernate `@PartitionKey`로 저장·삭제에도 넣음(댓글·첨부는 자기 참조·다른 테이블 외래 키 때문에 `@PartitionKey`를 쓸 수 없어 삭제는 `board_id`를 넣은 JPQL로). 글 하나는 `ArticleRepository.findOnBoard(게시판 id, 글 id)`로 찾음(`ArticleQueryService.find`, 편집기 그림; 게시판 3개에서 읽는 블록 13 → 4). 아직 id만으로 찾는 곳: 글 저장 직후 같은 트랜잭션의 `findById`(이미 메모리에 있어 쿼리 없음), 조회수·추천 수 갱신, 신고 목록의 댓글, 알림의 댓글 제목, 엔티티 변경 감지의 UPDATE
  - 월별로 더 나누지 않음: 글 주소에 작성 월이 없어 글 보기·최신순 목록이 여러 파티션을 읽게 되고 파티션 수만 늘어남
- 월별(RANGE `created_at`, `visit_logs`는 `visit_date`): `admin_audit_logs`, `member_audit_logs`, `board_audit_logs`, `security_audit_logs`, `visit_logs`, `search_logs`, `attachment_downloads`, `point_histories`(V30), `error_logs`(V48), `not_found_logs`(V48, RANGE `month_start`), `mcp_usage`(V64, RANGE `usage_month`), `slow_query_logs`(V110), `mail_request_logs`(V123), `banner_daily_stats`·`popup_daily_stats`(V136, RANGE `stat_date`), `attack_logs`(V206, RANGE `seen_on`)
  - 달마다 `<테이블>_pYYYYMM`. 서버가 시작할 때와 매일 03시(저장 시간대)에 이번 달부터 12개월 뒤까지 없는 달만 만듦(`service/partition/MonthlyPartitions`). 기록하는 코드는 파티션을 모름
  - 기본 파티션은 두지 않음(기본 파티션에 그달 행이 들어가면 그달 파티션을 만들 수 없음)
  - 지난 달 파티션은 최고 관리자가 "DB 파티션" 화면에서 떼어 내고(DETACH) 삭제(`MonthlyPartitions.drop`, `PartitionAdminService`). 모듈마다 지우면 안 되는 달은 `PartitionDropGuard` 빈으로 막음(포인트 내역: 남은 포인트가 있는 달). 감사 로그 네 테이블·`search_logs`·`attachment_downloads`는 매월 15일(못 돌면 다음 날)에 관리자 설정 보관 기간(개월)이 지난 달을 자동으로 같은 방법으로 지움(`LogRetention`, 행 단위 DELETE 없음)
- 파티션 대상은 코드 목록이 아니라 DB 카탈로그(`pg_partitioned_table`)에서 읽음(`service/partition/PartitionedTables`): 새 테이블을 마이그레이션에서 파티션으로 만들면 서버가 그대로 관리
- 키 규칙: 파티션 테이블의 기본 키·유일 키에는 파티션 기준 칸이 들어감(`(id, board_id)`, `(id, created_at)`, 첨부 `(stored_name, board_id)`), 글·댓글을 가리키는 테이블은 `board_id`를 함께 가짐(V25). 엔티티의 `@Id`·IDENTITY는 그대로
- 앱 DB 계정은 파티션을 만들고 지울 권한(테이블 소유자)이 있어야 함
- MySQL/MariaDB는 파티션 테이블에 외래 키를 지원하지 않으므로, 이관할 때는 파티션을 빼거나 외래 키를 빼야 함(DB 이관 원칙의 합의된 예외)

## ACL(`acl_policies`) 사용 방식
- 한 행 = 한 규칙: 대상(`resource_type`+`resource_key`, 예: `BOARD`+`12`, `ADMIN_MENU`+`members`)에 대해 누가(`subject_type`+`subject_key`) 무엇을(`action`) 허용/거부(`effect`)하는지와 우선순위(`priority`, 작을수록 먼저, 기본 100). 새 테이블 없이 V1 테이블을 그대로 사용
- `action`(`AclPermission`): `LIST`(V32), `READ`, `WRITE`, `REPLY`, `COMMENT`, `DELETE`, `DOWNLOAD`, `MANAGE`. `effect`(`AclEffect`): `ALLOW`, `DENY`. `subject_type`(`AclSubjectType`): `USER`(회원 id), `GROUP`(그룹 코드), `LEVEL`(V32, 키 n = 레벨 n 이상; 1 = 비회원 포함 모두), `ADMIN`(관리자 id, 관리자 메뉴용). 모두 enum 문자열로 저장
- 판정: 요청자에 해당하는 규칙 중 우선순위가 가장 작은 것들로 결정하고, 같은 우선순위에서는 `DENY`가 이김. 해당 규칙이 없으면 거부
- 상속: 어떤 대상에 규칙이 하나도 없으면 상위 대상(예: 게시판 → 게시판 그룹)의 규칙을 따름(최대 8단계). 규칙이 하나라도 있으면 그 대상의 규칙만으로 모든 작업을 판정(규칙 없는 작업은 거부 — 권한 표에서 체크하지 않은 칸이 상위 권한으로 열리지 않도록)
- 관리자 화면이 보여 주고 바꾸는 규칙은 기본 우선순위(100)의 `ALLOW`뿐. `DENY`·다른 우선순위 규칙은 저장해도 남고(`hiddenRules`로 개수 표시), 같은 대상·작업·주체의 체크는 저장되지 않음(남은 규칙이 우선)
- 같은 대상·작업·주체에는 규칙 하나(`uq_acl_rule`, 대상·작업 조회에도 사용). V1 설계에 있던 `subject_type = 'ROLE'`, `action = 'EXECUTE'`는 쓰지 않아 enum에서 뺐고, V7 CHECK 제약으로 enum에 없는 값은 넣을 수 없음(새 상수를 추가하면 제약을 넓히는 마이그레이션 함께 추가). 주체 기준 조회·삭제는 `idx_acl_subject`(V6)

## 타임스탬프 및 감사 필드
- `created_at`, `updated_at`은 DB 트리거 대신 JPA 엔티티의 `@PrePersist` / `@PreUpdate`로 관리
- 시각 컬럼은 시간대 없는 `TIMESTAMP`이며, 값은 저장 시간대(환경변수 `JAVABOARD_STORAGE_TIME_ZONE`, 기본 `Asia/Seoul`)의 벽시계 시각으로 저장. 서버(JVM)·DB 세션 시간대와 무관(`StorageTimeZone`이 Hibernate `hibernate.jdbc.time_zone` 설정, `Instant`를 일반 TIMESTAMP로 바인딩)
- 시각은 엔티티가 Java에서 넣음. 컬럼의 `DEFAULT CURRENT_TIMESTAMP`는 DB 세션 시간대를 따르므로 직접 SQL로 행을 넣을 때는 시각을 명시
- 저장 시간대를 바꾸려면 기존 행의 시각을 먼저 변환해야 함(기존 값은 자동으로 바뀌지 않음)

## MariaDB / MySQL 이관 체크리스트
- 자동 증가 키: PostgreSQL `BIGINT GENERATED BY DEFAULT AS IDENTITY` ↔ MySQL/MariaDB `BIGINT AUTO_INCREMENT` (JPA `@GeneratedValue(strategy = GenerationType.IDENTITY)` 유지)
- 바이너리 컬럼: `SPRING_SESSION_ATTRIBUTES.ATTRIBUTE_BYTES`는 PostgreSQL `BYTEA`, MySQL/MariaDB `LONGBLOB`
- 인덱스 구문: 최상위 `CREATE INDEX IF NOT EXISTS` 문법 차이 확인. 인덱스 삭제는 PostgreSQL `DROP INDEX 이름`(V6), MySQL/MariaDB `DROP INDEX 이름 ON 테이블`
- CHECK 제약 바꾸기(V8 `DROP CONSTRAINT`): MySQL 8.0.19+는 같은 문법, MariaDB는 `DROP CONSTRAINT`(10.2.1+)
- CHECK 제약(V7): MySQL 8.0.16+·MariaDB 10.2+에서 동작. V7의 `CAST(a.id AS VARCHAR(100))`은 MySQL에서 `CAST(a.id AS CHAR)`로 바꿔야 함
- 파티셔닝(V26, V30, V48, V64, V83, V100)과 검색용 `pg_trgm`·`pg_bigm` 확장·인덱스(V35, V56)는 PostgreSQL 전용(`db/vendor/postgresql`). MySQL/MariaDB용은 파티션 없이(또는 외래 키 없이) 따로 쓰고, 검색 인덱스는 그 DB의 방식(예: FULLTEXT)으로 대체해야 함
- DB 고유 문법(`ON CONFLICT`, 트리거 등) 사용 지양
