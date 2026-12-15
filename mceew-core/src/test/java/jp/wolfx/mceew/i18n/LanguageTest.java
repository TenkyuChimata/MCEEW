package jp.wolfx.mceew.i18n;

import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Properties;
import java.util.Set;
import java.util.regex.MatchResult;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class LanguageTest {
    @Test
    void autoUsesTheServerLocaleAndGivesScriptPriorityOverRegion() {
        assertEquals(Language.detect(Locale.getDefault()), Language.resolve("auto"));
        for (String tag : List.of("en-GB", "fr-FR", "und", "ko-KR", "de-JP")) {
            assertEquals(Language.EN, Language.detect(Locale.forLanguageTag(tag)), tag);
        }
        assertEquals(Language.JA, Language.detect(Locale.JAPANESE));
        for (String tag : List.of("zh", "zh-CN", "zh-SG", "zh-Hans-HK")) {
            assertEquals(Language.ZH_CN, Language.detect(Locale.forLanguageTag(tag)), tag);
        }
        for (String tag : List.of("zh-TW", "zh-HK", "zh-MO", "zh-Hant", "zh-Hant-CN")) {
            assertEquals(Language.ZH_TW, Language.detect(Locale.forLanguageTag(tag)), tag);
        }
    }

    @Test
    void explicitSelectionRequiresASupportedString() {
        for (Language language : Language.values()) {
            assertEquals(language, Language.resolve(language.tag()));
        }
        assertThrows(IllegalArgumentException.class, () -> Language.resolve(null));
        for (Object invalid : List.of("de", "zh", 1, false, "", List.of("ja"))) {
            assertThrows(IllegalArgumentException.class, () -> Language.resolve(invalid));
        }
    }

    @Test
    void everyTranslationHasTheEnglishKeysAndPlaceholders() throws IOException {
        for (String bundle : List.of("messages", "comments")) {
            Properties english = read(bundle, Language.EN);
            for (Language language : Language.values()) {
                Properties localized = read(bundle, language);
                assertEquals(english.keySet(), localized.keySet());
                for (String key : english.stringPropertyNames()) {
                    String value = localized.getProperty(key);
                    assertFalse(value.isBlank(), key);
                    assertEquals(tokens(english.getProperty(key)), tokens(value), language + ": " + key);
                    if ("comments".equals(bundle)) {
                        String comment = "  # " + value;
                        assertEquals("  # " + english.getProperty(key),
                                new ConfigComments().localize(comment, Language.EN), key);
                    }
                }
            }
        }
    }

    @Test
    void menusKeepIdenticalCommandSyntaxAndDistinctTranslations() {
        for (CommandHelp menu : CommandHelp.values()) {
            Set<String> descriptions = new HashSet<>();
            for (Language language : Language.values()) {
                StringBuilder text = new StringBuilder();
                menu.send(language, line -> {
                    assertTrue(line.startsWith("§a[MCEEW] §3/eew"));
                    assertFalse(line.contains(" - help."));
                    text.append(line);
                });
                assertTrue(descriptions.add(text.toString()), menu + " " + language);
            }
        }
    }

    private static List<String> tokens(String value) {
        return Pattern.compile("%[a-z_]+%|%s|/eew|\\[product\\]").matcher(value).results()
                .map(MatchResult::group).sorted().collect(Collectors.toList());
    }

    private static Properties read(String bundle, Language language) throws IOException {
        Properties properties = new Properties();
        String path = bundle + "-" + language.tag() + ".properties";
        try (InputStream file = Language.class.getResourceAsStream(path)) {
            assertNotNull(file, path);
            properties.load(new InputStreamReader(file, StandardCharsets.UTF_8));
        }
        return properties;
    }
}
