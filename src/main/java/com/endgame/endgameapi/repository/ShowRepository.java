package com.endgame.endgameapi.repository;

import com.endgame.endgameapi.model.Show;
import com.endgame.endgameapi.model.ShowType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface ShowRepository extends JpaRepository<Show, Long>, JpaSpecificationExecutor<Show> {

    Optional<Show> findByAnilistId(Long anilistId);

    Optional<Show> findByTmdbId(Long tmdbId);

    List<Show> findByTypeAndIdIn(ShowType type, List<Long> ids);

    boolean existsByIdAndType(Long id, ShowType type);

    @Modifying
    @Query(value = "UPDATE shows SET group_root_id = NULL, group_episodes = NULL, group_runtime_minutes = NULL, seasons = NULL WHERE type = 'ANIME' AND (group_root_id IS NOT NULL OR seasons IS NOT NULL)", nativeQuery = true)
    void clearAnimeGroups();

    @Modifying
    @Query(value = """
            WITH RECURSIVE chain AS (
                SELECT s.id, s.anilist_id, s.id AS root_id, 0 AS depth
                FROM shows s
                WHERE s.type = 'ANIME' AND (s.prequel_anilist_id IS NULL
                    OR NOT EXISTS (SELECT 1 FROM shows p WHERE p.anilist_id = s.prequel_anilist_id))
                UNION ALL
                SELECT n.id, n.anilist_id, c.root_id, c.depth + 1
                FROM shows n JOIN chain c ON n.prequel_anilist_id = c.anilist_id
                WHERE n.type = 'ANIME' AND c.depth < 40
            )
            UPDATE shows s SET group_root_id = r.root_id
            FROM (SELECT DISTINCT ON (id) id, root_id FROM chain ORDER BY id, depth) r
            WHERE s.id = r.id
            """, nativeQuery = true)
    void assignAnimeGroupRoots();

    @Modifying
    @Query(value = """
            UPDATE shows r SET group_episodes = agg.episodes, group_runtime_minutes = agg.runtime, seasons = agg.seasons
            FROM (SELECT group_root_id, SUM(COALESCE(episodes, 0)) AS episodes,
                         SUM(COALESCE(episodes, 0) * COALESCE(episode_duration, 0)) AS runtime, COUNT(*) AS seasons
                  FROM shows WHERE type = 'ANIME' AND group_root_id IS NOT NULL GROUP BY group_root_id) agg
            WHERE r.id = agg.group_root_id AND agg.seasons > 1
            """, nativeQuery = true)
    void aggregateAnimeGroups();

    @Query(value = "SELECT * FROM shows WHERE type = :type AND rating > 3.3 AND adult = false AND banned = false AND background_image IS NOT NULL AND (group_root_id IS NULL OR group_root_id = id) ORDER BY RANDOM() LIMIT 25", nativeQuery = true)
    List<Show> findRandom(@Param("type") String type);

    @Query(value = "SELECT * FROM shows WHERE type = :type AND adult = false AND banned = false AND ("
            + SearchText.FOLD_PREFIX + "name" + SearchText.FOLD_SUFFIX + " LIKE :pattern OR "
            + SearchText.FOLD_PREFIX + "alt_name" + SearchText.FOLD_SUFFIX + " LIKE :pattern)", nativeQuery = true)
    List<Show> searchByNameAllSeasons(@Param("type") String type, @Param("pattern") String pattern);

    @Query(value = "SELECT g.genre AS name, COUNT(*) AS count FROM show_genres g JOIN shows s ON s.id = g.show_id WHERE s.type = :type AND s.adult = false AND s.banned = false GROUP BY g.genre ORDER BY count DESC", nativeQuery = true)
    List<GameRepository.FacetCount> countGenres(@Param("type") String type);

    @Modifying
    @Query(value = "DELETE FROM show_tags WHERE lower(tag) IN " + ShowTags.BLOCKED_SQL, nativeQuery = true)
    int deleteBlockedTags();

    @Query(value = "SELECT t.tag AS name, COUNT(*) AS count FROM show_tags t JOIN shows s ON s.id = t.show_id WHERE s.type = :type AND s.adult = false AND s.banned = false AND lower(t.tag) NOT IN " + ShowTags.BLOCKED_SQL + " GROUP BY t.tag ORDER BY count DESC LIMIT :limit", nativeQuery = true)
    List<GameRepository.FacetCount> countTopTags(@Param("type") String type, @Param("limit") int limit);

    @Query(value = "SELECT t.tag AS name, COUNT(*) AS count FROM show_tags t JOIN shows s ON s.id = t.show_id WHERE s.type = :type AND s.adult = false AND s.banned = false AND t.tag ILIKE :pattern AND lower(t.tag) NOT IN " + ShowTags.BLOCKED_SQL + " GROUP BY t.tag ORDER BY count DESC LIMIT :limit", nativeQuery = true)
    List<GameRepository.FacetCount> searchTags(@Param("type") String type, @Param("pattern") String pattern, @Param("limit") int limit);
}
