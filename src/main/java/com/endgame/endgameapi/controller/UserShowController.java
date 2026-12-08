package com.endgame.endgameapi.controller;

import com.endgame.endgameapi.dto.ReorderRequest;
import com.endgame.endgameapi.dto.UpdateCompletedAtRequest;
import com.endgame.endgameapi.dto.UpdateProgressRequest;
import com.endgame.endgameapi.model.GameStatus;
import com.endgame.endgameapi.model.ShowType;
import com.endgame.endgameapi.model.User;
import com.endgame.endgameapi.service.ShowService;
import com.endgame.endgameapi.service.UserShowService;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

@RestController
@RequestMapping("/api/usershow/{type}")
public class UserShowController {

    private final UserShowService userShowService;
    private final ShowService showService;

    public UserShowController(UserShowService userShowService, ShowService showService) {
        this.userShowService = userShowService;
        this.showService = showService;
    }

    @GetMapping
    public ResponseEntity<?> list(@AuthenticationPrincipal User user, @PathVariable String type) {
        return ResponseEntity.ok(userShowService.getUserShows(user.getId(), ShowType.fromPath(type)));
    }

    @GetMapping("/counts")
    public ResponseEntity<?> counts(@AuthenticationPrincipal User user, @PathVariable String type) {
        return ResponseEntity.ok(userShowService.counts(user.getId(), ShowType.fromPath(type)));
    }

    @PostMapping
    public ResponseEntity<?> add(@AuthenticationPrincipal User user,
                                 @PathVariable String type,
                                 @RequestParam Long gameId,
                                 @RequestParam GameStatus newStatus) {
        ShowType showType = ShowType.fromPath(type);
        if (!showService.exists(showType, gameId)) {
            return ResponseEntity.status(HttpStatus.NOT_FOUND).body(Map.of("error", "Show not found."));
        }
        userShowService.addToList(user.getId(), showType, gameId, newStatus);
        return ResponseEntity.status(HttpStatus.CREATED).body(Map.of(
                "userId", user.getId(),
                "gameId", gameId,
                "status", newStatus
        ));
    }

    @PutMapping("/order")
    public ResponseEntity<?> reorder(@AuthenticationPrincipal User user, @PathVariable String type, @RequestBody ReorderRequest request) {
        try {
            userShowService.reorder(user.getId(), ShowType.fromPath(type), request.gameIds());
            return ResponseEntity.noContent().build();
        } catch (IllegalArgumentException e) {
            return ResponseEntity.badRequest().body(Map.of("error", e.getMessage()));
        }
    }

    @PatchMapping("/{showId}/progress")
    public ResponseEntity<?> progress(@AuthenticationPrincipal User user, @PathVariable String type,
                                      @PathVariable Long showId, @RequestBody UpdateProgressRequest request) {
        try {
            return userShowService.updateProgress(user.getId(), ShowType.fromPath(type), showId, request.progress())
                    ? ResponseEntity.noContent().build()
                    : ResponseEntity.notFound().build();
        } catch (IllegalArgumentException e) {
            return ResponseEntity.badRequest().body(Map.of("error", e.getMessage()));
        }
    }

    @PatchMapping("/{showId}/goal")
    public ResponseEntity<?> goal(@PathVariable String type, @PathVariable Long showId) {
        return ResponseEntity.noContent().build();
    }

    @PatchMapping("/{showId}/completed-at")
    public ResponseEntity<?> completedAt(@AuthenticationPrincipal User user, @PathVariable String type,
                                         @PathVariable Long showId, @RequestBody UpdateCompletedAtRequest request) {
        try {
            return userShowService.updateCompletedAt(user.getId(), ShowType.fromPath(type), showId, request.completedAt())
                    ? ResponseEntity.noContent().build()
                    : ResponseEntity.notFound().build();
        } catch (IllegalArgumentException e) {
            return ResponseEntity.badRequest().body(Map.of("error", e.getMessage()));
        }
    }

    @DeleteMapping("/{showId}")
    public ResponseEntity<?> remove(@AuthenticationPrincipal User user, @PathVariable String type, @PathVariable Long showId) {
        return userShowService.remove(user.getId(), ShowType.fromPath(type), showId)
                ? ResponseEntity.noContent().build()
                : ResponseEntity.notFound().build();
    }
}
