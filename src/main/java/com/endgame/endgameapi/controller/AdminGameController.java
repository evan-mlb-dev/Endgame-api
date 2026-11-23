package com.endgame.endgameapi.controller;

import com.endgame.endgameapi.service.GameService;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/admin/games")
public class AdminGameController {

    private final GameService gameService;

    public AdminGameController(GameService gameService) {
        this.gameService = gameService;
    }

    @PutMapping("/{id}/ban")
    public ResponseEntity<Void> ban(@PathVariable Long id) {
        return gameService.setBanned(id, true)
                .map(game -> ResponseEntity.noContent().<Void>build())
                .orElse(ResponseEntity.notFound().build());
    }

    @DeleteMapping("/{id}/ban")
    public ResponseEntity<Void> unban(@PathVariable Long id) {
        return gameService.setBanned(id, false)
                .map(game -> ResponseEntity.noContent().<Void>build())
                .orElse(ResponseEntity.notFound().build());
    }
}
