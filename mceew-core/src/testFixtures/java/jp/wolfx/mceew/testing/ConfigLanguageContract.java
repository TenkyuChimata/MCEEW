package jp.wolfx.mceew.testing;

import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import jp.wolfx.mceew.i18n.ConfigComments;
import jp.wolfx.mceew.i18n.Language;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Exercise the on-disk configuration through each platform's real loader. */
public interface ConfigLanguageContract {
    Language loadLanguage(Path directory) throws Exception;

    @Test
    default void generatedFileAndLanguageChangesTouchOnlyBundledComments(@TempDir Path directory) throws Exception {
        Path file = directory.resolve("config.yml");
        String bundled;
        try (InputStream input = getClass().getResourceAsStream("/config.yml")) {
            assertNotNull(input);
            bundled = new String(input.readAllBytes(), StandardCharsets.UTF_8);
        }
        assertTrue(bundled.contains("\nlanguage: auto\n"));
        Language automatic = Language.resolve("auto");
        assertEquals(automatic, loadLanguage(directory));
        String generated = Files.readString(file);
        assertEquals(bundled, new ConfigComments().localize(generated, Language.EN));
        assertTrue(generated.contains(ConfigComments.comment(automatic, "language")));

        String custom = "# My server 🐈\nmy_setting: |\n  # Date-time format\n  literal %flag%\n"
                + "custom: 'custom value # Date-time format' # Personal note\n";
        String original = (bundled.replace("yyyy-MM-dd HH:mm:ss", "MM/dd HH:mm") + "\n" + custom)
                .replace("\n", "\r\n");
        String yaml = original;
        String previous = "auto";
        for (Language language : Language.values()) {
            Files.writeString(file, yaml.replace("language: " + previous, "language: " + language.tag()));
            assertEquals(language, loadLanguage(directory));
            yaml = Files.readString(file);
            assertTrue(yaml.contains("# " + ConfigComments.comment(language, "language")));
            assertTrue(yaml.contains("# " + ConfigComments.comment(language, "minimum.jma")));
            assertTrue(yaml.endsWith(custom.replace("\n", "\r\n")));
            assertEquals(original.replace("language: auto", "language: " + language.tag()),
                    new ConfigComments().localize(yaml, Language.EN));
            assertEquals(language, loadLanguage(directory));
            assertEquals(yaml, Files.readString(file));
            previous = language.tag();
        }
    }

    @Test
    default void invalidLanguageLeavesTheFileIntact(@TempDir Path directory) throws Exception {
        Path file = directory.resolve("config.yml");
        loadLanguage(directory);
        String yaml = Files.readString(file);
        for (String value : new String[]{"null", "42", "true", "[en]", "fr", "''"}) {
            String invalid = yaml.replace("language: auto", "language: " + value);
            Files.writeString(file, invalid);
            Exception error = assertThrows(Exception.class, () -> loadLanguage(directory));
            assertTrue(error.getMessage().contains("language"), error.toString());
            assertEquals(invalid, Files.readString(file));
        }
    }

    interface Proxy extends ConfigLanguageContract {
        @Test
        default void migratesVersionOneWithoutReserializingUserSettings(@TempDir Path directory) throws Exception {
            Path file = directory.resolve("config.yml");
            String header = "\ufeff# Local settings 🐱\r\n--- &root\r\nplatform_config_version: 1\r\n";
            String settings = "global: {enabled: false}\r\ntargets: {default: {mode: none}, sources: {}}\r\n"
                    + "groups: {}\r\nservers: {}\r\nnotifications:\r\n  sources:\r\n    jma_alert:\r\n"
                    + "      title: ' %region% ' # server\r\n";
            Files.writeString(file, header + settings);
            assertEquals(Language.resolve("auto"), loadLanguage(directory));
            String updated = Files.readString(file);
            assertTrue(updated.contains("language: auto\r\n"));
            assertTrue(updated.startsWith(header));
            assertTrue(updated.endsWith(settings));
            loadLanguage(directory);
            assertEquals(updated, Files.readString(file));
        }

        @Test
        default void handlesFlowMappingsAndValidatesBeforeWriting(@TempDir Path directory) throws Exception {
            Path file = directory.resolve("config.yml");
            String yaml = "!!map {platform_config_version: 1, global: {}, targets: {default: {mode: none}, sources: {}}, "
                    + "groups: {}, servers: {}}";
            String invalid = yaml.replace("mode: none", "mode: invalid");
            Files.writeString(file, invalid);
            assertThrows(Exception.class, () -> loadLanguage(directory));
            assertEquals(invalid, Files.readString(file));
            Files.writeString(file, yaml);
            assertEquals(Language.resolve("auto"), loadLanguage(directory));
            assertEquals(yaml.replace("platform_config_version", "language: auto, platform_config_version"),
                    Files.readString(file));
        }
    }
}
