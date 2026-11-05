package com.endgame.endgameapi.controller;

import com.endgame.endgameapi.dto.ReorderRequest;
import com.endgame.endgameapi.dto.UpdateCompletedAtRequest;
import com.endgame.endgameapi.dto.UpdateGoalRequest;
import com.endgame.endgameapi.dto.UpdateProgressRequest;
import com.endgame.endgameapi.dto.UserGameResponseDto;
import com.endgame.endgameapi.model.GameStatus;
import com.endgame.endgameapi.model.User;
import com.endgame.endgameapi.model.UserGame;
import com.endgame.endgameapi.service.CustomUserDetailsService;
import com.endgame.endgameapi.service.GameService;
import com.endgame.endgameapi.service.UserGameService;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

@Slf4j
@RestController
@RequestMapping("/api/usergame")
public class UserGameController {

    private final UserGameService userGameService;
    private final GameService gameService;
    private final CustomUserDetailsService userService;

    public UserGameController(UserGameService userGameService, CustomUserDetailsService userService, GameService gameService) {
        this.userGameService = userGameService;
        this.gameService = gameService;
        this.userService = userService;
    }

    @GetMapping
    public ResponseEntity<?> getUserGames(@AuthenticationPrincipal User user, @RequestParam(required = false) GameStatus status) {
        Map<GameStatus, List<UserGame>> userGames;
        if (status != null) {
            userGames = userGameService.getUserGamesWithStatus(user.getId(), status);
        } else {
            userGames = userGameService.getUserGames(user.getId());
        }

        return ResponseEntity.ok(userGames);
    }


    @GetMapping("/counts")
    public ResponseEntity<?> getUserGamesCounts(@AuthenticationPrincipal User user) {
        Map<GameStatus, Long> userGamesCounts = userGameService.getGameStatusCountsForUser(user.getId());
        return ResponseEntity.ok(userGamesCounts);
    }


    @PostMapping
    public ResponseEntity<?> addUserGame(
            @AuthenticationPrincipal User user,
            @RequestParam Long gameId,
            @RequestParam GameStatus newStatus
    ) {
        

        // 1. Check authentication & required params
        if (user == null || gameId == null) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED)
                    .body("Authentication required or missing parameters.");
        }

        Long userId = user.getId();

        // 2. Validate User existence
        if (!userService.exist(userId)) {
            return ResponseEntity.status(HttpStatus.NOT_FOUND)
                    .body(String.format("User not found with ID: %d", userId));
        }

        // 3. Validate Game existence
        if (!gameService.exist(gameId)) {
            return ResponseEntity.status(HttpStatus.NOT_FOUND)
                    .body(String.format("Game not found with ID: %s", gameId));
        }

        // 4. Add or update game in user list
        userGameService.addToUserList(userId, gameId, newStatus);

        // 5. Build response DTO
        UserGameResponseDto response = new UserGameResponseDto(
                String.format("Game status successfully updated to %s", newStatus),
                userId,
                gameId,
                newStatus
        );

        return ResponseEntity.status(HttpStatus.CREATED).body(response);
    }

    @PutMapping("/order")
    public ResponseEntity<?> reorder(@AuthenticationPrincipal User user, @RequestBody ReorderRequest request) {
        try {
            userGameService.reorder(user.getId(), request.gameIds());
            return ResponseEntity.noContent().build();
        } catch (IllegalArgumentException e) {
            return ResponseEntity.badRequest().body(Map.of("error", e.getMessage()));
        }
    }

    @PatchMapping("/{gameId}/progress")
    public ResponseEntity<?> updateProgress(@AuthenticationPrincipal User user,
                                            @PathVariable Long gameId,
                                            @RequestBody UpdateProgressRequest request) {
        try {
            if (!userGameService.updateProgress(user.getId(), gameId, request.progress())) {
                return ResponseEntity.status(HttpStatus.NOT_FOUND)
                        .body(String.format("Game %d not found in user list.", gameId));
            }
            return ResponseEntity.noContent().build();
        } catch (IllegalArgumentException e) {
            return ResponseEntity.badRequest().body(Map.of("error", e.getMessage()));
        }
    }

    @PatchMapping("/{gameId}/goal")
    public ResponseEntity<?> updateGoal(@AuthenticationPrincipal User user,
                                        @PathVariable Long gameId,
                                        @RequestBody UpdateGoalRequest request) {
        try {
            if (!userGameService.updateGoal(user.getId(), gameId, request.goal())) {
                return ResponseEntity.status(HttpStatus.NOT_FOUND)
                        .body(String.format("Game %d not found in user list.", gameId));
            }
            return ResponseEntity.noContent().build();
        } catch (IllegalArgumentException e) {
            return ResponseEntity.badRequest().body(Map.of("error", e.getMessage()));
        }
    }

    @PatchMapping("/{gameId}/completed-at")
    public ResponseEntity<?> updateCompletedAt(@AuthenticationPrincipal User user,
                                               @PathVariable Long gameId,
                                               @RequestBody UpdateCompletedAtRequest request) {
        try {
            if (!userGameService.updateCompletedAt(user.getId(), gameId, request.completedAt())) {
                return ResponseEntity.status(HttpStatus.NOT_FOUND)
                        .body(String.format("Game %d not found in user list.", gameId));
            }
            return ResponseEntity.noContent().build();
        } catch (IllegalArgumentException e) {
            return ResponseEntity.badRequest().body(Map.of("error", e.getMessage()));
        }
    }

    @DeleteMapping("/{gameId}")
    public ResponseEntity<?> removeUserGame(@AuthenticationPrincipal User user, @PathVariable Long gameId) {
        if (!userGameService.removeFromUserList(user.getId(), gameId)) {
            return ResponseEntity.status(HttpStatus.NOT_FOUND)
                    .body(String.format("Game %d not found in user list.", gameId));
        }
        return ResponseEntity.noContent().build();
    }
}
