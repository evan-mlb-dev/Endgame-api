package com.endgame.endgameapi.service;

import com.endgame.endgameapi.dto.TimeToBeatDto;
import com.endgame.endgameapi.model.Game;
import com.endgame.endgameapi.repository.GameRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.util.Collections;
import java.util.List;
import java.util.Optional;

@Service
public class GameService {

    private static final Logger logger = LoggerFactory.getLogger(GameService.class);

    private final GameRepository gameRepository;
    private final IgdbService igdbService;

    public GameService(GameRepository gameRepository, IgdbService igdbService) {
        this.gameRepository = gameRepository;
        this.igdbService = igdbService;
    }

    public Optional<TimeToBeatDto> getTimeToBeat(Long gameId) {
        return gameRepository.findById(gameId).map(game -> {
            if (igdbService.isEnabled() && needsTimeToBeatRefresh(game)) {
                try {
                    Optional<TimeToBeatDto> found = igdbService.findTimeToBeat(game.getName(), game.getReleased());
                    game.setTimeToBeatMain(found.map(TimeToBeatDto::main).orElse(null));
                    game.setTimeToBeatCompletionist(found.map(TimeToBeatDto::completionist).orElse(null));
                    game.setTimeToBeatCheckedAt(LocalDateTime.now());
                    gameRepository.save(game);
                } catch (RuntimeException e) {
                    logger.warn("IGDB time to beat lookup failed for game {}: {}", gameId, e.getMessage());
                }
            }
            return new TimeToBeatDto(game.getTimeToBeatMain(), game.getTimeToBeatCompletionist());
        });
    }

    private boolean needsTimeToBeatRefresh(Game game) {
        LocalDateTime checkedAt = game.getTimeToBeatCheckedAt();
        if (checkedAt == null) return true;
        boolean missing = game.getTimeToBeatMain() == null && game.getTimeToBeatCompletionist() == null;
        return missing && checkedAt.isBefore(LocalDateTime.now().minusDays(7));
    }

    public boolean exist(Long gameId) {
        return this.gameRepository.existsById(gameId);
    }

    public List<Game> getGameList(List<Long> gameIds) {
        if (gameIds == null || gameIds.isEmpty()) {
            return Collections.emptyList();
        }
        return gameRepository.findByIdIn(gameIds);
    }

    public List<Game> getRandomGames() {
        return gameRepository.find50RandomGames();
    }

    public List<Game> searchGameByName(String name) {
        if (name == null || name.trim().isEmpty()) {
            return gameRepository.find50RandomGames();
        }
        return gameRepository.findByNameContainingIgnoreCase(name);
    }
}