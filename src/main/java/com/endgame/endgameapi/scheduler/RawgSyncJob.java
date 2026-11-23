package com.endgame.endgameapi.scheduler;

import com.endgame.endgameapi.service.RawgService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
public class RawgSyncJob {

    private static final Logger logger = LoggerFactory.getLogger(RawgSyncJob.class);

    private final RawgService rawgService;

    @Value("${rawg.sync.days:30}")
    private int days;

    @Value("${rawg.sync.pages:5}")
    private int pages;

    public RawgSyncJob(RawgService rawgService) {
        this.rawgService = rawgService;
    }

    @Scheduled(cron = "${rawg.sync.cron:0 0 4 * * *}", zone = "Europe/Paris")
    public void syncRecentGames() {
        try {
            int processed = rawgService.feedRecentGames(days, pages);
            logger.atInfo().log("RAWG daily sync: {} games added/updated", processed);
        } catch (Exception e) {
            logger.atError().setCause(e).log("RAWG daily sync failed");
        }
    }
}
