package com.endgame.endgameapi.scheduler;

import com.endgame.endgameapi.service.TmdbService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
public class TmdbSyncJob {

    private static final Logger logger = LoggerFactory.getLogger(TmdbSyncJob.class);

    private final TmdbService tmdbService;

    public TmdbSyncJob(TmdbService tmdbService) {
        this.tmdbService = tmdbService;
    }

    @Scheduled(cron = "${tmdb.sync.cron:0 45 4 * * *}", zone = "Europe/Paris")
    public void syncTrending() {
        if (!tmdbService.isConfigured()) {
            return;
        }
        try {
            int trending = tmdbService.feed("trending", 3);
            int airing = tmdbService.feed("airing", 2);
            logger.info("TMDB sync saved {} trending and {} airing series", trending, airing);
        } catch (RuntimeException e) {
            logger.error("TMDB sync failed: {}", e.getMessage());
        }
    }
}
