package com.endgame.endgameapi.scheduler;

import com.endgame.endgameapi.repository.GameNames;
import com.endgame.endgameapi.repository.ShowTags;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

@Component
public class GameDedupeJob {

    private static final Logger logger = LoggerFactory.getLogger(GameDedupeJob.class);
    private static final String DUPLICATES_SQL = """
            SELECT g.id, g.name_key, g.released, g.rawg_id IS NOT NULL AS has_rawg,
                   g.background_image IS NOT NULL AS has_image, COALESCE(g.rating, 0) AS rating,
                   EXISTS (SELECT 1 FROM user_games u WHERE u.game_id = g.id) AS listed
            FROM games g
            WHERE g.banned = false AND g.name_key IN (
                SELECT name_key FROM games WHERE banned = false AND name_key <> ''
                GROUP BY name_key HAVING COUNT(*) > 1)
            ORDER BY g.name_key, g.id
            """;

    private final JdbcTemplate jdbcTemplate;

    public GameDedupeJob(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    @EventListener(ApplicationReadyEvent.class)
    public void onStartup() {
        Thread.ofVirtual().name("game-dedupe").start(this::run);
    }

    @Scheduled(cron = "${games.dedupe.cron:0 15 5 * * *}", zone = "Europe/Paris")
    public void nightly() {
        run();
    }

    public synchronized void run() {
        try {
            int tags = jdbcTemplate.update("DELETE FROM show_tags WHERE lower(tag) IN " + ShowTags.BLOCKED_SQL);
            int keyed = jdbcTemplate.update("UPDATE games SET name_key = " + GameNames.KEY_SQL + " WHERE name_key IS NULL");
            List<Long> duplicates = findDuplicates();
            if (!duplicates.isEmpty()) {
                jdbcTemplate.batchUpdate("UPDATE games SET banned = true WHERE id = ?",
                        duplicates.stream().map(id -> new Object[]{id}).toList());
            }
            logger.info("Game dedupe: {} names keyed, {} duplicates hidden, {} blocked tags removed", keyed, duplicates.size(), tags);
        } catch (RuntimeException e) {
            logger.error("Game dedupe failed: {}", e.getMessage());
        }
    }

    private List<Long> findDuplicates() {
        Map<String, List<Candidate>> byKey = new LinkedHashMap<>();
        jdbcTemplate.query(DUPLICATES_SQL, row -> {
            Candidate candidate = new Candidate(row.getLong("id"), row.getString("released"),
                    row.getBoolean("has_rawg"), row.getBoolean("has_image"), row.getDouble("rating"),
                    row.getBoolean("listed"));
            byKey.computeIfAbsent(row.getString("name_key"), key -> new ArrayList<>()).add(candidate);
        });
        Comparator<Candidate> best = Comparator.comparing(Candidate::listed)
                .thenComparing(Candidate::hasRawg)
                .thenComparing(Candidate::hasImage)
                .thenComparingDouble(Candidate::rating)
                .reversed()
                .thenComparingLong(Candidate::id);
        List<Long> hidden = new ArrayList<>();
        for (List<Candidate> group : byKey.values()) {
            List<Candidate> remaining = new ArrayList<>(group);
            remaining.sort(best);
            while (!remaining.isEmpty()) {
                Candidate keeper = remaining.removeFirst();
                List<Candidate> same = remaining.stream().filter(other -> sameRelease(keeper, other)).toList();
                same.stream().filter(other -> !other.listed()).map(Candidate::id).forEach(hidden::add);
                remaining.removeAll(same);
            }
        }
        return hidden;
    }

    private static boolean sameRelease(Candidate a, Candidate b) {
        String yearA = yearOf(a.released());
        String yearB = yearOf(b.released());
        return yearA == null || yearB == null || Objects.equals(yearA, yearB);
    }

    private static String yearOf(String released) {
        return released != null && released.length() >= 4 ? released.substring(0, 4) : null;
    }

    private record Candidate(long id, String released, boolean hasRawg, boolean hasImage, double rating, boolean listed) {
    }
}
