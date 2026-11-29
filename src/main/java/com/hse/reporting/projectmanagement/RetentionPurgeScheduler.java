package com.hse.reporting.projectmanagement;

import java.time.LocalDateTime;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * Runs the retention purge on a schedule (NFR-03: data is removed when the
 * three months expire). Default is hourly at minute 0; override with
 * {@code hse.retention.cron} / {@code HSE_RETENTION_CRON}, or switch off with
 * {@code hse.retention.enabled=false} (the test profile does).
 */
@Component
@ConditionalOnProperty(name = "hse.retention.enabled", havingValue = "true", matchIfMissing = true)
public class RetentionPurgeScheduler {

    private final RetentionPurgeService purge;

    public RetentionPurgeScheduler(RetentionPurgeService purge) {
        this.purge = purge;
    }

    @Scheduled(cron = "${hse.retention.cron:0 0 * * * *}")
    public void run() {
        purge.purgeExpired(LocalDateTime.now());
    }
}
