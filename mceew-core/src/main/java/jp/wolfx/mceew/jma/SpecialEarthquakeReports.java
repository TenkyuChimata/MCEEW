package jp.wolfx.mceew.jma;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.BooleanSupplier;
import jp.wolfx.mceew.i18n.Language;
import jp.wolfx.mceew.notification.NotificationSource;

import static jp.wolfx.mceew.jma.JmaReport.text;

/** Wolfx supplies one latest report per product. There is no nationwide "active" state. */
final class SpecialEarthquakeReports {
    private static final Duration MAX_CATCH_UP_AGE = Duration.ofDays(1);
    private static final Map<String, String> PRODUCTS = Map.of(
            "VYSE50", "南海トラフ地震臨時情報", "VYSE51", "南海トラフ地震臨時情報に関する解説情報",
            "VYSE52", "南海トラフ地震関連解説情報", "VYSE60", "北海道・三陸沖後発地震注意情報");
    private static final Map<String, String> CATEGORY = Map.of(
            "111", "調査中", "112", "調査中", "113", "調査中", "120", "巨大地震警戒", "130", "巨大地震注意",
            "190", "調査終了", "200", "定例解説", "210", "臨時解説", "219", "臨時解説");
    private final Map<String, Entry> latest = new HashMap<>();
    private Instant connectedAt;
    private Instant lastSyncedConnectionStart;
    private Instant lastSnapshotAt;
    private Instant disconnectedAt;
    private long session;

    synchronized void connectionChanged(boolean open, Instant now) {
        connectedAt = open ? now : null;
        if (!open && lastSnapshotAt != null && disconnectedAt == null) disconnectedAt = now;
        session++;
    }

    synchronized List<JmaBulletin> accept(JsonObject data, boolean enabled, String format, Instant receivedAt) {
        if (connectedAt == null || !data.has("reports") || !data.get("reports").isJsonArray()) return List.of();
        List<JmaBulletin> changes = new ArrayList<>();
        boolean validSnapshot = data.getAsJsonArray("reports").isEmpty();
        long receivedIn = session;
        for (JsonObject item : JmaReport.objects(data, "reports")) {
            JmaReport report = JmaReport.read(item);
            if (report == null || !PRODUCTS.containsKey(report.product) || report.issuedAfter(receivedAt)) continue;
            validSnapshot = true;
            Entry old = latest.get(report.product);
            if (old != null && report.sameRevision(old.report)) {
                latest.put(report.product, new Entry(report, appendix(data, item)));
                continue;
            }
            if (!report.newerThan(old == null ? null : old.report)) continue;
            Entry entry = new Entry(report, appendix(data, item));
            latest.put(report.product, entry);
            if (enabled && shouldNotify(report, old, receivedAt)) {
                changes.add(entry.bulletin(format, Language.JA, () -> isLatest(report, receivedIn)));
            }
        }
        if (validSnapshot) {
            lastSyncedConnectionStart = connectedAt;
            lastSnapshotAt = receivedAt;
            disconnectedAt = null;
        }
        return changes;
    }

    private boolean shouldNotify(JmaReport report, Entry previous, Instant receivedAt) {
        if (lastSnapshotAt == null) return false; // First snapshot of this runtime.
        Instant publication = report.issuedAt == null ? report.time : report.issuedAt;
        if (disconnectedAt == null) {
            if (publication != null && !publication.isBefore(connectedAt)) return true;
        } else {
            Instant oldest = receivedAt.minus(MAX_CATCH_UP_AGE);
            // An unseen product predating the last confirmed snapshot is historical backfill.
            Instant monitoredFrom = previous == null ? lastSnapshotAt : lastSyncedConnectionStart;
            if (publication != null && !publication.isBefore(monitoredFrom) && !publication.isBefore(oldest)) return true;
            if (disconnectedAt.isBefore(oldest)) return false;
        }

        // A known report's revision may advance while its original issue times stay unchanged.
        if (previous == null) return false;
        JmaReport old = previous.report;
        boolean sameIssue = report.time == null ? report.id.equals(old.id) : report.time.equals(old.time);
        return sameIssue && !"issued".equals(report.status) && !report.status.equals(old.status)
                && (report.issuedAt == null || report.issuedAt.equals(old.issuedAt));
    }

    private synchronized boolean isLatest(JmaReport report, long receivedIn) {
        return receivedIn == session && report.sameRevision(latest.get(report.product).report);
    }

    private static String appendix(JsonObject root, JsonObject report) {
        JsonElement index = report.get("appendix");
        JsonElement values = root.get("appendices");
        if (index == null || !index.isJsonPrimitive() || !index.getAsJsonPrimitive().isNumber()
                || values == null || !values.isJsonArray()) return "";
        try {
            int i = index.getAsBigDecimal().intValueExact();
            if (i >= 0 && i < values.getAsJsonArray().size()) {
                JsonElement value = values.getAsJsonArray().get(i);
                if (value.isJsonPrimitive() && value.getAsJsonPrimitive().isString()) return value.getAsString();
            }
        } catch (ArithmeticException invalidIndex) {
            // Optional reference to an appendix. The official report itself is still usable.
        }
        return "";
    }

    String information(String format, String product, Language language) {
        if (!product.isEmpty()) {
            String key = product.toUpperCase(Locale.ROOT);
            if (!PRODUCTS.containsKey(key)) {
                return language.text("special.products", String.join(" / ", JmaBulletin.SPECIAL_PRODUCTS));
            }
            Entry entry = latest.get(key);
            if (entry == null) return language.text("special.missing", PRODUCTS.get(key));
            return entry.bulletin(format, language, () -> true).render(language.text("special.detail"));
        }
        if (latest.isEmpty()) return language.text("special.empty");
        StringBuilder result = new StringBuilder(language.text("special.history"));
        latest.values().stream().sorted((a, b) -> {
            int cmp = Comparator.nullsLast(Comparator.<Instant>reverseOrder())
                    .compare(a.report.time, b.report.time);
            return cmp != 0 ? cmp : a.report.product.compareTo(b.report.product);
        }).forEach(entry -> result.append("\n").append(entry.bulletin(format, language, () -> true)
                .render(language.text("special.entry"))));
        return result.toString();
    }

    private static final class Entry {
        final JmaReport report;
        final String appendix;

        Entry(JmaReport report, String appendix) {
            this.report = report;
            this.appendix = appendix;
        }

        JmaBulletin bulletin(String format, Language language, BooleanSupplier current) {
            String title = text(report.data, "title");
            if (title.isEmpty()) title = PRODUCTS.get(report.product);
            String label = text(report.data, "label");
            boolean hokkaido = "VYSE60".equals(report.product);
            if (label.isEmpty() && !hokkaido) label = CATEGORY.getOrDefault(text(report.data, "code"), "");
            if (!label.isEmpty() && !title.contains(label)) title += "（" + label + "）";
            boolean nankai = "VYSE50".equals(report.product);
            String category = label.isEmpty() ? title : label;
            boolean warning = nankai && category.contains("巨大地震警戒");
            boolean attention = (nankai && category.contains("巨大地震注意")) || hokkaido;
            boolean cancelled = "cancelled".equals(report.status);
            boolean routine = category.contains("定例解説") || category.contains("調査終了");
            String color = cancelled || routine ? "§7" : warning ? "§c" : attention ? "§6" : nankai ? "§e" : "§b";
            String screenTitle = nankai ? "南海トラフ臨時情報" : hokkaido ? "後発地震注意情報" : PRODUCTS.get(report.product);
            String screenSubtitle = hokkaido ? "北海道・三陸沖" : label;
            if (nankai && (warning || attention)) {
                screenSubtitle = warning ? "巨大地震警戒" : "巨大地震注意";
            }
            String action = report.action(language);
            if (!"issued".equals(report.status)) {
                screenSubtitle = screenSubtitle.isEmpty() ? action : screenSubtitle + "　" + action;
            }
            JmaBulletin.Builder notice = new JmaBulletin.Builder(NotificationSource.JMA_SPECIAL_EQ,
                    title, action, color).put("screen_title", screenTitle).put("screen_subtitle", screenSubtitle);
            notice.current = current;
            report.identify(notice, format);
            for (String key : List.of("kind", "code", "label", "text", "notice", "next")) {
                notice.put(key, text(report.data, key));
            }
            return notice.put("label", label).put("appendix", appendix).build(!cancelled && (warning || attention));
        }
    }
}
