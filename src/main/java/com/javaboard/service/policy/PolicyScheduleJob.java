package com.javaboard.service.policy;

import com.javaboard.config.StorageTimeZone;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * Every minute, makes each policy document's scheduled version the official text once its day has come
 * ({@link PolicyPublishing#promote}); one transaction per document. Several servers may run it at once: promoting
 * locks the document's versions and does nothing the second time.
 */
@Component
public class PolicyScheduleJob {

    private final PolicyPublishing publishing;

    public PolicyScheduleJob(PolicyPublishing publishing) {
        this.publishing = publishing;
    }

    @Scheduled(cron = "${javaboard.policy.promote-cron:0 * * * * *}", zone = "${" + StorageTimeZone.PROPERTY + ":Asia/Seoul}")
    public void promoteDue() {
        publishing.due().forEach(publishing::promote);
    }
}
