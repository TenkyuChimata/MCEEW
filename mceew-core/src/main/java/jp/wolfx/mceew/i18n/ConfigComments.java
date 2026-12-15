package jp.wolfx.mceew.i18n;

import java.util.BitSet;
import java.util.HashMap;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Translates only complete, known comments. Never serialize YAML for a language change. */
public final class ConfigComments {
    private static final Map<String, String> KEYS = new HashMap<>();
    private static final Pattern LINE = Pattern.compile("(?m)^.*$");

    static {
        for (Language language : Language.values()) {
            language.comments.forEach((key, value) -> KEYS.put((String) value, (String) key));
        }
    }

    private final BitSet continuationLines = new BitSet();

    // The platform's YAML parser identifies block scalars and multiline quoted strings.
    // A literal "# ..." inside an administrator's template is data, even at the start of a line.
    public void protectScalar(int firstLine, int lastLine, int endColumn) {
        if (lastLine > firstLine) {
            continuationLines.set(firstLine, endColumn == 0 ? lastLine : lastLine + 1);
        }
    }

    public String localize(String yaml, Language language) {
        return localize(yaml, language, Map.of());
    }

    public String localize(String yaml, Language language, Map<String, String> revisedKeys) {
        Matcher lines = LINE.matcher(yaml);
        int index = 0;
        StringBuilder output = new StringBuilder();
        while (lines.find()) {
            if (continuationLines.get(index++)) continue;
            String line = lines.group();
            int hash = line.indexOf('#');
            if (hash < 0 || hash > 0 && !Character.isWhitespace(line.charAt(hash - 1))) continue;
            String comment = line.substring(hash + 1).trim();
            String key = KEYS.get(comment);
            if (key == null) continue;
            String translated = comment(language, revisedKeys.getOrDefault(key, key));
            if (translated.equals(comment)) continue;
            int start = line.indexOf(comment, hash + 1);
            lines.appendReplacement(output, Matcher.quoteReplacement(
                    line.substring(0, start) + translated + line.substring(start + comment.length())));
        }
        return lines.appendTail(output).toString();
    }

    public static boolean isBundled(String text) {
        return KEYS.containsKey(text);
    }

    public static String comment(Language language, String key) {
        return language.comments.getProperty(key, Language.EN.comments.getProperty(key));
    }
}
