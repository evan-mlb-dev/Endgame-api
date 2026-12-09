package com.endgame.endgameapi.controller;

import com.endgame.endgameapi.dto.GameFiltersDto;
import com.endgame.endgameapi.dto.ShowPageDto;
import com.endgame.endgameapi.dto.TimeToBeatDto;
import com.endgame.endgameapi.model.Show;
import com.endgame.endgameapi.model.ShowType;
import com.endgame.endgameapi.service.ShowService;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/shows/{type}")
public class ShowController {

    private final ShowService showService;

    public ShowController(ShowService showService) {
        this.showService = showService;
    }

    @GetMapping("/50R")
    public ResponseEntity<List<Show>> random(@PathVariable String type) {
        return ResponseEntity.ok(showService.random(ShowType.fromPath(type)));
    }

    @GetMapping("/search")
    public ResponseEntity<List<Show>> search(@PathVariable String type, @RequestParam(required = false) String name) {
        return ResponseEntity.ok(showService.search(ShowType.fromPath(type), name));
    }

    @GetMapping("/by-ids")
    public ResponseEntity<List<Show>> byIds(@PathVariable String type, @RequestParam(name = "ids", required = false) List<Long> ids) {
        return ResponseEntity.ok(showService.byIds(ShowType.fromPath(type), ids));
    }

    @GetMapping("/{id}/time-to-beat")
    public ResponseEntity<TimeToBeatDto> runtime(@PathVariable String type, @PathVariable Long id) {
        return showService.runtime(ShowType.fromPath(type), id)
                .map(ResponseEntity::ok)
                .orElse(ResponseEntity.notFound().build());
    }

    @GetMapping("/filters")
    public ResponseEntity<GameFiltersDto> filters(@PathVariable String type) {
        return ResponseEntity.ok(showService.getFilters(ShowType.fromPath(type)));
    }

    @GetMapping("/filters/search")
    public ResponseEntity<GameFiltersDto> searchFilters(@PathVariable String type, @RequestParam(name = "q", required = false) String query) {
        return ResponseEntity.ok(showService.searchFilters(ShowType.fromPath(type), query));
    }

    @GetMapping("/explore")
    public ResponseEntity<ShowPageDto> explore(
            @PathVariable String type,
            @RequestParam(required = false) String name,
            @RequestParam(required = false) List<String> genres,
            @RequestParam(required = false) List<String> tags,
            @RequestParam(defaultValue = "rating") String sort,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "25") int size,
            @RequestParam(defaultValue = "0") int seed
    ) {
        return ResponseEntity.ok(showService.explore(ShowType.fromPath(type), name, genres, tags, sort, page, size, seed));
    }
}
