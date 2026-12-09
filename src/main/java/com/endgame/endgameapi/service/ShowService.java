package com.endgame.endgameapi.service;

import com.endgame.endgameapi.dto.FacetDto;
import com.endgame.endgameapi.dto.GameFiltersDto;
import com.endgame.endgameapi.dto.ShowPageDto;
import com.endgame.endgameapi.dto.TimeToBeatDto;
import com.endgame.endgameapi.model.Show;
import com.endgame.endgameapi.model.ShowType;
import com.endgame.endgameapi.repository.RandomOrder;
import com.endgame.endgameapi.repository.SearchText;
import com.endgame.endgameapi.repository.ShowRepository;
import com.endgame.endgameapi.repository.ShowSpecifications;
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
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.Set;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;

@Service
public class ShowService {

    private static final Logger logger = LoggerFactory.getLogger(ShowService.class);
    private static final int MIN_LOCAL_RESULTS = 5;
    private static final int MIN_EXTERNAL_TERM_LENGTH = 3;
    private static final int EXTERNAL_RESULTS = 10;
    private static final int MAX_CACHED_SEARCHES = 5000;
    private static final Duration EXTERNAL_SEARCH_TTL = Duration.ofHours(24);
    private static final Duration FILTERS_TTL = Duration.ofHours(1);
    private static final int MIN_FACET_COUNT = 5;
    private static final int TAG_FACETS = 40;
    private static final int MAX_PAGE_SIZE = 60;
    private static final int FILTER_SUGGESTIONS = 8;

    private final ShowRepository showRepository;
    private final AniListService aniListService;
    private final TmdbService tmdbService;
    private final Map<String, Instant> externalSearches = new ConcurrentHashMap<>();
    private final Map<ShowType, CachedFilters> filters = new ConcurrentHashMap<>();

    public ShowService(ShowRepository showRepository, AniListService aniListService, TmdbService tmdbService) {
        this.showRepository = showRepository;
        this.aniListService = aniListService;
        this.tmdbService = tmdbService;
    }

    public List<Show> random(ShowType type) {
        return showRepository.findRandom(type.name());
    }

    public List<Show> byIds(ShowType type, List<Long> ids) {
        if (ids == null || ids.isEmpty()) {
            return List.of();
        }
        return showRepository.findByTypeAndIdIn(type, ids);
    }

    public boolean exists(ShowType type, Long id) {
        return id != null && showRepository.existsByIdAndType(id, type);
    }

    public Optional<TimeToBeatDto> runtime(ShowType type, Long id) {
        return showRepository.findById(id)
                .filter(show -> show.getType() == type)
                .map(show -> new TimeToBeatDto(show.getRuntimeSeconds(), show.getRuntimeSeconds()));
    }

    public List<Show> search(ShowType type, String name) {
        if (name == null || name.isBlank()) {
            return random(type);
        }
        String term = name.trim();
        List<Show> local = showRepository.searchByNameAllSeasons(type.name(), SearchText.containsPattern(term));
        String normalizedTerm = normalize(term);
        boolean exactMatch = local.stream().anyMatch(show -> normalize(show.getName()).equals(normalizedTerm)
                || normalize(show.getAltName()).equals(normalizedTerm));
        boolean enoughLocal = local.size() >= MIN_LOCAL_RESULTS && exactMatch;
        boolean externalAvailable = type == ShowType.ANIME || tmdbService.isConfigured();
        if (!externalAvailable || enoughLocal || term.length() < MIN_EXTERNAL_TERM_LENGTH || !claimExternalSearch(type, term)) {
            return groupRoots(sortByRelevance(local, normalizedTerm));
        }

        Map<Long, Show> results = new LinkedHashMap<>();
        local.forEach(show -> results.put(show.getId(), show));
        try {
            List<Show> external = type == ShowType.ANIME
                    ? aniListService.search(term, EXTERNAL_RESULTS)
                    : tmdbService.search(term, EXTERNAL_RESULTS);
            external.forEach(show -> results.putIfAbsent(show.getId(), show));
        } catch (RuntimeException e) {
            logger.warn("{} external search failed for '{}': {}", type, term, e.getMessage());
        }
        return groupRoots(sortByRelevance(results.values().stream()
                .filter(show -> !show.isAdult() && !show.isBanned())
                .toList(), normalizedTerm));
    }

    private List<Show> groupRoots(List<Show> shows) {
        if (shows.isEmpty()) {
            return shows;
        }
        Map<Long, Show> reloaded = new HashMap<>();
        showRepository.findAllById(shows.stream().map(Show::getId).toList())
                .forEach(show -> reloaded.put(show.getId(), show));
        Set<Long> rootIds = new LinkedHashSet<>();
        for (Show show : shows) {
            Show fresh = reloaded.getOrDefault(show.getId(), show);
            rootIds.add(fresh.getGroupRootId() != null ? fresh.getGroupRootId() : fresh.getId());
        }
        Map<Long, Show> roots = new HashMap<>();
        showRepository.findAllById(rootIds).forEach(show -> roots.put(show.getId(), show));
        return rootIds.stream()
                .map(roots::get)
                .filter(show -> show != null && !show.isAdult() && !show.isBanned())
                .toList();
    }

    public ShowPageDto explore(ShowType type, String name, List<String> genres, List<String> tags, String sort, int page, int size, int seed) {
        int pageSize = Math.clamp(size, 1, MAX_PAGE_SIZE);
        Sort order = "newest".equals(sort)
                ? Sort.by(Sort.Order.desc("released"), Sort.Order.asc("id"))
                : "random".equals(sort) ? Sort.unsorted() : Sort.by(Sort.Order.desc("popularity").nullsLast(), Sort.Order.desc("rating").nullsLast(), Sort.Order.asc("id"));
        String releasedBefore = "newest".equals(sort) ? LocalDate.now().toString() : null;
        Specification<Show> filter = ShowSpecifications.explore(type, name,
                genres == null ? List.of() : genres,
                tags == null ? List.of() : tags,
                releasedBefore);
        Page<Show> result = showRepository.findAll(
                "random".equals(sort) ? filter.and(RandomOrder.seeded(seed)) : filter,
                PageRequest.of(Math.max(page, 0), pageSize, order));
        return new ShowPageDto(result.getContent(), result.getNumber(), result.hasNext(), result.getTotalElements());
    }

    public GameFiltersDto getFilters(ShowType type) {
        CachedFilters cached = filters.get(type);
        if (cached != null && cached.at().isAfter(Instant.now().minus(FILTERS_TTL))) {
            return cached.value();
        }
        List<FacetDto> genres = showRepository.countGenres(type.name()).stream()
                .filter(facet -> facet.getCount() >= MIN_FACET_COUNT)
                .map(facet -> new FacetDto(facet.getName(), facet.getCount()))
                .toList();
        List<FacetDto> tags = showRepository.countTopTags(type.name(), TAG_FACETS).stream()
                .map(facet -> new FacetDto(facet.getName(), facet.getCount()))
                .toList();
        GameFiltersDto value = new GameFiltersDto(genres, tags);
        filters.put(type, new CachedFilters(value, Instant.now()));
        return value;
    }

    public GameFiltersDto searchFilters(ShowType type, String query) {
        if (query == null || query.isBlank()) {
            return new GameFiltersDto(List.of(), List.of());
        }
        String needle = query.trim().toLowerCase(Locale.ROOT);
        List<FacetDto> genres = getFilters(type).genres().stream()
                .filter(genre -> genre.name().toLowerCase(Locale.ROOT).contains(needle))
                .limit(FILTER_SUGGESTIONS)
                .toList();
        List<FacetDto> tags = showRepository.searchTags(type.name(), "%" + needle + "%", FILTER_SUGGESTIONS).stream()
                .map(facet -> new FacetDto(facet.getName(), facet.getCount()))
                .toList();
        return new GameFiltersDto(genres, tags);
    }

    private static List<Show> sortByRelevance(List<Show> shows, String term) {
        return shows.stream()
                .sorted(Comparator.comparingInt((Show show) -> Math.min(
                                relevance(normalize(show.getName()), term),
                                relevance(normalize(show.getAltName()), term)))
                        .thenComparing(Comparator.comparing(Show::getRating, Comparator.nullsLast(Comparator.reverseOrder()))))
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

    private boolean claimExternalSearch(ShowType type, String term) {
        String key = type + ":" + term.toLowerCase(Locale.ROOT);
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

    private record CachedFilters(GameFiltersDto value, Instant at) {
    }
}
