package com.endgame.endgameapi.controller;

import com.endgame.endgameapi.service.TmdbService;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

@RestController
@RequestMapping("/api/data")
public class TmdbController {

    private final TmdbService tmdbService;

    public TmdbController(TmdbService tmdbService) {
        this.tmdbService = tmdbService;
    }

    @GetMapping("/series-feed")
    public ResponseEntity<?> feed(@RequestParam(defaultValue = "1") int from,
                                  @RequestParam(defaultValue = "10") int pages,
                                  @RequestParam(defaultValue = "popular") String source) {
        if (!tmdbService.isConfigured()) {
            return ResponseEntity.status(503).body(Map.of("error", "TMDB.API.KEY is not configured"));
        }
        int saved = 0;
        int last = from;
        for (int page = from; page < from + pages; page++) {
            TmdbService.FeedResult result = tmdbService.feedPage(source, page);
            saved += result.saved();
            last = page;
            if (!result.hasNext()) {
                break;
            }
        }
        return ResponseEntity.ok(Map.of("saved", saved, "lastPage", last));
    }
}
