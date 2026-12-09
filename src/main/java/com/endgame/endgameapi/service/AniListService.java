package com.endgame.endgameapi.service;

import com.endgame.endgameapi.model.Show;
import com.endgame.endgameapi.model.ShowType;
import com.endgame.endgameapi.repository.ShowRepository;
import com.endgame.endgameapi.repository.ShowTags;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.client.RestClient;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

@Service
public class AniListService {

    private static final Logger logger = LoggerFactory.getLogger(AniListService.class);
    private static final String URL = "https://graphql.anilist.co";
    private static final int MIN_TAG_RANK = 60;
    private static final int MAX_TAGS = 10;
    private static final long REQUEST_INTERVAL_MS = 2100;
    private static final Set<String> SKIPPED_FORMATS = Set.of("MUSIC");
    private static final List<String> SKIPPED_TAG_CATEGORIES = List.of("Cast", "Sexual Content", "Technical");
    private static final Set<String> SEASON_FORMATS = Set.of("TV", "TV_SHORT", "ONA");
    private static final String QUERY = """
            query ($page: Int, $perPage: Int, $search: String, $sort: [MediaSort], $status: MediaStatus) {
              Page(page: $page, perPage: $perPage) {
                pageInfo { hasNextPage }
                media(type: ANIME, search: $search, sort: $sort, status: $status) {
                  id
                  title { romaji english }
                  coverImage { extraLarge large }
                  bannerImage
                  startDate { year month day }
                  averageScore
                  popularity
                  episodes
                  duration
                  format
                  genres
                  isAdult
                  tags { name rank category isAdult isMediaSpoiler }
                  relations { edges { relationType node { id type format } } }
                }
              }
            }
            """;

    private final RestClient restClient = RestClient.create();
    private final ShowRepository showRepository;
    private long lastRequestAt = 0;

    public AniListService(ShowRepository showRepository) {
        this.showRepository = showRepository;
    }

    @Transactional
    public List<Show> search(String term, int limit) {
        Map<String, Object> variables = new HashMap<>();
        variables.put("page", 1);
        variables.put("perPage", limit);
        variables.put("search", term);
        variables.put("sort", List.of("SEARCH_MATCH"));
        List<Show> saved = save(fetch(variables).media());
        regroup();
        return saved;
    }

    @Transactional
    public FeedResult feedPage(int page, int perPage, String sort, String status) {
        Map<String, Object> variables = new HashMap<>();
        variables.put("page", page);
        variables.put("perPage", perPage);
        variables.put("sort", List.of(sort));
        if (status != null) {
            variables.put("status", status);
        }
        PageData data = fetch(variables);
        int saved = save(data.media()).size();
        regroup();
        return new FeedResult(saved, data.pageInfo() != null && data.pageInfo().hasNextPage());
    }

    public int feed(int pages, String sort, String status) {
        int saved = 0;
        for (int page = 1; page <= pages; page++) {
            FeedResult result = feedPage(page, 50, sort, status);
            saved += result.saved();
            if (!result.hasNext()) {
                break;
            }
        }
        return saved;
    }

    private void regroup() {
        showRepository.deleteBlockedTags();
        showRepository.clearAnimeGroups();
        showRepository.assignAnimeGroupRoots();
        showRepository.aggregateAnimeGroups();
    }

    private synchronized PageData fetch(Map<String, Object> variables) {
        throttle();
        Response response = restClient.post()
                .uri(URL)
                .contentType(MediaType.APPLICATION_JSON)
                .accept(MediaType.APPLICATION_JSON)
                .body(Map.of("query", QUERY, "variables", variables))
                .retrieve()
                .body(Response.class);
        if (response == null || response.data() == null || response.data().page() == null) {
            return new PageData(null, List.of());
        }
        PageData page = response.data().page();
        return new PageData(page.pageInfo(), page.media() == null ? List.of() : page.media());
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

    private List<Show> save(List<Media> medias) {
        List<Show> saved = new ArrayList<>();
        for (Media media : medias) {
            if (media.id() == null || media.title() == null || (media.format() != null && SKIPPED_FORMATS.contains(media.format()))) {
                continue;
            }
            Show show = showRepository.findByAnilistId(media.id()).orElseGet(Show::new);
            apply(show, media);
            saved.add(showRepository.save(show));
        }
        return saved;
    }

    private void apply(Show show, Media media) {
        String english = media.title().english();
        String romaji = media.title().romaji();
        show.setType(ShowType.ANIME);
        show.setAnilistId(media.id());
        show.setName(english != null && !english.isBlank() ? english : romaji);
        show.setAltName(romaji != null && !romaji.equals(show.getName()) ? romaji : null);
        String cover = media.coverImage() == null ? null
                : media.coverImage().extraLarge() != null ? media.coverImage().extraLarge() : media.coverImage().large();
        show.setCoverImage(cover);
        show.setBackgroundImage(media.bannerImage() != null ? media.bannerImage() : cover);
        show.setRating(media.averageScore() == null ? 0.0 : media.averageScore() / 20.0);
        show.setPopularity(media.popularity());
        show.setReleased(formatDate(media.startDate()));
        show.setEpisodes(media.episodes());
        show.setEpisodeDuration(media.duration());
        show.setFormat(media.format());
        show.setGenres(new ArrayList<>(media.genres() == null ? List.of() : media.genres()));
        show.setTags(new ArrayList<>(media.tags() == null ? List.of() : media.tags().stream()
                .filter(tag -> tag.rank() != null && tag.rank() >= MIN_TAG_RANK)
                .filter(tag -> !Boolean.TRUE.equals(tag.isAdult()) && !Boolean.TRUE.equals(tag.isMediaSpoiler()))
                .filter(AniListService::isDisplayableTag)
                .limit(MAX_TAGS)
                .map(Tag::name)
                .toList()));
        show.setAdult(Boolean.TRUE.equals(media.isAdult()));
        show.setPrequelAnilistId(prequel(media));
    }

    private static boolean isDisplayableTag(Tag tag) {
        if (ShowTags.isBlocked(tag.name())) {
            return false;
        }
        return tag.category() == null || SKIPPED_TAG_CATEGORIES.stream().noneMatch(tag.category()::startsWith);
    }

    private static Long prequel(Media media) {
        if (media.format() == null || !SEASON_FORMATS.contains(media.format())
                || media.relations() == null || media.relations().edges() == null) {
            return null;
        }
        return media.relations().edges().stream()
                .filter(edge -> "PREQUEL".equals(edge.relationType()) && edge.node() != null)
                .filter(edge -> "ANIME".equals(edge.node().type()) && edge.node().format() != null
                        && SEASON_FORMATS.contains(edge.node().format()))
                .map(edge -> edge.node().id())
                .findFirst()
                .orElse(null);
    }

    private static String formatDate(FuzzyDate date) {
        if (date == null || date.year() == null) {
            return null;
        }
        int month = date.month() == null ? 1 : date.month();
        int day = date.day() == null ? 1 : date.day();
        return String.format("%04d-%02d-%02d", date.year(), month, day);
    }

    public record FeedResult(int saved, boolean hasNext) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    record Response(Data data) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    record Data(@JsonProperty("Page") PageData page) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    record PageData(PageInfo pageInfo, List<Media> media) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    record PageInfo(boolean hasNextPage) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    record Media(Long id, Title title, CoverImage coverImage, String bannerImage, FuzzyDate startDate,
                 Integer averageScore, Integer popularity, Integer episodes, Integer duration, String format, List<String> genres,
                 Boolean isAdult, List<Tag> tags, Relations relations) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    record Relations(List<RelationEdge> edges) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    record RelationEdge(String relationType, RelationNode node) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    record RelationNode(Long id, String type, String format) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    record Title(String romaji, String english) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    record CoverImage(String extraLarge, String large) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    record FuzzyDate(Integer year, Integer month, Integer day) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    record Tag(String name, Integer rank, String category, Boolean isAdult, Boolean isMediaSpoiler) {
    }
}
