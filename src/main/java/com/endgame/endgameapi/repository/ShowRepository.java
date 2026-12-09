package com.endgame.endgameapi.repository;

import com.endgame.endgameapi.model.Show;
import com.endgame.endgameapi.model.ShowType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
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

    @Query(value = "SELECT * FROM shows WHERE type = :type AND rating > 3.3 AND adult = false AND banned = false AND background_image IS NOT NULL ORDER BY RANDOM() LIMIT 25", nativeQuery = true)
    List<Show> findRandom(@Param("type") String type);

    @Query(value = "SELECT * FROM shows WHERE type = :type AND adult = false AND banned = false AND ("
            + SearchText.FOLD_PREFIX + "name" + SearchText.FOLD_SUFFIX + " LIKE :pattern OR "
            + SearchText.FOLD_PREFIX + "alt_name" + SearchText.FOLD_SUFFIX + " LIKE :pattern)", nativeQuery = true)
    List<Show> searchByName(@Param("type") String type, @Param("pattern") String pattern);

    @Query(value = "SELECT g.genre AS name, COUNT(*) AS count FROM show_genres g JOIN shows s ON s.id = g.show_id WHERE s.type = :type AND s.adult = false AND s.banned = false GROUP BY g.genre ORDER BY count DESC", nativeQuery = true)
    List<GameRepository.FacetCount> countGenres(@Param("type") String type);

    @Query(value = "SELECT t.tag AS name, COUNT(*) AS count FROM show_tags t JOIN shows s ON s.id = t.show_id WHERE s.type = :type AND s.adult = false AND s.banned = false GROUP BY t.tag ORDER BY count DESC LIMIT :limit", nativeQuery = true)
    List<GameRepository.FacetCount> countTopTags(@Param("type") String type, @Param("limit") int limit);

    @Query(value = "SELECT t.tag AS name, COUNT(*) AS count FROM show_tags t JOIN shows s ON s.id = t.show_id WHERE s.type = :type AND s.adult = false AND s.banned = false AND t.tag ILIKE :pattern GROUP BY t.tag ORDER BY count DESC LIMIT :limit", nativeQuery = true)
    List<GameRepository.FacetCount> searchTags(@Param("type") String type, @Param("pattern") String pattern, @Param("limit") int limit);
}
