package com.endgame.endgameapi.repository;

import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public final class GameNames {

    private static final Map<String, String> ROMAN = Map.of(
            "ii", "2", "iii", "3", "iv", "4", "v", "5", "vi", "6",
            "vii", "7", "viii", "8", "ix", "9", "x", "10");
    private static final Pattern ROMAN_TOKEN = Pattern.compile("\\b(viii|vii|iii|vi|iv|ix|ii|v|x)\\b");
    private static final Pattern NON_ALNUM = Pattern.compile("[^a-z0-9]");
    private static final Pattern NON_LETTER = Pattern.compile("[^a-z]");
    private static final String ROMAN_CHARS = "ⅠⅡⅢⅣⅤⅥⅦⅧⅨⅰⅱⅲⅳⅴⅵⅶⅷⅸ";
    private static final String ROMAN_DIGITS = "123456789123456789";
    private static final int MIN_LETTERS = 3;

    public static final String KEY_SQL = keySql();

    private GameNames() {
    }

    public static String key(String name) {
        if (name == null) {
            return null;
        }
        StringBuilder digits = new StringBuilder(name.length());
        for (char c : name.toCharArray()) {
            int index = ROMAN_CHARS.indexOf(c);
            digits.append(index >= 0 ? ROMAN_DIGITS.charAt(index) : c);
        }
        Matcher matcher = ROMAN_TOKEN.matcher(SearchText.fold(digits.toString()));
        StringBuilder converted = new StringBuilder();
        while (matcher.find()) {
            matcher.appendReplacement(converted, ROMAN.get(matcher.group(1)));
        }
        matcher.appendTail(converted);
        String key = NON_ALNUM.matcher(converted).replaceAll("");
        return NON_LETTER.matcher(key).replaceAll("").length() >= MIN_LETTERS ? key : "";
    }

    private static String keySql() {
        String folded = "translate(lower(translate(name, '" + ROMAN_CHARS + "', '" + ROMAN_DIGITS + "')), '"
                + SearchText.ACCENTED + "', '" + SearchText.PLAIN + "')";
        String key = "regexp_replace(" + romanSql(folded) + ", '[^a-z0-9]', '', 'g')";
        return "CASE WHEN length(regexp_replace(" + key + ", '[^a-z]', '', 'g')) >= " + MIN_LETTERS
                + " THEN " + key + " ELSE '' END";
    }

    private static String romanSql(String expression) {
        String result = expression;
        for (String[] pair : new String[][]{
                {"viii", "8"}, {"vii", "7"}, {"iii", "3"}, {"vi", "6"}, {"iv", "4"},
                {"ix", "9"}, {"ii", "2"}, {"v", "5"}, {"x", "10"}}) {
            result = "regexp_replace(" + result + ", '\\m" + pair[0] + "\\M', '" + pair[1] + "', 'g')";
        }
        return result;
    }
}
