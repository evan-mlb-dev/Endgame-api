package com.endgame.endgameapi.service;

import com.endgame.endgameapi.model.Show;
import com.endgame.endgameapi.model.ShowType;
import com.endgame.endgameapi.repository.ShowRepository;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.util.UriBuilder;

import java.net.URI;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;

@Service
public class TmdbService {

    private static final Logger logger = LoggerFactory.getLogger(TmdbService.class);
    private static final String BASE_URL = "https://api.themoviedb.org/3";
    private static final String BACKDROP_URL = "https://image.tmdb.org/t/p/w1280";
    private static final String POSTER_URL = "https://image.tmdb.org/t/p/w500";
    private static final long REQUEST_INTERVAL_MS = 40;
    private static final int MAX_TAGS = 10;
    private static final int MIN_VOTES_FOR_RATING = 10;
    private static final Set<String> SKIPPED_TYPES = Set.of("News", "Talk Show");
    private static final Set<String> SKIPPED_GENRES = Set.of("News", "Talk");
    private static final Map<String, String> SOURCES = Map.of(
            "popular", "/tv/popular",
            "top", "/tv/top_rated",
            "trending", "/trending/tv/week",
            "airing", "/tv/on_the_air");

    private final RestClient restClient = RestClient.builder().baseUrl(BASE_URL).build();
    private final ShowRepository showRepository;
    private final String apiKey;
    private long lastRequestAt = 0;

    public TmdbService(ShowRepository showRepository, @Value("${TMDB.API.KEY:}") String apiKey) {
        this.showRepository = showRepository;
        this.apiKey = apiKey == null ? "" : apiKey.trim();
    }

    public boolean isConfigured() {
        return !apiKey.isEmpty();
    }

    @Transactional
    public List<Show> search(String term, int limit) {
        ListResponse response = get(builder -> builder.path("/search/tv")
                .queryParam("query", term)
                .queryParam("include_adult", false)
                .queryParam("page", 1)
                .build(), ListResponse.class);
        if (response == null || response.results() == null) {
            return List.of();
        }
        return save(response.results().stream().limit(limit).toList());
    }

    @Transactional
    public FeedResult feedPage(String source, int page) {
        String path = SOURCES.getOrDefault(source, SOURCES.get("popular"));
        ListResponse response = get(builder -> builder.path(path).queryParam("page", page).build(), ListResponse.class);
        if (response == null || response.results() == null) {
            return new FeedResult(0, false);
        }
        int saved = save(response.results()).size();
        return new FeedResult(saved, response.page() < response.totalPages());
    }

    public int feed(String source, int pages) {
        int saved = 0;
        for (int page = 1; page <= pages; page++) {
            FeedResult result = feedPage(source, page);
            saved += result.saved();
            if (!result.hasNext()) {
                break;
            }
        }
        return saved;
    }

    private List<Show> save(List<Summary> summaries) {
        List<Show> saved = new ArrayList<>();
        for (Summary summary : summaries) {
            if (summary.id() == null) {
                continue;
            }
            Details details;
            try {
                details = get(builder -> builder.path("/tv/{id}")
                        .queryParam("append_to_response", "keywords")
                        .build(summary.id()), Details.class);
            } catch (RestClientException e) {
                logger.warn("TMDB details failed for {}: {}", summary.id(), e.getMessage());
                continue;
            }
            if (details == null || details.name() == null || isSkipped(details)) {
                continue;
            }
            Show show = showRepository.findByTmdbId(details.id()).orElseGet(Show::new);
            apply(show, details);
            saved.add(showRepository.save(show));
        }
        return saved;
    }

    private static boolean isSkipped(Details details) {
        List<String> genres = genreNames(details);
        boolean japaneseAnimation = genres.contains("Animation")
                && details.originCountry() != null && details.originCountry().contains("JP");
        return japaneseAnimation
                || (details.type() != null && SKIPPED_TYPES.contains(details.type()))
                || genres.stream().anyMatch(SKIPPED_GENRES::contains);
    }

    private void apply(Show show, Details details) {
        show.setType(ShowType.SERIES);
        show.setTmdbId(details.id());
        show.setName(details.name());
        String original = details.originalName();
        show.setAltName(original != null && !original.equals(details.name()) ? original : null);
        String poster = details.posterPath() == null ? null : POSTER_URL + details.posterPath();
        show.setCoverImage(poster);
        show.setBackgroundImage(details.backdropPath() != null ? BACKDROP_URL + details.backdropPath() : poster);
        boolean rated = details.voteAverage() != null && details.voteCount() != null && details.voteCount() >= MIN_VOTES_FOR_RATING;
        show.setRating(rated ? details.voteAverage() / 2.0 : 0.0);
        show.setPopularity(details.voteCount());
        show.setReleased(details.firstAirDate() == null || details.firstAirDate().isBlank() ? null : details.firstAirDate());
        show.setEpisodes(details.numberOfEpisodes());
        show.setEpisodeDuration(episodeRuntime(details));
        show.setFormat(details.type());
        show.setGenres(new ArrayList<>(genreNames(details)));
        show.setTags(new ArrayList<>(details.keywords() == null || details.keywords().results() == null ? List.of()
                : details.keywords().results().stream().map(Named::name).limit(MAX_TAGS).toList()));
        show.setAdult(Boolean.TRUE.equals(details.adult()));
    }

    private static Integer episodeRuntime(Details details) {
        if (details.episodeRunTime() != null && !details.episodeRunTime().isEmpty()) {
            return details.episodeRunTime().getFirst();
        }
        if (details.lastEpisodeToAir() != null && details.lastEpisodeToAir().runtime() != null) {
            return details.lastEpisodeToAir().runtime();
        }
        return null;
    }

    private static List<String> genreNames(Details details) {
        return details.genres() == null ? List.of() : details.genres().stream().map(Named::name).toList();
    }

    private synchronized <T> T get(Function<UriBuilder, URI> uri, Class<T> type) {
        if (!isConfigured()) {
            throw new IllegalStateException("TMDB.API.KEY is not configured");
        }
        throttle();
        boolean bearer = apiKey.startsWith("eyJ");
        return restClient.get()
                .uri(builder -> {
                    UriBuilder withLanguage = builder.queryParam("language", "en-US");
                    if (!bearer) {
                        withLanguage = withLanguage.queryParam("api_key", apiKey);
                    }
                    return uri.apply(withLanguage);
                })
                .headers(headers -> {
                    if (bearer) {
                        headers.setBearerAuth(apiKey);
                    }
                })
                .accept(MediaType.APPLICATION_JSON)
                .retrieve()
                .body(type);
    }

    private void throttle() {
        long wait = lastRequestAt + REQUEST_INTERVAL_MS - System.currentTimeMillis();
        if (wait > 0) {
            try {
                Thread.sleep(wait);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
        }
        lastRequestAt = System.currentTimeMillis();
    }

    public record FeedResult(int saved, boolean hasNext) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    record ListResponse(int page, @JsonProperty("total_pages") int totalPages, List<Summary> results) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    record Summary(Long id) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    record Details(Long id, String name,
                   @JsonProperty("original_name") String originalName,
                   @JsonProperty("backdrop_path") String backdropPath,
                   @JsonProperty("poster_path") String posterPath,
                   @JsonProperty("vote_average") Double voteAverage,
                   @JsonProperty("vote_count") Integer voteCount,
                   @JsonProperty("first_air_date") String firstAirDate,
                   @JsonProperty("number_of_episodes") Integer numberOfEpisodes,
                   @JsonProperty("episode_run_time") List<Integer> episodeRunTime,
                   @JsonProperty("last_episode_to_air") Episode lastEpisodeToAir,
                   @JsonProperty("origin_country") List<String> originCountry,
                   String type, Boolean adult, List<Named> genres, Keywords keywords) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    record Episode(Integer runtime) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    record Keywords(List<Named> results) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    record Named(String name) {
    }
}
