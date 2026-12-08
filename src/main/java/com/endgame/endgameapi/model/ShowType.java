package com.endgame.endgameapi.model;

import java.util.Locale;

public enum ShowType {
    ANIME,
    SERIES;

    public static ShowType fromPath(String value) {
        return switch (value.toLowerCase(Locale.ROOT)) {
            case "anime", "animes" -> ANIME;
            case "series" -> SERIES;
            default -> throw new IllegalArgumentException("Unknown show type: " + value);
        };
    }
}
