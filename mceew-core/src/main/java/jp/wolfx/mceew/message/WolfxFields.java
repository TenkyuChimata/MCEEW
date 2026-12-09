package jp.wolfx.mceew.message;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonPrimitive;
import java.math.BigDecimal;

/** Reads the numeric and string representations used by current and historical Wolfx feeds. */
public final class WolfxFields {
    private WolfxFields() {
    }

    public static String text(JsonObject data, String key) {
        JsonElement value = data.get(key);
        if (value == null || value.isJsonNull()) {
            return "";
        }
        JsonPrimitive primitive = value.getAsJsonPrimitive();
        if (primitive.isBoolean()) {
            throw new IllegalArgumentException("Expected text or number for " + key);
        }
        return primitive.getAsString().trim();
    }

    static String decimal(JsonObject data, String key) {
        String value = text(data, key);
        if (!value.isEmpty()) {
            new BigDecimal(value);
        }
        return value;
    }

    static boolean flag(JsonObject data, String key, boolean fallback) {
        JsonElement value = data.get(key);
        if (value == null || value.isJsonNull()) {
            return fallback;
        }
        String text = value.getAsJsonPrimitive().getAsString();
        if ("true".equalsIgnoreCase(text)) return true;
        if ("false".equalsIgnoreCase(text)) return false;
        throw new IllegalArgumentException("Invalid boolean for " + key);
    }
}
