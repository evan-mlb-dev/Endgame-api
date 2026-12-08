package com.endgame.endgameapi.controller;

import com.endgame.endgameapi.service.AniListService;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

@RestController
@RequestMapping("/api/data")
public class AniListController {

    private final AniListService aniListService;

    public AniListController(AniListService aniListService) {
        this.aniListService = aniListService;
    }

    @GetMapping("/anime-feed")
    public ResponseEntity<?> feed(@RequestParam(defaultValue = "1") int from,
                                  @RequestParam(defaultValue = "10") int pages,
                                  @RequestParam(defaultValue = "POPULARITY_DESC") String sort) {
        int saved = 0;
        for (int page = from; page < from + pages; page++) {
            AniListService.FeedResult result = aniListService.feedPage(page, 50, sort, null);
            saved += result.saved();
            if (!result.hasNext()) {
                break;
            }
        }
        return ResponseEntity.ok(Map.of("saved", saved));
    }
}
