package jp.wolfx.mceew.format;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Only tokens in the administrator's template are expanded. Wire values are literal text. */
public final class PlaceholderRenderer {
    private static final Pattern TOKEN = Pattern.compile("%[a-z_]+%");

    private PlaceholderRenderer() {
    }

    public static String render(String template, String... replacements) {
        Matcher tokens = TOKEN.matcher(template);
        StringBuilder result = new StringBuilder();
        while (tokens.find()) {
            String token = tokens.group();
            for (int i = 0; i < replacements.length; i += 2) {
                if (token.equals(replacements[i])) {
                    tokens.appendReplacement(result, Matcher.quoteReplacement(replacements[i + 1]));
                    break;
                }
            }
        }
        return tokens.appendTail(result).toString();
    }
}
