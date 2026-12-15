package jp.wolfx.mceew.jma;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.TreeMap;
import java.util.stream.Collectors;
import jp.wolfx.mceew.i18n.Language;

import static jp.wolfx.mceew.jma.JmaReport.*;

/** VTSE41 forecast areas and report-local wave descriptions. Never mix a measurement with a forecast. */
final class TsunamiAreas {
    enum Level {
        NONE("津波なし"), CLEARED("解除"), FORECAST("津波予報"), ADVISORY("津波注意報"),
        WARNING("津波警報"), MAJOR_WARNING("大津波警報");

        final String label;
        Level(String label) { this.label = label; }

        static Level read(JsonObject area) {
            switch (text(area, "level")) {
                case "major_warning": return MAJOR_WARNING;
                case "warning": return WARNING;
                case "advisory": return ADVISORY;
                case "forecast": return FORECAST;
                case "cleared": return CLEARED;
                case "none": return NONE;
                default: return null;
            }
        }
    }

    private final List<JsonObject> areas;
    private final Map<String, Level> levels = new TreeMap<>();

    TsunamiAreas(JsonObject data) {
        areas = objects(data, "areas");
        areas.removeIf(area -> Level.read(area) == null);
        areas.sort(Comparator.comparing(Level::read).reversed().thenComparing(TsunamiAreas::key));
        for (JsonObject area : areas) levels.put(key(area), Level.read(area));
    }

    private static String key(JsonObject area) {
        String code = text(area, "code");
        return code.isEmpty() ? text(area, "name") : code;
    }

    Level highest() { return areas.isEmpty() ? null : Level.read(areas.get(0)); }

    boolean sameLevels(TsunamiAreas other) { return levels.equals(other.levels); }

    boolean sameWaves(TsunamiAreas other) {
        if (areas.size() != other.areas.size()) return false;
        for (int i = 0; i < areas.size(); i++) {
            for (String key : List.of("firstWave", "maxWave")) {
                JsonObject wave = object(areas.get(i), key);
                JsonObject before = object(other.areas.get(i), key);
                if (!description(wave).equals(description(before))
                        || !Objects.equals(instant(wave, "time"), instant(before, "time"))) return false;
            }
        }
        return true;
    }

    boolean raised(TsunamiAreas old, Level minimum) {
        for (Map.Entry<String, Level> area : levels.entrySet()) {
            Level before = old.levels.getOrDefault(area.getKey(), Level.NONE);
            if (area.getValue().compareTo(minimum) >= 0 && area.getValue().compareTo(before) > 0) return true;
        }
        return false;
    }

    String changes(TsunamiAreas old) {
        List<String> changed = new ArrayList<>();
        for (JsonObject area : areas) {
            Level level = Level.read(area);
            Level before = old.levels.get(key(area));
            if (before == level || text(area, "name").isEmpty()) continue;
            String transition = before == null ? level.label : before.label + "→" + level.label;
            changed.add(text(area, "name") + " " + transition);
        }
        return few(changed, 2);
    }

    void describe(JmaBulletin.Builder notice, String pattern) {
        Map<Level, List<String>> groups = new LinkedHashMap<>();
        for (JsonObject area : areas) {
            String name = text(area, "name");
            if (!name.isEmpty()) groups.computeIfAbsent(Level.read(area), level -> new ArrayList<>()).add(name);
        }
        List<String> summaries = new ArrayList<>();
        List<String> full = new ArrayList<>();
        List<String> otherLevels = new ArrayList<>();
        groups.forEach((level, names) -> {
            summaries.add(level.label + " " + few(names, 2));
            full.add(level.label + " " + String.join("・", names));
            if (level != highest()) otherLevels.add(level.label + " " + names.size());
        });
        notice.put("areas", String.join(" ／ ", summaries));
        notice.put("all_areas", String.join(" ／ ", full));
        notice.put("other_levels", String.join("　", otherLevels));
        List<String> primary = groups.get(highest());
        if (primary != null) {
            notice.put("primary_areas", few(primary, 2));
            notice.put("screen_area", primary.get(0) + (primary.size() > 1 ? " ほか" : ""));
        }
        notice.put("first_wave", representativeWave("firstWave", pattern))
                .put("forecast_height", representativeWave("maxWave", pattern))
                .put("station", stationForecast(areas, pattern));
    }

    private String representativeWave(String field, String pattern) {
        Level highest = highest();
        for (JsonObject area : areas) {
            if (Level.read(area) != highest) break;
            String value = wave(object(area, field), pattern);
            if (!value.isEmpty()) return named(text(area, "name"), value);
        }
        return "";
    }

    static String stationForecast(List<JsonObject> areas, String pattern) {
        for (JsonObject area : areas) {
            for (JsonObject station : objects(area, "stations")) {
                String first = wave(object(station, "firstWave"), pattern);
                String maximum = wave(object(station, "maxWave"), pattern);
                String highTide = format(instant(station, "highTide"), pattern);
                String detail = join(first.isEmpty() ? "" : "第１波 " + first,
                        maximum.isEmpty() ? "" : "予想最大波 " + maximum,
                        highTide.isEmpty() ? "" : "満潮 " + highTide + " JST");
                if (!detail.isEmpty()) return named(text(station, "name"), detail);
            }
        }
        return "";
    }

    /** One representative station or coastal estimate, retaining its own name, qualifiers and time. */
    static void sample(List<JsonObject> areas, String pattern, JmaBulletin.Builder notice, String field,
                       Language language) {
        String best = "";
        String firstWave = "";
        int bestPriority = -1;
        for (JsonObject area : areas) {
            List<JsonObject> sites = objects(area, "stations");
            sites.add(area); // Coastal estimates can carry their own waves alongside station entries.
            for (JsonObject site : sites) {
                JsonObject maximum = object(site, "maxWave");
                String value = wave(maximum, pattern);
                int priority = "重要".equals(text(maximum, "condition")) ? 3
                        : maximum.has("text") || maximum.has("height") ? 2 : 1;
                if (value.isEmpty()) {
                    value = wave(object(site, "firstWave"), pattern);
                    if (value.isEmpty()) continue;
                    value = language.text("tsunami.firstWave", value);
                    priority = 0;
                } else {
                    value = language.text("tsunami.maxWave", value);
                }
                if (priority > bestPriority) {
                    best = named(text(site, "name"), value);
                    firstWave = named(text(site, "name"), wave(object(site, "firstWave"), pattern));
                    bestPriority = priority;
                }
            }
        }
        notice.put(field, best).put(field + "_first_wave", firstWave);
    }

    private static String wave(JsonObject wave, String pattern) {
        String at = format(instant(wave, "time"), pattern);
        return join(description(wave), at.isEmpty() ? "" : at + " JST");
    }

    private static String description(JsonObject wave) {
        String height = text(wave, "text");
        String qualifier = text(wave, "heightCondition");
        String condition = text(wave, "condition");
        JsonElement metres = wave.get("height");
        if (height.isEmpty() && metres != null && metres.isJsonPrimitive()
                && metres.getAsJsonPrimitive().isNumber() && !"不明".equals(qualifier)
                && !qualitative(qualifier) && !qualitative(condition)) {
            height = metres.getAsString() + "m";
        }
        if (!qualifier.isEmpty() && !"不明".equals(qualifier) && !height.contains(qualifier)) height += qualifier;
        if ("重要".equals(condition)) condition = ""; // priority marker, not a height
        return join(height, condition, text(wave, "initial"));
    }

    private static boolean qualitative(String value) {
        return "巨大".equals(value) || "高い".equals(value);
    }

    private static String few(List<String> names, int limit) {
        String first = names.stream().limit(limit).collect(Collectors.joining("・"));
        return names.size() > limit ? first + " ほか" + (names.size() - limit) + "区域" : first;
    }

    private static String named(String name, String value) {
        return value.isEmpty() ? "" : join(name, value);
    }

    private static String join(String... parts) {
        return java.util.Arrays.stream(parts).filter(part -> !part.isEmpty()).collect(Collectors.joining(" "));
    }
}
