package com.endgame.endgameapi.service;

import com.endgame.endgameapi.dto.GameDTO;
import com.endgame.endgameapi.dto.RawgResponseDTO;
import com.endgame.endgameapi.model.Game;
import com.endgame.endgameapi.repository.GameNames;
import com.endgame.endgameapi.repository.GameRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClient;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

@Service
public class RawgService {

    private static final Logger logger = LoggerFactory.getLogger(RawgService.class);

    private final RestClient restClient;
    private static final int MIN_EROTIC_NAME_LENGTH = 8;

    private final GameRepository gameRepository;
    private final IgdbService igdbService;
    private final String baseUrl = "https://api.rawg.io/api/games";
    @Value("${RAWG.API.KEY}")
    private String apiKey;

    public RawgService(GameRepository gameRepository, IgdbService igdbService) {
        this.restClient = RestClient.create();
        this.gameRepository = gameRepository;
        this.igdbService = igdbService;
    }

    public List<GameDTO> searchGames(String search) {
        String url = String.format("%s?key=%s&search=%s&page_size=10", baseUrl, apiKey, search);

        RawgResponseDTO response = restClient.get()
                .uri(url)
                .retrieve()
                .body(RawgResponseDTO.class);

        return (response != null && response.getResults() != null) ? response.getResults() : List.of();
    }

    public List<GameDTO> getGames(int page, int pageSize) {
        String url = String.format("%s?key=%s&page=%d&page_size=%d", baseUrl, apiKey, page, pageSize);

        RawgResponseDTO response = restClient.get()
                .uri(url)
                .retrieve()
                .body(RawgResponseDTO.class);

        return (response != null && response.getResults() != null) ? response.getResults() : List.of();
    }

    public int feedGames(int page, int pageSize) {
        return saveGames(getGames(page, pageSize)).size();
    }

    public List<Game> importSearch(String search, int limit) {
        RawgResponseDTO response = restClient.get()
                .uri(baseUrl + "?key={key}&search={search}&page_size={size}", apiKey, search, limit)
                .retrieve()
                .body(RawgResponseDTO.class);

        if (response == null || response.getResults() == null) {
            return List.of();
        }
        return saveGames(response.getResults());
    }

    public int feedRecentGames(int days, int pages) {
        LocalDate today = LocalDate.now();
        String dates = today.minusDays(days) + "," + today;
        int processed = 0;

        for (int page = 1; page <= pages; page++) {
            String url = String.format("%s?key=%s&dates=%s&ordering=-added&page=%d&page_size=40", baseUrl, apiKey, dates, page);
            RawgResponseDTO response = restClient.get()
                    .uri(url)
                    .retrieve()
                    .body(RawgResponseDTO.class);

            if (response == null || response.getResults() == null || response.getResults().isEmpty()) {
                break;
            }

            processed += saveGames(response.getResults()).size();

            if (response.getNext() == null) {
                break;
            }
        }

        return processed;
    }

    private List<Game> saveGames(List<GameDTO> gameDTOS) {
        logger.atInfo().log("{} games fetched from RAWG !", gameDTOS.size());

        List<Game> gamesToSave = gameDTOS.stream().map(dto ->
                gameRepository.findByRawgId(dto.getRawgId())
                        .map(existingGame -> {
                            existingGame.setName(dto.getName());
                            existingGame.setBackgroundImage(dto.getBackgroundImage());
                            existingGame.setRating(dto.getRating());
                            existingGame.setPopularity(dto.getAdded());
                            existingGame.setPlaytime(dto.getPlaytime());
                            existingGame.setReleased(dto.getReleased());
                            existingGame.setGenres(new ArrayList<>(dto.getGenres()));
                            existingGame.setTags(new ArrayList<>(dto.getTags()));
                            return existingGame;
                        })
                        .orElseGet(() -> mergeWithIgdbGame(dto).orElseGet(() -> new Game(dto)))
        ).toList();

        gamesToSave.forEach(game -> game.setAdult(AdultContent.isAdult(game.getName(), game.getTags())));
        flagEroticFromIgdb(gamesToSave);
        List<Game> saved = gameRepository.saveAll(gamesToSave);
        logger.atInfo().log("{} games processed (added/updated) !", saved.size());

        return saved;
    }

    private void flagEroticFromIgdb(List<Game> games) {
        if (!igdbService.isEnabled()) {
            return;
        }
        List<Game> candidates = games.stream().filter(game -> !game.isAdult() && game.getId() == null).toList();
        if (candidates.isEmpty()) {
            return;
        }
        try {
            Set<String> erotic = igdbService.findEroticNames(candidates.stream().map(Game::getName).toList());
            candidates.stream()
                    .map(game -> Map.entry(game, IgdbService.normalizeName(game.getName())))
                    .filter(entry -> entry.getValue().length() >= MIN_EROTIC_NAME_LENGTH && erotic.contains(entry.getValue()))
                    .map(Map.Entry::getKey)
                    .forEach(game -> game.setAdult(true));
        } catch (RuntimeException e) {
            logger.warn("IGDB erotic check failed: {}", e.getMessage());
        }
    }

    private Optional<Game> mergeWithIgdbGame(GameDTO dto) {
        String year = yearOf(dto.getReleased());
        return gameRepository.findByRawgIdIsNullAndNameKey(GameNames.key(dto.getName())).stream()
                .filter(game -> year == null || yearOf(game.getReleased()) == null || year.equals(yearOf(game.getReleased())))
                .findFirst()
                .map(game -> {
                    game.setRawgId(dto.getRawgId());
                    game.setName(dto.getName());
                    if (dto.getBackgroundImage() != null) {
                        game.setBackgroundImage(dto.getBackgroundImage());
                    }
                    game.setRating(dto.getRating());
                    game.setPopularity(dto.getAdded());
                    game.setPlaytime(dto.getPlaytime());
                    if (dto.getReleased() != null) {
                        game.setReleased(dto.getReleased());
                    }
                    game.setGenres(new ArrayList<>(dto.getGenres()));
                    game.setTags(new ArrayList<>(dto.getTags()));
                    return game;
                });
    }

    private static String yearOf(String released) {
        return released != null && released.length() >= 4 ? released.substring(0, 4) : null;
    }

    public Object searchGamesFullData(String search) {
        String url = String.format("%s?key=%s&search=%s&page_size=10", baseUrl, apiKey, search);

        return restClient.get()
                .uri(url)
                .retrieve()
                .body(Object.class);
    }

    public Object getGameDetails(Long gameId) {
        String url = String.format("%s/%d?key=%s", baseUrl, gameId, apiKey);

        return restClient.get()
                .uri(url)
                .retrieve()
                .body(Object.class);
    }
}