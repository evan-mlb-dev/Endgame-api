package com.endgame.endgameapi.repository;

import com.endgame.endgameapi.model.Show;
import com.endgame.endgameapi.model.ShowType;
import jakarta.persistence.criteria.Predicate;
import org.springframework.data.jpa.domain.Specification;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Locale;

public final class ShowSpecifications {

    private ShowSpecifications() {
    }

    public static Specification<Show> explore(ShowType type, String name, Collection<String> genres, Collection<String> tags, String releasedBefore) {
        return (root, query, cb) -> {
            List<Predicate> predicates = new ArrayList<>();
            predicates.add(cb.equal(root.get("type"), type));
            predicates.add(cb.isFalse(root.get("adult")));
            predicates.add(cb.isFalse(root.get("banned")));
            predicates.add(cb.isNotNull(root.get("backgroundImage")));
            if (name != null && !name.isBlank()) {
                String pattern = "%" + name.trim().toLowerCase(Locale.ROOT) + "%";
                predicates.add(cb.or(
                        cb.like(cb.lower(root.get("name")), pattern),
                        cb.like(cb.lower(root.get("altName")), pattern)
                ));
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
