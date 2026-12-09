package com.endgame.endgameapi.service;

import com.endgame.endgameapi.dto.FacetDto;
import com.endgame.endgameapi.dto.GameFiltersDto;
import com.endgame.endgameapi.dto.GamePageDto;
import com.endgame.endgameapi.dto.TimeToBeatDto;
import com.endgame.endgameapi.model.Game;
import com.endgame.endgameapi.repository.GameNames;
import com.endgame.endgameapi.repository.GameRepository;
import com.endgame.endgameapi.repository.RandomOrder;
import com.endgame.endgameapi.repository.SearchText;
import com.endgame.endgameapi.repository.GameSpecifications;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

@Service
public class GameService {

    private static final Logger logger = LoggerFactory.getLogger(GameService.class);

    private static final int MIN_LOCAL_RESULTS = 5;
    private static final int MIN_EXTERNAL_TERM_LENGTH = 3;
    private static final int EXTERNAL_RESULTS = 10;
    private static final int MAX_CACHED_SEARCHES = 5000;
    private static final Duration EXTERNAL_SEARCH_TTL = Duration.ofHours(24);
    private static final Duration FILTERS_TTL = Duration.ofHours(1);
    private static final int MIN_FACET_COUNT = 20;
    private static final int TAG_FACETS = 40;
    private static final int MAX_PAGE_SIZE = 60;
    private static final int FILTER_SUGGESTIONS = 8;
    private static final Set<String> HIDDEN_TAGS = Set.of(
            "singleplayer", "steam achievements", "multiplayer", "steam cloud", "steam-trading-cards",
            "full controller support", "partial controller support", "controller support", "steam leaderboards", "stats",
            "steam workshop", "in-app purchases", "includes level editor", "captions available",
            "commentary available", "remote play on tv", "remote play together", "online multiplayer",
            "online pvp", "online co-op", "cooperative", "steam turn notifications", "controller",
            "valve anti-cheat enabled", "console", "vr", "steamvr collectibles",
            "dlc", "rpg", "nudity", "sexual content", "mature", "nsfw", "hentai", "adult", "vr mod", "tracked motion controller support"
    );
    private static final Map<String, String> IGDB_GENRES = Map.ofEntries(
            Map.entry("Role-playing (RPG)", "RPG"),
            Map.entry("Real Time Strategy (RTS)", "Strategy"),
            Map.entry("Turn-based strategy (TBS)", "Strategy"),
            Map.entry("Tactical", "Strategy"),
            Map.entry("MOBA", "Strategy"),
            Map.entry("Platform", "Platformer"),
            Map.entry("Sport", "Sports"),
            Map.entry("Simulator", "Simulation"),
            Map.entry("Point-and-click", "Adventure"),
            Map.entry("Visual Novel", "Adventure"),
            Map.entry("Hack and slash/Beat 'em up", "Action"),
            Map.entry("Card & Board Game", "Card"),
            Map.entry("Quiz/Trivia", "Puzzle"),
            Map.entry("Pinball", "Arcade"),
            Map.entry("Music", "Arcade")
    );

    private final GameRepository gameRepository;
    private final IgdbService igdbService;
    private final RawgService rawgService;
    private final Map<String, Instant> externalSearches = new ConcurrentHashMap<>();
    private volatile GameFiltersDto cachedFilters;
    private volatile Instant cachedFiltersAt = Instant.EPOCH;

    public GameService(GameRepository gameRepository, IgdbService igdbService, RawgService rawgService) {
        this.gameRepository = gameRepository;
        this.igdbService = igdbService;
        this.rawgService = rawgService;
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

    public Optional<Game> setBanned(Long gameId, boolean banned) {
        return gameRepository.findById(gameId).map(game -> {
            game.setBanned(banned);
            return gameRepository.save(game);
        });
    }

    public GameFiltersDto getFilters() {
        if (cachedFilters == null || cachedFiltersAt.isBefore(Instant.now().minus(FILTERS_TTL))) {
            List<FacetDto> genres = gameRepository.countGenres().stream()
                    .filter(facet -> facet.getCount() >= MIN_FACET_COUNT)
                    .map(facet -> new FacetDto(facet.getName(), facet.getCount()))
                    .toList();
            List<FacetDto> tags = gameRepository.countTopTags(TAG_FACETS * 3).stream()
                    .filter(facet -> !HIDDEN_TAGS.contains(facet.getName().toLowerCase(Locale.ROOT)))
                    .limit(TAG_FACETS)
                    .map(facet -> new FacetDto(facet.getName(), facet.getCount()))
                    .toList();
            cachedFilters = new GameFiltersDto(genres, tags);
            cachedFiltersAt = Instant.now();
        }
        return cachedFilters;
    }

    public GameFiltersDto searchFilters(String query) {
        String term = query == null ? "" : query.trim();
        if (term.isEmpty()) {
            return new GameFiltersDto(List.of(), List.of());
        }
        String lowered = term.toLowerCase(Locale.ROOT);
        List<FacetDto> genres = getFilters().genres().stream()
                .filter(genre -> genre.name().toLowerCase(Locale.ROOT).contains(lowered))
                .limit(FILTER_SUGGESTIONS)
                .toList();
        String pattern = "%" + term.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_") + "%";
        List<FacetDto> tags = gameRepository.searchTags(pattern, FILTER_SUGGESTIONS * 3).stream()
                .filter(tag -> !HIDDEN_TAGS.contains(tag.getName().toLowerCase(Locale.ROOT)))
                .filter(tag -> !AdultContent.isAdultTerm(tag.getName()))
                .filter(tag -> genres.stream().noneMatch(genre -> genre.name().equalsIgnoreCase(tag.getName())))
                .limit(FILTER_SUGGESTIONS)
                .map(tag -> new FacetDto(tag.getName(), tag.getCount()))
                .toList();
        return new GameFiltersDto(genres, tags);
    }

    public GamePageDto explore(String name, List<String> genres, List<String> tags, String sort, int page, int size, int seed) {
        int pageSize = Math.clamp(size, 1, MAX_PAGE_SIZE);
        Sort order = switch (sort == null ? "" : sort) {
            case "newest" -> Sort.by(Sort.Order.desc("released"), Sort.Order.asc("id"));
            case "oldest" -> Sort.by(Sort.Order.asc("released"), Sort.Order.asc("id"));
            case "random" -> Sort.unsorted();
            default -> Sort.by(Sort.Order.desc("popularity").nullsLast(), Sort.Order.desc("rating").nullsLast(), Sort.Order.asc("id"));
        };
        String releasedBefore = "newest".equals(sort) || "oldest".equals(sort) ? LocalDate.now().toString() : null;

        Specification<Game> filter = GameSpecifications.explore(name, clean(genres), clean(tags), releasedBefore);
        Page<Game> result = gameRepository.findAll(
                "random".equals(sort) ? filter.and(RandomOrder.seeded(seed)) : filter,
                PageRequest.of(Math.max(page, 0), pageSize, order)
        );
        return new GamePageDto(result.getContent(), result.getNumber(), result.hasNext(), result.getTotalElements());
    }

    private static List<String> clean(List<String> values) {
        if (values == null) return List.of();
        return values.stream().filter(value -> value != null && !value.isBlank()).distinct().toList();
    }

    public List<Game> searchGameByName(String name) {
        if (name == null || name.trim().isEmpty()) {
            return gameRepository.find50RandomGames();
        }
        String term = name.trim();
        List<Game> local = gameRepository.searchByName(SearchText.containsPattern(term));
        String normalizedTerm = normalize(term);
        boolean exactMatch = local.stream().anyMatch(game -> normalize(game.getName()).equals(normalizedTerm));
        boolean enoughLocal = local.size() >= MIN_LOCAL_RESULTS && exactMatch;
        if (enoughLocal || term.length() < MIN_EXTERNAL_TERM_LENGTH || !claimExternalSearch(term)) {
            return local;
        }

        Map<Long, Game> results = new LinkedHashMap<>();
        local.forEach(game -> results.put(game.getId(), game));
        importFromRawg(term).forEach(game -> results.putIfAbsent(game.getId(), game));
        importFromIgdb(term).forEach(game -> results.putIfAbsent(game.getId(), game));

        return results.values().stream()
                .filter(game -> !game.isAdult() && !game.isBanned())
                .sorted(Comparator.comparingInt(game -> relevance(normalize(game.getName()), normalizedTerm)))
                .toList();
    }

    private static int relevance(String name, String term) {
        if (name.equals(term)) return 0;
        if (name.startsWith(term)) return 1;
        if (name.contains(term)) return 2;
        return 3;
    }

    private static String normalize(String value) {
        return SearchText.fold(value).replaceAll("[^a-z0-9]", "");
    }

    private boolean claimExternalSearch(String term) {
        String key = term.toLowerCase(Locale.ROOT);
        Instant now = Instant.now();
        if (externalSearches.size() > MAX_CACHED_SEARCHES) {
            externalSearches.clear();
        }
        Instant previous = externalSearches.get(key);
        if (previous != null && previous.isAfter(now.minus(EXTERNAL_SEARCH_TTL))) {
            return false;
        }
        externalSearches.put(key, now);
        return true;
    }

    private List<Game> importFromRawg(String term) {
        try {
            return rawgService.importSearch(term, EXTERNAL_RESULTS);
        } catch (RuntimeException e) {
            logger.warn("RAWG search import failed for '{}': {}", term, e.getMessage());
            return List.of();
        }
    }

    private List<Game> importFromIgdb(String term) {
        if (!igdbService.isEnabled()) {
            return List.of();
        }
        try {
            List<Game> games = new ArrayList<>();
            for (IgdbService.IgdbSearchResult result : igdbService.searchGames(term, EXTERNAL_RESULTS)) {
                Optional<Game> existing = gameRepository.findByIgdbId(result.id());
                if (existing.isPresent()) {
                    games.add(existing.get());
                } else if (!existsInCatalogue(result)) {
                    games.add(gameRepository.save(fromIgdb(result)));
                }
            }
            return games;
        } catch (RuntimeException e) {
            logger.warn("IGDB search import failed for '{}': {}", term, e.getMessage());
            return List.of();
        }
    }

    private boolean existsInCatalogue(IgdbService.IgdbSearchResult result) {
        String year = yearOf(result.released());
        return gameRepository.findByNameKey(GameNames.key(result.name())).stream()
                .anyMatch(game -> year == null || yearOf(game.getReleased()) == null || year.equals(yearOf(game.getReleased())));
    }

    private static Game fromIgdb(IgdbService.IgdbSearchResult result) {
        return Game.builder()
                .igdbId(result.id())
                .name(result.name())
                .backgroundImage(result.image())
                .rating(result.rating())
                .released(result.released())
                .genres(new ArrayList<>(result.genres().stream().map(genre -> IGDB_GENRES.getOrDefault(genre, genre)).distinct().toList()))
                .tags(new ArrayList<>(result.tags()))
                .adult(AdultContent.isAdult(result.name(), result.tags()))
                .build();
    }

    private static String yearOf(String released) {
        return released != null && released.length() >= 4 ? released.substring(0, 4) : null;
    }
}