package com.endgame.endgameapi.scheduler;

import com.endgame.endgameapi.service.AniListService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
public class AniListSyncJob {

    private static final Logger logger = LoggerFactory.getLogger(AniListSyncJob.class);

    private final AniListService aniListService;

    public AniListSyncJob(AniListService aniListService) {
        this.aniListService = aniListService;
    }

    @Scheduled(cron = "${anilist.sync.cron:0 30 4 * * *}", zone = "Europe/Paris")
    public void syncTrending() {
        try {
            int releasing = aniListService.feed(4, "TRENDING_DESC", "RELEASING");
            int upcoming = aniListService.feed(2, "POPULARITY_DESC", "NOT_YET_RELEASED");
            logger.info("AniList sync saved {} airing and {} upcoming anime", releasing, upcoming);
        } catch (RuntimeException e) {
            logger.error("AniList sync failed: {}", e.getMessage());
        }
    }
}
