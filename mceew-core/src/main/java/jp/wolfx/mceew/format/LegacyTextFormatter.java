package jp.wolfx.mceew.format;

import java.util.Objects;
import java.util.regex.Pattern;
import jp.wolfx.mceew.message.WolfxFields;

/**
 * Preserves MCEEW's existing legacy Minecraft display transformations.
 */
public final class LegacyTextFormatter {
    private static final Pattern NUMBER = Pattern.compile("[+-]?(?:\\d+(?:\\.\\d*)?|\\.\\d+)(?:[eE][+-]?\\d+)?");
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

    public static String depthKilometers(String depth) {
        if (!hasDisplayValue(depth)) return "不明";
        return NUMBER.matcher(depth).matches() ? depth + "km" : depth;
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
        if (Objects.equals(shindo, "1")) {
            return SHINDO_COLORS[1] + shindo;
        } else if (Objects.equals(shindo, "2")) {
            return SHINDO_COLORS[2] + shindo;
        } else if (Objects.equals(shindo, "3")) {
            return SHINDO_COLORS[3] + shindo;
        } else if (Objects.equals(shindo, "4")) {
            return SHINDO_COLORS[4] + shindo;
        } else if (Objects.equals(shindo, "5弱") || Objects.equals(shindo, "5-")) {
            return SHINDO_COLORS[5] + shindo;
        } else if (Objects.equals(shindo, "5強") || Objects.equals(shindo, "5+")) {
            return SHINDO_COLORS[6] + shindo;
        } else if (Objects.equals(shindo, "6弱") || Objects.equals(shindo, "6-")) {
            return SHINDO_COLORS[7] + shindo;
        } else if (Objects.equals(shindo, "6強") || Objects.equals(shindo, "6+")) {
            return SHINDO_COLORS[8] + shindo;
        } else if (Objects.equals(shindo, "7")) {
            return SHINDO_COLORS[9] + shindo;
        } else {
            return SHINDO_COLORS[0] + shindo;
        }
    }

    public static String intensity(String intensity) {
        if (intensity == null || !NUMBER.matcher(intensity).matches()) {
            return INTENSITY_COLORS[0] + "不明";
        }
        float value = Float.parseFloat(intensity);
        if (value < 0 || value > 12) return INTENSITY_COLORS[0] + "不明";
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
