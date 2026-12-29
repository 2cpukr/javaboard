-- 매분 도는 세 작업은 이제 실패만 남긴다(JobLabel.frequent). 그동안 쌓인 성공 기록을 지운다. 실패 기록과 다른 작업의 기록은 그대로 둔다.
DELETE FROM job_runs
WHERE success = TRUE
  AND job_key IN ('PolicyScheduleJob.promoteDue', 'PollCloseNotices.noticeClosed', 'GiveawayDraw.drawDue');
