package com.endgame.endgameapi.repository;

import com.endgame.endgameapi.model.GameStatus;
import com.endgame.endgameapi.model.ShowType;
import com.endgame.endgameapi.model.UserShow;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface UserShowRepository extends JpaRepository<UserShow, Long> {

    List<UserShow> findByUserIdAndType(Long userId, ShowType type);

    Optional<UserShow> findByUserIdAndShowIdAndType(Long userId, Long showId, ShowType type);

    List<UserShow> findByUserIdAndTypeAndShowIdIn(Long userId, ShowType type, List<Long> showIds);

    @Query("SELECT COALESCE(MAX(us.position), -1) FROM UserShow us WHERE us.userId = :userId AND us.type = :type AND us.status = :status")
    Integer findMaxPosition(@Param("userId") Long userId, @Param("type") ShowType type, @Param("status") GameStatus status);

    @Query("SELECT us.status, COUNT(us) FROM UserShow us WHERE us.userId = :userId AND us.type = :type GROUP BY us.status")
    List<Object[]> countByStatus(@Param("userId") Long userId, @Param("type") ShowType type);
}
