package jp.wolfx.mceew;

import com.google.gson.JsonObject;
import java.time.ZonedDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;
import jp.wolfx.mceew.format.EarthquakeTimeFormatter;
import jp.wolfx.mceew.format.LegacyTextFormatter;
import jp.wolfx.mceew.format.PlaceholderRenderer;
import jp.wolfx.mceew.message.WolfxFields;

/** Immutable No1 reports, atomically published to command and notification threads. */
final class EarthquakeInfoCache {
    static final String NOT_AVAILABLE = "[MCEEW] Earthquake information is not available yet.";
    private static final Pattern MD5_PATTERN = Pattern.compile("[0-9a-fA-F]{32}");

    private final Slot<JmaSnapshot> jma = new Slot<>();
    private final Slot<CencSnapshot> cenc = new Slot<>();

    enum UpdateResult {
        FIRST_VALUE, UNCHANGED, CHANGED, BELOW_MINIMUM
    }

    private static final class Slot<T extends Snapshot> {
        private final Map<String, Head<T>> recentHeads = new LinkedHashMap<>();
        private volatile T current;

        synchronized UpdateResult update(T next, boolean meetsMinimum) {
            if (!MD5_PATTERN.matcher(next.md5).matches()) {
                throw new IllegalArgumentException("Invalid earthquake list md5");
            }
            T old = current;
            if (old != null && old.md5.equalsIgnoreCase(next.md5)) return UpdateResult.UNCHANGED;
            // CENC lists are ordered by publication. Legacy rows carry only the origin time.
            if (old != null && !next.reportTime.isEmpty() && !old.reportTime.isEmpty()
                    && next.reportTime.compareTo(old.reportTime) < 0) {
                return UpdateResult.UNCHANGED;
            }

            Head<T> seen = recentHeads.remove(next.identity());
            UpdateResult result = classify(old, next, seen);
            boolean admitted = seen != null && seen.admitted;
            if (result == UpdateResult.CHANGED) {
                admitted |= meetsMinimum;
                if (!admitted) result = UpdateResult.BELOW_MINIMUM;
            }
            recentHeads.put(next.identity(), new Head<>(next, admitted));
            if (recentHeads.size() > 50) {
                recentHeads.remove(recentHeads.keySet().iterator().next());
            }
            current = next;
            return result;
        }

        private UpdateResult classify(T old, T next, Head<T> seen) {
            if (old == null) return UpdateResult.FIRST_VALUE;
            if (next instanceof JmaSnapshot && !old.identity().equals(next.identity())) {
                // An older JMA event can regain No1 when a newer event is withdrawn.
                int order = next.rawTime.compareTo(old.rawTime);
                if (order < 0 || (order == 0 && !old.eventId.isEmpty() && !next.eventId.isEmpty()
                        && next.eventId.compareTo(old.eventId) < 0)) {
                    return UpdateResult.UNCHANGED;
                }
            }
            return seen != null && seen.snapshot.reportValues().equals(next.reportValues())
                    ? UpdateResult.UNCHANGED : UpdateResult.CHANGED;
        }
    }

    private static final class Head<T extends Snapshot> {
        final T snapshot;
        final boolean admitted;

        Head(T snapshot, boolean admitted) {
            this.snapshot = snapshot;
            this.admitted = admitted;
        }
    }

    JmaSnapshot getJma() {
        return jma.current;
    }

    CencSnapshot getCenc() {
        return cenc.current;
    }

    UpdateResult updateJma(JmaSnapshot snapshot, boolean meetsMinimum) {
        return jma.update(snapshot, meetsMinimum);
    }

    UpdateResult updateCenc(CencSnapshot snapshot, boolean meetsMinimum) {
        return cenc.update(snapshot, meetsMinimum);
    }

    abstract static class Snapshot {
        final String md5;
        final String eventId;
        final String rawTime;
        final String reportTime;
        final String defaultFormat;
        final ZonedDateTime origin;
        final ZonedDateTime issued;
        final String region;
        final String magnitude;
        final String latitude;
        final String longitude;
        final String depth;
        final String intensity;
        final String displayIntensity;

        Snapshot(JsonObject data, JsonObject row, String outputFormat, boolean jma) {
            md5 = WolfxFields.text(data, "md5");
            eventId = WolfxFields.knownText(row, "EventID");
            String full = WolfxFields.knownText(row, "time_full");
            rawTime = jma && !full.isEmpty() ? full : WolfxFields.knownText(row, "time");
            if (rawTime.isEmpty() && eventId.isEmpty()) {
                throw new IllegalArgumentException("Earthquake list head has no event or time");
            }
            reportTime = jma ? "" : WolfxFields.knownText(row, "ReportTime");
            issued = reportTime.isEmpty() ? null
                    : EarthquakeTimeFormatter.parse(reportTime, EarthquakeTimeFormatter.CHINA_TIME)
                            .atZone(ZoneId.of("Asia/Shanghai"));
            defaultFormat = outputFormat;
            if (rawTime.isEmpty()) {
                origin = null;
            } else if (jma && rawTime.length() == 16) {
                EarthquakeTimeFormatter.parse(rawTime, "yyyy/MM/dd HH:mm");
                origin = null;
            } else {
                origin = EarthquakeTimeFormatter.parse(rawTime,
                        jma ? EarthquakeTimeFormatter.JMA_TIME : EarthquakeTimeFormatter.CHINA_TIME)
                        .atZone(ZoneId.of(jma ? "Asia/Tokyo" : "Asia/Shanghai"));
            }
            String location = WolfxFields.text(row, "location");
            region = !jma && WolfxFields.isUnknown(location)
                    ? WolfxFields.optionalString(row, "placeName") : location;
            magnitude = WolfxFields.text(row, "magnitude");
            latitude = WolfxFields.text(row, "latitude");
            longitude = WolfxFields.text(row, "longitude");
            String reportedDepth = LegacyTextFormatter.depthKilometers(WolfxFields.text(row, "depth"));
            // JMA earthquake information encodes depth categories at the two endpoints.
            if (jma && "0km".equals(reportedDepth)) depth = "ごく浅い";
            else if (jma && "700km".equals(reportedDepth)) depth = "700km以上";
            else depth = reportedDepth;
            intensity = WolfxFields.text(row, jma ? "shindo" : "intensity");
            displayIntensity = jma ? LegacyTextFormatter.shindo(intensity) : LegacyTextFormatter.intensity(intensity);
        }

        String displayTime(String outputFormat) {
            if (origin != null) return origin.format(DateTimeFormatter.ofPattern(outputFormat));
            return rawTime.isEmpty() ? "不明" : rawTime;
        }

        String format(String template) {
            return format(template, defaultFormat);
        }

        String identity() {
            return eventId.isEmpty() ? rawTime : eventId;
        }

        abstract List<String> reportValues();
        abstract String format(String template, String outputFormat);
    }

    static final class JmaSnapshot extends Snapshot {
        final String title;
        final String info;
        final String maxLpgm;

        JmaSnapshot(JsonObject data, JsonObject row, String outputFormat) {
            super(data, row, outputFormat, true);
            String heading = WolfxFields.optionalString(row, "Title");
            title = WolfxFields.isUnknown(heading) ? "地震情報" : heading;
            info = WolfxFields.text(row, "info");
            String level = WolfxFields.text(row, "max_lpgm");
            maxLpgm = level.matches("[0-4]") ? level : "";
        }

        @Override
        List<String> reportValues() {
            return List.of(identity(), rawTime, region, magnitude, depth, latitude, longitude,
                    displayIntensity, title, info, maxLpgm);
        }

        @Override
        String format(String template) {
            return render(template, defaultFormat, LegacyTextFormatter.excerpt(info, 60, "全文 /eew info jma"));
        }

        // Explicit /eew info queries use the administrator's current time format and the full comment.
        @Override
        String format(String template, String outputFormat) {
            return render(template, outputFormat, info);
        }

        private String render(String template, String outputFormat, String summary) {
            return PlaceholderRenderer.render(template,
                    "%event_id%", eventId, "%origin_time%", displayTime(outputFormat), "%region%", region,
                    "%region_summary%", LegacyTextFormatter.compact(region, 24), "%info_summary%", summary,
                    "%coordinates%", LegacyTextFormatter.coordinates(latitude, longitude),
                    "%depth_separator%", LegacyTextFormatter.depthSeparator(magnitude, depth),
                    "%mag%", magnitude, "%depth%", depth, "%lat%", latitude, "%lon%", longitude,
                    "%shindo%", displayIntensity, "%report_title%", title, "%info%", info, "%max_lpgm%", maxLpgm);
        }
    }

    static final class CencSnapshot extends Snapshot {
        final String type;

        CencSnapshot(JsonObject data, JsonObject row, String outputFormat) {
            super(data, row, outputFormat, false);
            String kind = WolfxFields.text(row, "type");
            switch (kind) {
                case "reviewed": case "正式测定": type = "正式测定"; break;
                case "automatic": case "自动测定": type = "自动测定"; break;
                default: type = "";
            }
        }

        @Override
        List<String> reportValues() {
            return List.of(identity(), rawTime, region, magnitude, depth, latitude, longitude,
                    displayIntensity, type, reportTime);
        }

        @Override
        String format(String template, String outputFormat) {
            return PlaceholderRenderer.render(template,
                    "%event_id%", eventId, "%flag%", type, "%report_time%", reportTime,
                    "%issued_time%", issued == null ? "" : issued.format(DateTimeFormatter.ofPattern(outputFormat)),
                    "%region_summary%", LegacyTextFormatter.compact(region, 24),
                    "%coordinates%", LegacyTextFormatter.coordinates(latitude, longitude),
                    "%depth_separator%", LegacyTextFormatter.depthSeparator(magnitude, depth),
                    "%origin_time%", displayTime(outputFormat), "%region%", region, "%mag%", magnitude,
                    "%depth%", depth, "%lat%", latitude, "%lon%", longitude, "%shindo%", displayIntensity);
        }
    }
}
