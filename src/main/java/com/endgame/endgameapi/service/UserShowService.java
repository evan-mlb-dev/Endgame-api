package com.endgame.endgameapi.service;

import com.endgame.endgameapi.model.GameStatus;
import com.endgame.endgameapi.model.ShowType;
import com.endgame.endgameapi.model.UserShow;
import com.endgame.endgameapi.repository.UserShowRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Function;
import java.util.stream.Collectors;

@Service
@Transactional
public class UserShowService {

    private static final int MAX_PROGRESS = 10000;

    private final UserShowRepository userShowRepository;

    public UserShowService(UserShowRepository userShowRepository) {
        this.userShowRepository = userShowRepository;
    }

    public Map<GameStatus, List<UserShow>> getUserShows(Long userId, ShowType type) {
        return userShowRepository.findByUserIdAndType(userId, type).stream()
                .collect(Collectors.groupingBy(UserShow::getStatus));
    }

    public Map<GameStatus, Long> counts(Long userId, ShowType type) {
        return userShowRepository.countByStatus(userId, type).stream()
                .collect(Collectors.toMap(row -> (GameStatus) row[0], row -> (Long) row[1]));
    }

    public void addToList(Long userId, ShowType type, Long showId, GameStatus status) {
        Optional<UserShow> existing = userShowRepository.findByUserIdAndShowIdAndType(userId, showId, type);
        if (existing.isPresent()) {
            UserShow userShow = existing.get();
            if (userShow.getStatus() != status) {
                userShow.setPosition(nextPosition(userId, type, status));
                userShow.setCompletedAt(status == GameStatus.COMPLETED ? LocalDate.now() : null);
                userShow.setStatusChangedAt(LocalDate.now());
            }
            userShow.setStatus(status);
            return;
        }
        userShowRepository.save(UserShow.builder()
                .userId(userId)
                .showId(showId)
                .type(type)
                .status(status)
                .position(nextPosition(userId, type, status))
                .completedAt(status == GameStatus.COMPLETED ? LocalDate.now() : null)
                .statusChangedAt(LocalDate.now())
                .build());
    }

    public boolean remove(Long userId, ShowType type, Long showId) {
        Optional<UserShow> userShow = userShowRepository.findByUserIdAndShowIdAndType(userId, showId, type);
        userShow.ifPresent(userShowRepository::delete);
        return userShow.isPresent();
    }

    public boolean updateProgress(Long userId, ShowType type, Long showId, Integer progress) {
        if (progress == null || progress < 0 || progress > MAX_PROGRESS) {
            throw new IllegalArgumentException("Progress must be between 0 and " + MAX_PROGRESS + ".");
        }
        Optional<UserShow> userShow = userShowRepository.findByUserIdAndShowIdAndType(userId, showId, type);
        userShow.ifPresent(show -> show.setProgress(progress));
        return userShow.isPresent();
    }

    public boolean updateCompletedAt(Long userId, ShowType type, Long showId, LocalDate completedAt) {
        if (completedAt == null) {
            throw new IllegalArgumentException("Completion date is required.");
        }
        if (completedAt.isAfter(LocalDate.now())) {
            throw new IllegalArgumentException("Completion date can't be in the future.");
        }
        Optional<UserShow> userShow = userShowRepository.findByUserIdAndShowIdAndType(userId, showId, type);
        if (userShow.isEmpty()) {
            return false;
        }
        if (userShow.get().getStatus() != GameStatus.COMPLETED) {
            throw new IllegalArgumentException("Show is not completed.");
        }
        userShow.get().setCompletedAt(completedAt);
        return true;
    }

    public void reorder(Long userId, ShowType type, List<Long> showIds) {
        if (showIds == null || showIds.isEmpty()) {
            throw new IllegalArgumentException("Show ids are required.");
        }
        Map<Long, UserShow> userShows = userShowRepository.findByUserIdAndTypeAndShowIdIn(userId, type, showIds).stream()
                .collect(Collectors.toMap(UserShow::getShowId, Function.identity()));
        for (int i = 0; i < showIds.size(); i++) {
            UserShow userShow = userShows.get(showIds.get(i));
            if (userShow != null) {
                userShow.setPosition(i);
            }
        }
    }

    private int nextPosition(Long userId, ShowType type, GameStatus status) {
        return userShowRepository.findMaxPosition(userId, type, status) + 1;
    }
}
