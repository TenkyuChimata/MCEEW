package jp.wolfx.mceew.bungeecord;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;

import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.yaml.snakeyaml.LoaderOptions;
import org.yaml.snakeyaml.Yaml;
import org.yaml.snakeyaml.constructor.SafeConstructor;

class BungeeMetadataTest {
    @Test
    void metadataUsesExpectedMainAndMavenVersion() throws Exception {
        Map<?, ?> metadata = metadata();

        assertEquals("MCEEW", metadata.get("name"));
        assertEquals("jp.wolfx.mceew.bungeecord.MCEEWBungeeCord", metadata.get("main"));
        assertEquals(System.getProperty("mceew.project.version"), metadata.get("version"));
        assertEquals("TenkyuChimata", metadata.get("author"));
        assertEquals("Minecraft Earthquake Early Warning", metadata.get("description"));
        assertFalse(metadata.containsKey("permission"));
        assertFalse(metadata.containsKey("depends"));
        assertFalse(metadata.containsKey("softDepends"));
    }

    private Map<?, ?> metadata() throws IOException {
        try (InputStream input = getClass().getClassLoader().getResourceAsStream("bungee.yml")) {
            assertNotNull(input);
            LoaderOptions options = new LoaderOptions();
            options.setAllowDuplicateKeys(false);
            Object value = new Yaml(new SafeConstructor(options)).load(
                    new InputStreamReader(input, StandardCharsets.UTF_8));
            return (Map<?, ?>) value;
        }
    }
}
