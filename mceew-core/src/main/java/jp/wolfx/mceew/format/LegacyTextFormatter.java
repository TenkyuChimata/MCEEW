package jp.wolfx.mceew.format;

import java.util.regex.Pattern;
import jp.wolfx.mceew.message.WolfxFields;

/**
 * Preserves MCEEW's existing legacy Minecraft display transformations.
 */
public final class LegacyTextFormatter {
    private static final Pattern NUMBER = Pattern.compile("[+-]?(?:\\d+(?:\\.\\d*)?|\\.\\d+)(?:[eE][+-]?\\d+)?");
    private static final Pattern COORDINATE = Pattern.compile("[+-]?\\d{1,3}(?:\\.\\d+)?");
    private static final Pattern SPACE = Pattern.compile("[\\s　]+");
    private static final String[] SHINDO_COLORS = {
            "§f", "§7", "§b", "§9", "§a", "§e", "§6", "§c", "§4", "§d"
    };
    private static final String[] INTENSITY_COLORS = {
            "§f", "§7", "§b", "§3", "§9", "§a", "§2",
            "§e", "§6", "§c", "§4", "§d", "§5"
    };

    private LegacyTextFormatter() {
    }

    public static String legacyColors(String value) {
        return value.replace("&", "§");
    }

    /** Short labels only. Never truncate an official statement in the middle of a sentence. */
    public static String compact(String value, int limit) {
        if (!hasDisplayValue(value)) return "";
        String line = SPACE.matcher(value).replaceAll(" ").trim();
        return line.codePointCount(0, line.length()) <= limit ? line
                : line.substring(0, line.offsetByCodePoints(0, limit - 1)) + "…";
    }

    /** Show complete sentences that fit, or a pointer to the unabridged report. */
    public static String excerpt(String value, int limit, String more) {
        if (!hasDisplayValue(value)) return "";
        String line = SPACE.matcher(value).replaceAll(" ").trim();
        if (line.length() <= limit) return line;
        int end = line.lastIndexOf('。', limit - 1 - (more.isEmpty() ? 0 : more.length() + 1));
        return end < 0 ? more : line.substring(0, end + 1) + (more.isEmpty() ? "" : " " + more);
    }

    public static String coordinates(String latitude, String longitude) {
        String lat = coordinate(latitude, 90, "N", "S");
        String lon = coordinate(longitude, 180, "E", "W");
        return lat.isEmpty() || lon.isEmpty() ? "" : lat + " " + lon;
    }

    private static String coordinate(String text, int limit, String positive, String negative) {
        if (text == null || !COORDINATE.matcher(text).matches()) return "";
        double value = Double.parseDouble(text);
        if (Math.abs(value) > limit) return "";
        String digits = text.startsWith("-") || text.startsWith("+") ? text.substring(1) : text;
        return digits + "°" + (value == 0 ? "" : value > 0 ? positive : negative);
    }

    public static String depthKilometers(String depth) {
        if (!hasDisplayValue(depth)) return "不明";
        return NUMBER.matcher(depth).matches() ? depth + "km" : depth;
    }

    /** Depth normally shares the magnitude line. Keep it off the preceding area or status line. */
    public static String depthSeparator(String magnitude, String depth) {
        if (!hasDisplayValue(depth)) return "";
        return hasDisplayValue(magnitude) ? "　" : "\n";
    }

    /** Values which make sense with a label or unit in an optional template section. */
    public static boolean hasDisplayValue(String value) {
        if (value == null) return false;
        int start = 0;
        while (start + 1 < value.length() && value.charAt(start) == '§') start += 2;
        String plain = value.substring(start).trim();
        return !WolfxFields.isUnknown(plain) && !"仮定値".equals(plain);
    }

    public static String shindo(String shindo) {
        if (!hasDisplayValue(shindo)) return SHINDO_COLORS[0] + "不明";
        int rank = WolfxFields.shindoRank(shindo);
        return rank < 0 ? SHINDO_COLORS[0] + "不明" : SHINDO_COLORS[rank] + shindo;
    }

    public static String intensity(String intensity) {
        if (intensity == null || !NUMBER.matcher(intensity).matches()) {
            return INTENSITY_COLORS[0] + "不明";
        }
        float value = Float.parseFloat(intensity);
        if (value < 1 || value > 12) return INTENSITY_COLORS[0] + "不明";
        return INTENSITY_COLORS[Math.round(value)] + intensity;
    }

    public static String jmaReportType(
            boolean training,
            boolean assumption,
            boolean finalReport,
            boolean cancelled
    ) {
        String type = "";
        if (training) {
            type = "訓練";
        } else if (assumption) {
            type = "仮定震源";
        }
        if (finalReport) {
            if (!type.isEmpty()) {
                type = type + " (最終報)";
            } else {
                type = "最終報";
            }
        }
        if (cancelled) {
            type = training ? "訓練 (取消)" : "取消";
        }
        return type;
    }

    public static String finalReportType(boolean finalReport) {
        return finalReport ? "最终报" : "";
    }
}
