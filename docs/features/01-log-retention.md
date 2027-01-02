# 로그 보관 기간 (Log retention)

- 보관 기간(`service/partition/LogRetention`, 그룹 "보관 기간", 개월 수로 저장하고 화면에서는 개월·년): 설정 `log.admin_retention_months`(`admin_audit_logs`, 기본 36, 36~120 — 권한 부여·변경·말소 기록 3년 보관(개인정보의 안전성 확보조치 기준 제5조 제3항)), `log.access_retention_months`(`security_audit_logs`, 기본 24, 12~120), `log.audit_retention_months`(`member_audit_logs`·`board_audit_logs`, 기본 24, 12~120), `log.search_retention_months`(`search_logs`, 기본 24, 3~120), `log.download_retention_months`(`attachment_downloads`, 기본 24, 12~120), `log.mcp_usage_retention_months`(`mcp_usage`, 기본 24, 3~120, `service/mcp/McpUsageRetention`), `log.banner_stats_retention_months`(`banner_daily_stats`, 기본 12, 3~120, `service/banner/BannerStatsRetention`), `log.popup_stats_retention_months`(`popup_daily_stats`, 기본 12, 3~120, `service/popup/PopupStatsRetention`), `log.error_retention_months`(`error_logs`·`not_found_logs`, 기본 24, 12~120, `ErrorLogRetention`), `log.point_retention_months`(`point_histories`, 기본 24, 12~120, `service/point/PointRetention`), `log.attendance_retention_months`(`attendance_checks`, 기본 24, 3~120 — 연속 출석·이번·지난달 순위가 쓰는 날이 늘 남게, `service/attendance/AttendanceRetention`; PostgreSQL은 V100이 `check_date` 월 파티션으로 바꿈).
  - 기본은 24개월(`RetainedLogs.DEFAULT_MONTHS`, 관리자 감사 로그만 36, 배너·팝업 통계는 12(사용자 결정 2026-12-24)), 누가 무엇을 했는지 보여 주는 기록의 하한은 12개월(`EVIDENCE_MONTHS`, 관리자 감사 로그는 36; 검색·검색어 집계·출석·느린 쿼리·MCP 통계는 3개월 `LEAST_MONTHS`)입니다(사용자 결정 2026-12-23). 빼앗긴 관리자 계정이 기간을 줄여 흔적을 지우지 못하게 합니다. 이미 있던 사이트는 V126이 예전 기본값 그대로인 것만 24로, 하한보다 짧은 것은 하한으로 바꿉니다.
  - 지우기 전에 `RetainedLogs.beforeDrop(표, 파티션)`을 트랜잭션 밖에서 부르고(모듈이 자기 트랜잭션), 예외면 그 파티션을 남기고 `JOB_FAILED` 알림.
  - `PointRetention.beforeDrop`은 그 달 항목 중 `remaining_points > 0`인 것을 회원마다 한 트랜잭션에 `PointLedger.retire`로 끝냄(남은 포인트는 `EXPIRE` 항목 "보관 기간이 지나 소멸"로 잔액에서 빠짐, 사용자 결정 "기간이 지나면 삭제되고 그만큼 포인트가 줄어야") — 그래서 `PointHistoryPartitionGuard`가 막지 않음.
  - 날짜별 검색어 집계(`daily_search_stats`)는 파티션이 없어 따로 `log.search_stats_retention_months`(기본 24, "Search statistics" 절)가 매일 행 단위로 지웁니다.
  - 업로드 사용량(`upload_usage`)도 파티션이 없어 `log.upload_usage_retention_months`(기본 12, `UploadUsageRetention`)가 매일 행 단위로 지웁니다.
  - 다른 모듈은 `RetainedLogs` 빈(`Period` 목록)으로 표를 더합니다(`LogRetention`을 고치지 않음).
  - 예전 일 단위 설정 `search.log_retention_days`·`attachment.download_log_retention_days`와 6시간마다 행 단위 삭제는 없앴습니다(남은 설정 행은 V86이 지움).
  - 매일 04:30(저장 시간대, `javaboard.log.retention-cron`)과 기동 때 돌지만 한 달은 15일부터 차례가 됩니다(`dueMonth`: 15일부터는 이번 달, 그 전은 지난달).
  - 차례가 된 달에서 기간보다 오래된 월 파티션만(`month < 차례 달 - N개월`) 파티션마다 별도 트랜잭션으로 `MonthlyPartitions.drop`(DETACH 뒤 DROP). 15일 작업이 못 돌았으면(서버 꺼짐·실패) 다음 날(또는 기동 때) 같은 달을 지우고 "did not run on … caught up" 경고와 관리자 알림 `JOB_MISSED`를 남깁니다(파티션을 못 지우면 `JOB_FAILED`).
  - 다음 달로 미루지 않고, 15일 전에 미리 지우지도 않습니다(사용자 결정).
  - 행 단위 DELETE는 하지 않습니다(성능, 사용자 결정).
  - `PartitionDropGuard` 거부는 남기고, 지운 파티션·실패는 애플리케이션 로그에 남깁니다(관리자 행위가 아니라 감사 로그에는 없음).
  - 파티션이 없는 DB(H2·MariaDB)는 지우지 않습니다.
  - 서버 두 대가 함께 돌아 다른 서버가 먼저 지운 파티션은 실패로 보지 않고 넘어갑니다(알림 없음).
