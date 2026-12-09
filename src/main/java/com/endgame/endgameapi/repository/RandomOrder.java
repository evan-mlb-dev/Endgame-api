package com.endgame.endgameapi.repository;

import org.springframework.data.jpa.domain.Specification;

public final class RandomOrder {

    private RandomOrder() {
    }

    public static <T> Specification<T> seeded(int seed) {
        return (root, query, cb) -> {
            Class<?> resultType = query.getResultType();
            if (resultType != Long.class && resultType != long.class) {
                query.orderBy(cb.asc(cb.function("md5", String.class,
                        cb.concat(root.get("id").as(String.class), cb.literal("-" + seed)))));
            }
            return null;
        };
    }
}
