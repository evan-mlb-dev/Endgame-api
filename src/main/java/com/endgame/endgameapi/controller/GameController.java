package com.endgame.endgameapi.controller;

import com.endgame.endgameapi.dto.GameFiltersDto;
import com.endgame.endgameapi.dto.GamePageDto;
import com.endgame.endgameapi.dto.TimeToBeatDto;
import com.endgame.endgameapi.model.Game;
import com.endgame.endgameapi.service.GameService;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/games")
public class GameController {

    private final GameService gameService;

    public GameController(GameService gameService) {
        this.gameService = gameService;
    }

    @GetMapping("/by-ids")
    public ResponseEntity<List<Game>> getByIds(@RequestParam(name = "ids", required = false) List<Long> ids) {
        List<Game> games = gameService.getGameList(ids);
        return ResponseEntity.ok(games);
    }

    @GetMapping("/{id}/time-to-beat")
    public ResponseEntity<TimeToBeatDto> getTimeToBeat(@PathVariable Long id) {
        return gameService.getTimeToBeat(id)
                .map(ResponseEntity::ok)
                .orElse(ResponseEntity.notFound().build());
    }

    @GetMapping("/filters")
    public ResponseEntity<GameFiltersDto> getFilters() {
        return ResponseEntity.ok(gameService.getFilters());
    }

    @GetMapping("/filters/search")
    public ResponseEntity<GameFiltersDto> searchFilters(@RequestParam(name = "q", required = false) String query) {
        return ResponseEntity.ok(gameService.searchFilters(query));
    }

    @GetMapping("/explore")
    public ResponseEntity<GamePageDto> explore(
            @RequestParam(required = false) String name,
            @RequestParam(required = false) List<String> genres,
            @RequestParam(required = false) List<String> tags,
            @RequestParam(defaultValue = "rating") String sort,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "40") int size,
            @RequestParam(defaultValue = "0") int seed
    ) {
        return ResponseEntity.ok(gameService.explore(name, genres, tags, sort, page, size, seed));
    }

    @GetMapping("/50R")
    public ResponseEntity<List<Game>> get50Randoms() {
        return ResponseEntity.ok(gameService.getRandomGames());
    }

    @GetMapping("/search")
    public ResponseEntity<List<Game>> searchGame(@RequestParam(required = false) String name) {
        return ResponseEntity.ok(gameService.searchGameByName(name));
    }
}