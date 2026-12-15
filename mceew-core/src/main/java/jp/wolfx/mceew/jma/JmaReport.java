package jp.wolfx.mceew.jma;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import java.time.DateTimeException;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import jp.wolfx.mceew.i18n.Language;
import jp.wolfx.mceew.message.WolfxFields;

/** Identity and chronology of one official bulletin, independent of the enclosing cache digest. */
final class JmaReport {
    private static final ZoneId JST = ZoneId.of("Asia/Tokyo");
    final JsonObject data;
    final String product;
    final String id;
    final String status;
    final Instant time;
    final Instant issuedAt;

    private JmaReport(JsonObject data) {
        this.data = data;
        product = text(data, "product");
        id = text(data, "id");
        status = text(data, "status");
        time = instant(data, "time");
        issuedAt = instant(data, "issuedAt");
    }

    static JmaReport read(JsonObject data) {
        JmaReport report = new JmaReport(data);
        return report.id.isEmpty() || !List.of("issued", "corrected", "cancelled").contains(report.status)
                ? null : report;
    }

    boolean issuedAfter(Instant now) {
        return time != null && time.isAfter(now) || issuedAt != null && issuedAt.isAfter(now);
    }

    /** At equal publication times use transmission time, then explicit revision status.
     * Opaque IDs have no ordering. An ambiguous tie cannot supersede an accepted bulletin. */
    boolean newerThan(JmaReport old) {
        if (old == null) return true;
        Instant issued = time == null ? issuedAt : time;
        Instant previous = old.time == null ? old.issuedAt : old.time;
        if (issued != null && previous != null && !issued.equals(previous)) return issued.isAfter(previous);
        if (issued == null && !id.equals(old.id)) return false;
        if (issued != null && previous == null) return true;
        if (issuedAt != null && old.issuedAt != null && !issuedAt.equals(old.issuedAt)) {
            return issuedAt.isAfter(old.issuedAt);
        }
        return rank() > old.rank();
    }

    boolean sameRevision(JmaReport other) {
        return other != null && id.equals(other.id) && status.equals(other.status)
                && java.util.Objects.equals(time, other.time)
                && java.util.Objects.equals(issuedAt, other.issuedAt);
    }

    private int rank() {
        return "cancelled".equals(status) ? 2 : "corrected".equals(status) ? 1 : 0;
    }

    String action(Language language) {
        return language.text("report." + status);
    }

    void identify(JmaBulletin.Builder bulletin, String format) {
        bulletin.put("product", product).put("report_id", id).put("report_title", text(data, "title"))
                .put("report_time", format(time, format)).put("event_ids", String.join("・", strings(data, "eventIds")));
    }

    static String text(JsonObject object, String key) {
        return WolfxFields.optionalString(object, key);
    }

    static Instant instant(JsonObject object, String key) {
        String value = text(object, key);
        if (value.isEmpty()) return null;
        try {
            // Java 11's Instant parser accepts Z but rejects the equivalent RFC 3339 numeric offset.
            if (value.endsWith("Z") || value.endsWith("z")) return Instant.parse(value);
            return OffsetDateTime.parse(value).toInstant();
        } catch (DateTimeException invalid) {
            return null;
        }
    }

    static String format(Instant time, String pattern) {
        return time == null ? "" : DateTimeFormatter.ofPattern(pattern).withZone(JST).format(time);
    }

    static JsonObject object(JsonObject parent, String key) {
        JsonElement value = parent.get(key);
        return value != null && value.isJsonObject() ? value.getAsJsonObject() : new JsonObject();
    }

    static List<JsonObject> objects(JsonObject parent, String key) {
        List<JsonObject> result = new ArrayList<>();
        JsonElement array = parent.get(key);
        if (array != null && array.isJsonArray()) {
            for (JsonElement value : array.getAsJsonArray()) {
                if (value.isJsonObject()) result.add(value.getAsJsonObject());
            }
        }
        return result;
    }

    static List<String> strings(JsonObject parent, String key) {
        List<String> result = new ArrayList<>();
        JsonElement array = parent.get(key);
        if (array != null && array.isJsonArray()) {
            for (JsonElement value : array.getAsJsonArray()) {
                if (value.isJsonPrimitive() && value.getAsJsonPrimitive().isString()) result.add(value.getAsString());
            }
        }
        return result;
    }
}
