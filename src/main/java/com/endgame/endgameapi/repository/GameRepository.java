package com.endgame.endgameapi.repository;

import com.endgame.endgameapi.model.Game;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface GameRepository extends JpaRepository<Game, Long>, JpaSpecificationExecutor<Game> {
    Optional<Game> findByRawgId(Long rawgId);

    boolean existsByRawgId(Long rawgId);

    Optional<Game> findByIgdbId(Long igdbId);

    List<Game> findByNameIgnoreCase(String name);

    List<Game> findByRawgIdIsNullAndNameKey(String nameKey);

    List<Game> findByNameKey(String nameKey);

    boolean existsById(Long id);

    @Query(value = "SELECT * FROM games WHERE rating > 3.1 AND adult = false AND banned = false AND background_image IS NOT NULL ORDER BY RANDOM() LIMIT 25", nativeQuery = true)
    List<Game> find50RandomGames();

    @Query(value = "SELECT * FROM games WHERE adult = false AND banned = false AND "
            + SearchText.FOLD_PREFIX + "name" + SearchText.FOLD_SUFFIX + " LIKE :pattern", nativeQuery = true)
    List<Game> searchByName(@Param("pattern") String pattern);

    List<Game> findByIdIn(List<Long> gameIds);

    @Query(value = "SELECT genre AS name, COUNT(*) AS count FROM game_genres GROUP BY genre ORDER BY count DESC", nativeQuery = true)
    List<FacetCount> countGenres();

    @Query(value = "SELECT tag AS name, COUNT(*) AS count FROM game_tags GROUP BY tag ORDER BY count DESC LIMIT :limit", nativeQuery = true)
    List<FacetCount> countTopTags(@Param("limit") int limit);

    @Query(value = "SELECT tag AS name, COUNT(*) AS count FROM game_tags WHERE tag ILIKE :pattern GROUP BY tag ORDER BY count DESC LIMIT :limit", nativeQuery = true)
    List<FacetCount> searchTags(@Param("pattern") String pattern, @Param("limit") int limit);

    interface FacetCount {
        String getName();

        long getCount();
    }
}