package com.javaboard.service.system;

import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.core.task.TaskExecutor;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;
import org.springframework.stereotype.Component;

import java.util.List;

/** The server's background threads (app push sending and other work handed off a request). */
@Component
public class TaskExecutorGauge implements StatusGauge {

    private final TaskExecutor executor;

    public TaskExecutorGauge(@Qualifier("applicationTaskExecutor") TaskExecutor executor) {
        this.executor = executor;
    }

    @Override
    public List<Reading> readings() {
        if (!(executor instanceof ThreadPoolTaskExecutor pool) || pool.getThreadPoolExecutor() == null) {
            return List.of();
        }
        int active = pool.getActiveCount();
        int queued = pool.getThreadPoolExecutor().getQueue().size();
        return List.of(new Reading("백그라운드 작업(앱 푸시 등)", "실행 " + active + ", 대기 " + queued,
                "대기가 계속 늘면 푸시 서버 응답이 느린지 오류 기록을 봅니다", queued > 0));
    }
}
