package jp.wolfx.mceew.format;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Only tokens in the administrator's template are expanded. Wire values are literal text. */
public final class PlaceholderRenderer {
    private static final Pattern TOKEN = Pattern.compile("%[a-z_]+%");
    private static final Pattern PART = Pattern.compile("\\{\\?([^{}]*)\\}|%[a-z_]+%");

    private PlaceholderRenderer() {
    }

    public static String render(String template, String... replacements) {
        if (replacements.length == 0) return template;
        Matcher parts = PART.matcher(template);
        StringBuilder result = new StringBuilder();
        while (parts.find()) {
            String value = parts.group(1) == null
                    ? lookup(parts.group(), replacements)
                    : optional(parts.group(1), replacements);
            if (value != null) parts.appendReplacement(result, Matcher.quoteReplacement(value));
        }
        return parts.appendTail(result).toString();
    }

    // The label, units, separator and even the newline can belong to the optional field.
    private static String optional(String body, String[] replacements) {
        Matcher tokens = TOKEN.matcher(body);
        if (!tokens.find()) return null;
        StringBuilder result = new StringBuilder();
        do {
            String value = lookup(tokens.group(), replacements);
            if (!LegacyTextFormatter.hasDisplayValue(value)) return "";
            tokens.appendReplacement(result, Matcher.quoteReplacement(value));
        } while (tokens.find());
        return tokens.appendTail(result).toString();
    }

    private static String lookup(String token, String[] replacements) {
        for (int i = 0; i < replacements.length; i += 2) {
            if (token.equals(replacements[i])) return replacements[i + 1];
        }
        return null;
    }
}
