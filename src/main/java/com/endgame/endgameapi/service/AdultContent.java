package com.endgame.endgameapi.service;

import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.Set;
import java.util.regex.Pattern;

public final class AdultContent {

    private static final int MIN_TAG_SIGNALS = 2;

    private static final Pattern ADULT_NAME = Pattern.compile(
            "(\\b(milf|hentai|futa|porn|nsfw|sex|sexy|erotic|lewd|goon\\w*|ecchi|nude|naked|uncensored|waifus?|harem|boobs?|furry|hot girls?|succubus|panty|busty|butts|pretty girls|lust|fetish|kinks?|rape\\w*|creampie\\w*|cum|cumming|cumshot\\w*|bukkake|ahegao|oppai|tits|titties|titty|pussy|pussies|horny|sluts?|slutty|whores?|gangbang|orgy|orgies|nympho\\w*|yiff|onlyfans|stripper\\w*|netorare|ntr|incest|thicc|bimbo\\w*|cuck\\w*|dominatrix)\\b)|18\\+",
            Pattern.CASE_INSENSITIVE
    );
    private static final Pattern STRONG_TAG = Pattern.compile(
            "\\b(sex|sexy|sex-game|sex toys|nsfw|\\w*hentai|eroge|porn\\w*|lewd|ecchi|erotic|adult|adult-game|adult content|for-adults-only|boobs?|naked)\\b",
            Pattern.CASE_INSENSITIVE
    );
    private static final Pattern SAFE_TAG = Pattern.compile(
            "\\b(no sexual content|without sexual content)\\b",
            Pattern.CASE_INSENSITIVE
    );
    private static final Pattern ADULT_TERM = Pattern.compile(
            "sex|nud|porn|hentai|erot|nsfw|lewd|ecchi|fetish|kink|rape",
            Pattern.CASE_INSENSITIVE
    );
    private static final Set<String> WEAK_TAGS = Set.of("nudity", "sexual content");

    private AdultContent() {
    }

    public static boolean isAdultTerm(String value) {
        return value != null && (ADULT_TERM.matcher(value).find() || ADULT_NAME.matcher(value).find()
                || STRONG_TAG.matcher(value).find());
    }

    public static boolean isAdult(String name, List<String> tags) {
        if (name != null && ADULT_NAME.matcher(name).find()) {
            return true;
        }
        if (tags == null) {
            return false;
        }
        List<String> lowered = tags.stream()
                .filter(Objects::nonNull)
                .map(tag -> tag.toLowerCase(Locale.ROOT))
                .filter(tag -> !SAFE_TAG.matcher(tag).find())
                .distinct()
                .toList();
        long strong = lowered.stream()
                .filter(tag -> !WEAK_TAGS.contains(tag) && STRONG_TAG.matcher(tag).find())
                .count();
        boolean weak = lowered.stream().anyMatch(WEAK_TAGS::contains);
        return strong > 0 && strong + (weak ? 1 : 0) >= MIN_TAG_SIGNALS;
    }
}
