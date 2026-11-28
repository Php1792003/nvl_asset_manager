// backend/src/main/java/com/school/asset/scheduler/HealthScoreJob.java
package com.school.asset.scheduler;

import com.school.asset.config.AppProperties;
import com.school.asset.service.HealthScoreService;
import com.school.asset.util.AppConstants;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.scheduling.annotation.Async;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * Nightly job (01:30 Asia/Ho_Chi_Minh) recalculating health scores and AI risk predictions
 * for all active assets, plus optional one-time initialization for unscored assets at startup.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class HealthScoreJob {

    private final HealthScoreService healthScoreService;
    private final AppProperties appProperties;

    @Scheduled(cron = "${app.health.cron:0 30 1 * * *}", zone = AppConstants.TIMEZONE_ID)
    public void runNightlyHealthComputation() {
        log.info("Starting scheduled nightly asset health score recalculation...");
        int count = healthScoreService.recalculateAllActiveAssets();
        log.info("Completed nightly health score recalculation for {} assets.", count);
    }

    @Async
    @EventListener(ApplicationReadyEvent.class)
    public void computeUnscoredOnStartup() {
        if (!appProperties.getHealth().isComputeOnStartup()) {
            return;
        }
        try {
            int count = healthScoreService.recalculateUnscoredAssets();
            if (count > 0) {
                log.info("Initialized health scores on startup for {} unscored assets.", count);
            }
        } catch (Exception ex) {
            log.warn("Startup unscored health computation skipped due to error: {}", ex.getMessage());
        }
    }
}
