package com.endgame.endgameapi.service;

import com.endgame.endgameapi.dto.TimeToBeatDto;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Service;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.MultiValueMap;
import org.springframework.web.client.RestClient;

import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

@Service
public class IgdbService {

    private static final String TOKEN_URL = "https://id.twitch.tv/oauth2/token";
    private static final String API_URL = "https://api.igdb.com/v4";
    private static final long MIN_REQUEST_INTERVAL_MS = 260;
    private static final int EROTIC_THEME = 42;
    private static final String IMAGE_URL = "https://images.igdb.com/igdb/image/upload/";

    private final RestClient restClient = RestClient.create();

    @Value("${IGDB.CLIENT.ID:}")
    private String clientId;

    @Value("${IGDB.CLIENT.SECRET:}")
    private String clientSecret;

    private String accessToken;
    private Instant accessTokenExpiry = Instant.EPOCH;
    private long lastRequestAt;

    public boolean isEnabled() {
        return !clientId.isBlank() && !clientSecret.isBlank();
    }

    public List<IgdbSearchResult> searchGames(String name, int limit) {
        List<IgdbSearchGame> games = query("games", List.of(
                "search \"" + sanitize(name) + "\";",
                "fields id,name,first_release_date,total_rating,cover.image_id,artworks.image_id,screenshots.image_id,genres.name,themes.name;",
                "where version_parent = null;",
                "limit " + limit + ";"
        ), IgdbSearchGame[].class);

        return games.stream()
                .map(IgdbService::toSearchResult)
                .filter(result -> result.image() != null)
                .toList();
    }

    private static IgdbSearchResult toSearchResult(IgdbSearchGame game) {
        String released = game.firstReleaseDate() == null ? null
                : Instant.ofEpochSecond(game.firstReleaseDate()).atZone(ZoneOffset.UTC).toLocalDate().toString();
        Double rating = game.totalRating() == null ? null : Math.round(game.totalRating() / 20.0 * 100) / 100.0;
        return new IgdbSearchResult(game.id(), game.name(), released, imageOf(game), rating, names(game.genres()), names(game.themes()));
    }

    private static String imageOf(IgdbSearchGame game) {
        String landscape = firstImage(game.artworks());
        if (landscape == null) landscape = firstImage(game.screenshots());
        if (landscape != null) return IMAGE_URL + "t_screenshot_big/" + landscape + ".jpg";
        if (game.cover() != null && game.cover().imageId() != null) return IMAGE_URL + "t_cover_big/" + game.cover().imageId() + ".jpg";
        return null;
    }

    private static String firstImage(List<IgdbImage> images) {
        if (images == null) return null;
        return images.stream().map(IgdbImage::imageId).filter(Objects::nonNull).findFirst().orElse(null);
    }

    private static List<String> names(List<IgdbNamed> values) {
        if (values == null) return List.of();
        return values.stream().map(IgdbNamed::name).filter(Objects::nonNull).toList();
    }

    private static String sanitize(String value) {
        return value.replace("\\", "").replace("\"", "");
    }

    public Set<String> findEroticNames(List<String> names) {
        if (names.isEmpty()) {
            return Set.of();
        }
        String filter = names.stream()
                .map(name -> "name ~ \"" + sanitize(name) + "\"")
                .collect(Collectors.joining(" | "));
        return query("games", List.of(
                "fields name;",
                "where themes = (" + EROTIC_THEME + ") & (" + filter + ");",
                "limit 500;"
        ), IgdbGame[].class).stream()
                .map(game -> normalize(game.name()))
                .collect(Collectors.toSet());
    }

    public static String normalizeName(String value) {
        return normalize(value);
    }

    public Optional<TimeToBeatDto> findTimeToBeat(String name, String released) {
        String safeName = sanitize(name);
        List<IgdbGame> candidates = query("games", List.of(
                "search \"" + safeName + "\";",
                "fields id,name,first_release_date;",
                "limit 10;"
        ), IgdbGame[].class);

        if (candidates.isEmpty()) {
            return Optional.empty();
        }

        String ids = candidates.stream().map(c -> c.id().toString()).collect(Collectors.joining(","));
        Map<Long, IgdbTimeToBeat> times = query("game_time_to_beats", List.of(
                "fields game_id,hastily,normally,completely;",
                "where game_id = (" + ids + ");",
                "limit 10;"
        ), IgdbTimeToBeat[].class).stream()
                .collect(Collectors.toMap(IgdbTimeToBeat::gameId, Function.identity(), (a, b) -> a));

        String normalizedName = normalize(name);
        Integer year = parseYear(released);

        List<IgdbGame> matches = candidates.stream()
                .filter(c -> normalize(c.name()).equals(normalizedName) || Objects.equals(year, c.releaseYear()))
                .sorted(Comparator.comparingInt(c -> score(c, normalizedName, year)))
                .toList();

        List<IgdbGame> pool = matches.isEmpty() ? candidates.subList(0, 1) : matches;

        return pool.stream()
                .map(c -> times.get(c.id()))
                .filter(Objects::nonNull)
                .findFirst()
                .map(t -> new TimeToBeatDto(t.hastily() != null ? t.hastily() : t.normally(), t.completely()));
    }

    private int score(IgdbGame candidate, String normalizedName, Integer year) {
        boolean sameName = normalize(candidate.name()).equals(normalizedName);
        boolean sameYear = Objects.equals(year, candidate.releaseYear());
        if (sameName && sameYear) return 0;
        if (sameName) return 1;
        return 2;
    }

    private <T> List<T> query(String endpoint, List<String> clauses, Class<T[]> type) {
        String token = token();
        throttle();
        T[] result = restClient.post()
                .uri(API_URL + "/" + endpoint)
                .header("Client-ID", clientId)
                .header("Authorization", "Bearer " + token)
                .contentType(MediaType.TEXT_PLAIN)
                .body(String.join(" ", clauses))
                .retrieve()
                .body(type);
        return result != null ? Arrays.asList(result) : List.of();
    }

    private synchronized String token() {
        if (accessToken == null || Instant.now().isAfter(accessTokenExpiry)) {
            MultiValueMap<String, String> form = new LinkedMultiValueMap<>();
            form.add("client_id", clientId);
            form.add("client_secret", clientSecret);
            form.add("grant_type", "client_credentials");

            TwitchToken response = restClient.post()
                    .uri(TOKEN_URL)
                    .contentType(MediaType.APPLICATION_FORM_URLENCODED)
                    .body(form)
                    .retrieve()
                    .body(TwitchToken.class);

            if (response == null || response.accessToken() == null) {
                throw new IllegalStateException("IGDB authentication failed");
            }
            accessToken = response.accessToken();
            accessTokenExpiry = Instant.now().plusSeconds(Math.max(0, response.expiresIn() - 300));
        }
        return accessToken;
    }

    private synchronized void throttle() {
        long wait = lastRequestAt + MIN_REQUEST_INTERVAL_MS - System.currentTimeMillis();
        if (wait > 0) {
            try {
                Thread.sleep(wait);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
        }
        lastRequestAt = System.currentTimeMillis();
    }

    private static String normalize(String value) {
        return value == null ? "" : value.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9]", "");
    }

    private static Integer parseYear(String released) {
        if (released == null || released.length() < 4) return null;
        try {
            return Integer.parseInt(released.substring(0, 4));
        } catch (NumberFormatException e) {
            return null;
        }
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    record TwitchToken(
            @JsonProperty("access_token") String accessToken,
            @JsonProperty("expires_in") long expiresIn
    ) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    record IgdbGame(
            Long id,
            String name,
            @JsonProperty("first_release_date") Long firstReleaseDate
    ) {
        Integer releaseYear() {
            return firstReleaseDate == null ? null
                    : Instant.ofEpochSecond(firstReleaseDate).atZone(ZoneOffset.UTC).getYear();
        }
    }

    public record IgdbSearchResult(
            Long id,
            String name,
            String released,
            String image,
            Double rating,
            List<String> genres,
            List<String> tags
    ) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    record IgdbSearchGame(
            Long id,
            String name,
            @JsonProperty("first_release_date") Long firstReleaseDate,
            @JsonProperty("total_rating") Double totalRating,
            IgdbImage cover,
            List<IgdbImage> artworks,
            List<IgdbImage> screenshots,
            List<IgdbNamed> genres,
            List<IgdbNamed> themes
    ) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    record IgdbImage(@JsonProperty("image_id") String imageId) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    record IgdbNamed(String name) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    record IgdbTimeToBeat(
            @JsonProperty("game_id") Long gameId,
            Integer hastily,
            Integer normally,
            Integer completely
    ) {
    }
}
