package com.endgame.endgameapi.repository;

import com.endgame.endgameapi.model.Game;
import jakarta.persistence.criteria.Predicate;
import org.springframework.data.jpa.domain.Specification;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Locale;

public final class GameSpecifications {

    private GameSpecifications() {
    }

    public static Specification<Game> explore(String name, Collection<String> genres, Collection<String> tags, String releasedBefore) {
        return (root, query, cb) -> {
            List<Predicate> predicates = new ArrayList<>();
            predicates.add(cb.isFalse(root.get("adult")));
            predicates.add(cb.isFalse(root.get("banned")));
            predicates.add(cb.isNotNull(root.get("backgroundImage")));
            if (name != null && !name.isBlank()) {
                predicates.add(cb.like(cb.lower(root.get("name")), "%" + name.trim().toLowerCase(Locale.ROOT) + "%"));
            }
            for (String genre : genres) {
                predicates.add(cb.isMember(genre, root.<Collection<String>>get("genres")));
            }
            for (String tag : tags) {
                predicates.add(cb.isMember(tag, root.<Collection<String>>get("tags")));
            }
            if (releasedBefore != null) {
                predicates.add(cb.isNotNull(root.get("released")));
                predicates.add(cb.lessThanOrEqualTo(root.get("released"), releasedBefore));
            }
            return cb.and(predicates.toArray(Predicate[]::new));
        };
    }
}
