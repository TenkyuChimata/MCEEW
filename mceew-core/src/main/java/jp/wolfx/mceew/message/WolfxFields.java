package jp.wolfx.mceew.message;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonPrimitive;
import java.math.BigDecimal;
import java.util.regex.Pattern;

/** Reads the numeric and string representations used by current and historical Wolfx feeds. */
public final class WolfxFields {
    private static final Pattern WHOLE_CLASS = Pattern.compile("[0-47](?:\\.0+)?");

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

    /** Ancillary labels may be absent without invalidating the bulletin. */
    public static String optionalString(JsonObject data, String key) {
        JsonElement value = data.get(key);
        return value != null && value.isJsonPrimitive() && value.getAsJsonPrimitive().isString()
                ? value.getAsString().trim() : "";
    }

    public static String knownText(JsonObject data, String key) {
        String value = text(data, key);
        return isUnknown(value) ? "" : value;
    }

    static String decimal(JsonObject data, String key) {
        String value = knownText(data, key);
        if (!value.isEmpty()) new BigDecimal(value);
        return value;
    }

    public static boolean isUnknown(String value) {
        if (value == null) return true;
        switch (value.trim()) {
            case "": case "-": case "--": case "---": case "—": case "-.-": case "///": case "//////":
            case "不明": case "未知": case "null":
                return true;
            default:
                return false;
        }
    }

    /** Ordered JMA/CWA class label in its own feed, or -1 for an unrecognized label. */
    public static int shindoRank(String value) {
        switch (value) {
            case "5弱": case "5-": return 5;
            case "5強": case "5强": case "5+": return 6;
            case "6弱": case "6-": return 7;
            case "6強": case "6强": case "6+": return 8;
            default:
                if (!WHOLE_CLASS.matcher(value).matches()) return -1;
                int level = value.charAt(0) - '0';
                return level == 7 ? 9 : level;
        }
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
