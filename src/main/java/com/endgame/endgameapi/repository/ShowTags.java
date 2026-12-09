package com.endgame.endgameapi.repository;

import java.util.Arrays;
import java.util.Locale;
import java.util.Set;
import java.util.stream.Collectors;

public final class ShowTags {

    public static final String BLOCKED_SQL = "('heterosexual', 'cute girls doing cute things', 'cute boys doing cute things', "
            + "'female protagonist', 'male protagonist', 'ensemble cast', 'primarily female cast', "
            + "'primarily male cast', 'primarily adult cast', 'primarily teen cast', 'primarily child cast', "
            + "'bishounen', 'bishoujo', 'tsundere', 'large breasts', 'nudity', 'ecchi', 'fan service', "
            + "'female harem', 'male harem')";

    public static final Set<String> BLOCKED = Arrays.stream(BLOCKED_SQL.substring(1, BLOCKED_SQL.length() - 1).split(","))
            .map(tag -> tag.trim().replace("'", ""))
            .collect(Collectors.toUnmodifiableSet());

    private ShowTags() {
    }

    public static boolean isBlocked(String tag) {
        return tag == null || BLOCKED.contains(tag.toLowerCase(Locale.ROOT));
    }
}
