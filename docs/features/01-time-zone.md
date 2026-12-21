# 시각 (Time zone)

- 화면에 보이는 시각(`yyyy-MM-dd HH:mm:ss`)은 서버가 아니라 서비스 시간대(설정 `site.time_zone`, 기본 `Asia/Seoul`, 저장 때 올바른 ID — `Asia/Seoul`, `UTC`, `+09:00` 등 — 만 허용, 60초 캐시이고 저장하면 바로 반영) 기준이며 `DisplayTime` 빈으로 형식을 만듭니다.
- DB 시각은 저장 시간대(`JAVABOARD_STORAGE_TIME_ZONE`, 속성 `javaboard.storage.time-zone`, 기본 `Asia/Seoul`, 잘못된 ID면 기동 실패)의 벽시계 시각입니다. `StorageTimeZone`이 Hibernate `hibernate.jdbc.time_zone`을 정하고 `Instant`를 일반 `TIMESTAMP`로 넣습니다. 행이 있는 DB에서 바꾸려면 기존 시각을 먼저 변환해야 합니다.
- 서버 시간대로 시각을 기록하지 않습니다(서버가 미국, 서비스가 한국일 수 있음). 시각은 `Instant.now()`, 날짜는 `LocalDate.now(storageTimeZone.zone())`. 인자 없는 `LocalDate.now()`·`LocalDateTime.now()`, `ZoneId.systemDefault()`, `new Date()`, `Calendar.getInstance()`, SQL `CURRENT_TIMESTAMP`·`CURRENT_DATE`는 쓰지 않습니다(`ServerTimeZoneUsageTest`가 `src/main/java`를 검사).
- 푸터에는 서비스 시간대와 그 시간대의 현재 시각(브라우저가 채움, 매초 갱신)·저작권 연도만 보입니다. 서버 이름·버전은 보이지 않습니다.
