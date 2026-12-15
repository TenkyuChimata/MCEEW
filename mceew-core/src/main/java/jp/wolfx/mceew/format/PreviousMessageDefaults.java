package jp.wolfx.mceew.format;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

/**
 * Exact message and time-format defaults shipped through 2.10.0.
 * Proxy paths include the edition because their released CWA messages differ.
 * Bukkit v10 has a distinct namespace so older customizations are preserved.
 */
public final class PreviousMessageDefaults {
    private static final Map<String, Set<String>> VALUES = load();

    private PreviousMessageDefaults() {
    }

    public static boolean matches(String path, Object configured) {
        Set<String> old = VALUES.get(path);
        return old != null && old.contains(configured);
    }

    public static boolean matches210(String path, Object configured) {
        return matches("v10." + path, configured);
    }

    private static Map<String, Set<String>> load() {
        Map<String, Set<String>> result = new HashMap<>();
        try (InputStream stream = PreviousMessageDefaults.class.getResourceAsStream(
                "/jp/wolfx/mceew/previous-message-defaults.json")) {
            if (stream == null) throw new IllegalStateException("Missing previous message defaults");
            InputStreamReader reader = new InputStreamReader(stream, StandardCharsets.UTF_8);
            for (JsonElement entry : JsonParser.parseReader(reader).getAsJsonArray()) {
                JsonObject setting = entry.getAsJsonObject();
                String value = setting.get("value").getAsString();
                for (JsonElement path : setting.getAsJsonArray("paths")) {
                    result.computeIfAbsent(path.getAsString(), key -> new HashSet<>()).add(value);
                }
            }
        } catch (IOException error) {
            throw new IllegalStateException("Cannot read previous message defaults", error);
        }
        return result;
    }
}
