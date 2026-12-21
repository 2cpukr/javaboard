# 예약 작업 스레드 (Scheduler threads)

- `@Scheduled` 작업은 스레드 4개를 나눠 씁니다(`spring.task.scheduling.pool.size: 4`). 기본값 1이면 응답 없는 메일 서버나 큰 자동 삭제처럼 긴 작업 하나가 조회수 쓰기(1초)·큐 처리 같은 다른 작업을 모두 붙잡습니다. 같은 작업이 자기 자신과 겹쳐 돌지는 않습니다.
