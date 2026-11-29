package com.endgame.endgameapi.service;

import com.endgame.endgameapi.dto.UserGameDTO;
import com.endgame.endgameapi.model.GameGoal;
import com.endgame.endgameapi.model.GameStatus;
import com.endgame.endgameapi.model.UserGame;
import com.endgame.endgameapi.repository.UserGameRepository;
import jakarta.transaction.Transactional;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Collectors;

@Service
@Transactional
public class UserGameService {

    private final UserGameRepository userGameRepository;

    public UserGameService(UserGameRepository userGameRepository) {
        this.userGameRepository = userGameRepository;
    }


    public boolean updateProgress(Long userId, Long gameId, Integer progress) {
        if (progress == null || progress < 0 || progress > 100) {
            throw new IllegalArgumentException("Progress must be between 0 and 100.");
        }
        Optional<UserGame> userGame = userGameRepository.findByUserIdAndGameId(userId, gameId);
        if (userGame.isEmpty()) {
            return false;
        }
        userGame.get().setProgress(progress);
        return true;
    }

    public boolean updateGoal(Long userId, Long gameId, GameGoal goal) {
        if (goal == null) {
            throw new IllegalArgumentException("Goal is required.");
        }
        Optional<UserGame> userGame = userGameRepository.findByUserIdAndGameId(userId, gameId);
        if (userGame.isEmpty()) {
            return false;
        }
        userGame.get().setGoal(goal);
        return true;
    }

    public boolean updateCompletedAt(Long userId, Long gameId, LocalDate completedAt) {
        if (completedAt == null) {
            throw new IllegalArgumentException("Completion date is required.");
        }
        if (completedAt.isAfter(LocalDate.now())) {
            throw new IllegalArgumentException("Completion date can't be in the future.");
        }
        Optional<UserGame> userGame = userGameRepository.findByUserIdAndGameId(userId, gameId);
        if (userGame.isEmpty()) {
            return false;
        }
        if (userGame.get().getStatus() != GameStatus.COMPLETED) {
            throw new IllegalArgumentException("Game is not completed.");
        }
        userGame.get().setCompletedAt(completedAt);
        return true;
    }

    public boolean removeFromUserList(Long userId, Long gameId) {
        Optional<UserGame> userGame = userGameRepository.findByUserIdAndGameId(userId, gameId);
        if (userGame.isEmpty()) {
            return false;
        }
        userGameRepository.delete(userGame.get());
        return true;
    }

    public void addToUserList(Long userId, Long gameId, GameStatus gameStatus) {
        Optional<UserGame> optionalUserGame = userGameRepository.findByUserIdAndGameId(userId, gameId);

        if (optionalUserGame.isPresent()) {
            this.updateUserGameStatus(optionalUserGame.get(), gameStatus);
        } else {
            UserGameDTO dto = new UserGameDTO(userId, gameId, gameStatus);
            createUserGame(userId, dto);
        }
    }

    private void updateUserGameStatus(UserGame userGame, GameStatus gameStatus) {
        if (userGame.getStatus() != gameStatus) {
            userGame.setPosition(nextPosition(userGame.getUserId(), gameStatus));
            userGame.setCompletedAt(gameStatus == GameStatus.COMPLETED ? LocalDate.now() : null);
            userGame.setStatusChangedAt(LocalDate.now());
        }
        userGame.setStatus(gameStatus);
    }

    private int nextPosition(Long userId, GameStatus status) {
        return userGameRepository.findMaxPosition(userId, status) + 1;
    }

    public void reorder(Long userId, List<Long> gameIds) {
        if (gameIds == null || gameIds.isEmpty()) {
            throw new IllegalArgumentException("Game ids are required.");
        }
        Map<Long, UserGame> userGames = userGameRepository.findByUserIdAndGameIdIn(userId, gameIds).stream()
                .collect(Collectors.toMap(UserGame::getGameId, userGame -> userGame));
        for (int i = 0; i < gameIds.size(); i++) {
            UserGame userGame = userGames.get(gameIds.get(i));
            if (userGame != null) {
                userGame.setPosition(i);
            }
        }
    }

    public void createUserGame(Long userId, UserGameDTO dto) {
        UserGame newGame = UserGame.builder()
                .userId(userId)
                .gameId(dto.gameId())
                .status(dto.status())
                .position(nextPosition(userId, dto.status()))
                .completedAt(dto.status() == GameStatus.COMPLETED ? LocalDate.now() : null)
                .statusChangedAt(LocalDate.now())
                .build();
        userGameRepository.save(newGame);
    }

    public Map<GameStatus, List<UserGame>> getUserGames(Long userId) {
        List<UserGame> userGames = userGameRepository.findByUserId(userId);
        return userGames.stream()
                .collect(Collectors.groupingBy(UserGame::getStatus));
    }

    public Map<GameStatus, List<UserGame>> getUserGamesWithStatus(Long userId, GameStatus status) {
        List<UserGame> userGames = userGameRepository.findByUserIdAndStatus(userId, status);
        return userGames.stream()
                .collect(Collectors.groupingBy(UserGame::getStatus));
    }

    public Map<GameStatus, Long> getGameStatusCountsForUser(Long userId) {
        List<Object[]> results = userGameRepository.countUserGamesByStatus(userId);

        return results.stream()
                .collect(Collectors.toMap(
                        result -> (GameStatus) result[0],
                        result -> (Long) result[1]
                ));
    }
}