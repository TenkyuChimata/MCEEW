package jp.wolfx.mceew.jma;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import java.time.Instant;
import jp.wolfx.mceew.i18n.Language;
import jp.wolfx.mceew.notification.NotificationSource;

import static jp.wolfx.mceew.jma.JmaReport.*;

/** The national forecast and its two independent deadlines. lastKnown is never a forecast input. */
final class TsunamiSnapshot {
    enum State {
        ACTIVE, FORECAST, CLEARED, EXPIRED, NONE, CANCELLED, UNKNOWN, EMPTY, UNVERIFIED, LEASE_EXPIRED;

        boolean hazard() { return this == ACTIVE || this == FORECAST; }
        boolean unavailable() {
            return this == UNKNOWN || this == EMPTY || this == UNVERIFIED || this == LEASE_EXPIRED;
        }
        boolean allowsObservations() { return !unavailable() && this != CANCELLED; }
    }

    final JsonObject data;
    final JmaReport report;
    final TsunamiAreas areas;
    final Instant lease;
    final Instant officialUntil;
    final boolean trusted;
    final State status;

    TsunamiSnapshot(JsonObject data) {
        this.data = data;
        JmaReport candidate = JmaReport.read(object(data, "report"));
        report = candidate != null && candidate.product.equals("VTSE41") ? candidate : null;
        areas = new TsunamiAreas(data);
        lease = instant(data, "validUntil");
        officialUntil = report == null ? null : instant(report.data, "validUntil");
        JsonElement flag = data.get("trusted");
        trusted = flag != null && flag.isJsonPrimitive() && flag.getAsJsonPrimitive().isBoolean() && flag.getAsBoolean();
        switch (text(data, "status")) {
            case "active": status = State.ACTIVE; break;
            case "forecast_only": status = State.FORECAST; break;
            case "cleared": status = State.CLEARED; break;
            case "expired": status = State.EXPIRED; break;
            case "none_reported": status = State.NONE; break;
            case "uninitialized": status = State.EMPTY; break;
            default: status = State.UNKNOWN;
        }
    }

    State stateAt(Instant now) {
        if (report != null && "cancelled".equals(report.status)) return State.CANCELLED;
        if (status == State.EMPTY || status == State.UNKNOWN) return status;
        if (!trusted || lease == null) return State.UNVERIFIED;
        if (!now.isBefore(lease)) return State.LEASE_EXPIRED;
        if (report == null || report.time == null) return State.UNKNOWN;
        if (status.hazard() && officialUntil != null && !now.isBefore(officialUntil)) return State.EXPIRED;
        return status;
    }

    JmaBulletin.Builder describe(State state, String action, String pattern, Language language) {
        TsunamiAreas.Level level = areas.highest();
        String title = language.text("tsunami.state." + state.name());
        String color = "§b";
        if (state == State.ACTIVE) {
            // Retain the official Japanese warning category in every language.
            if (level != null && level.compareTo(TsunamiAreas.Level.ADVISORY) >= 0) title = level.label;
            color = level == TsunamiAreas.Level.MAJOR_WARNING ? "§d" : level == TsunamiAreas.Level.ADVISORY ? "§e" : "§c";
        } else if (state.unavailable() || state == State.CANCELLED || state == State.EXPIRED) {
            color = "§7";
        }
        JmaBulletin.Builder notice = new JmaBulletin.Builder(NotificationSource.JMA_TSUNAMI, title, action, color);
        String screenAction = action;
        if ("最高区分を引き上げ".equals(action)) screenAction = "引き上げ";
        if ("最高区分を引き下げ".equals(action)) screenAction = "引き下げ";
        notice.put("screen_action", screenAction);
        if (state.unavailable()) notice.put("source_label", "MCEEW");
        notice.put("time_label", language.text(state.unavailable() ? "tsunami.lastReport"
                : state == State.EXPIRED ? "tsunami.expiredReport" : "report.issued"));
        if (report != null) report.identify(notice, pattern);
        notice.put("reason", text(data, "reason")).put("valid_until", format(lease, pattern))
                .put("official_until", format(officialUntil, pattern));
        if (state.hazard() || state == State.CLEARED || state == State.NONE) {
            areas.describe(notice, pattern);
            notice.put("text", text(data, "text"));
            String comment = text(object(data, "comments"), "warning");
            // A cleared snapshot may retain text from the previous warning.
            if (state.hazard()) notice.warningComment(comment);
            else notice.put("comment", comment);
        }
        return notice;
    }

    static JmaBulletin.Builder observation(JmaReport report, String pattern, Language language) {
        String title = text(report.data, "title");
        if (title.isEmpty()) title = "VTSE52".equals(report.product) ? "沖合の津波観測情報" : "津波観測情報";
        boolean cancelled = report.status.equals("cancelled");
        JmaBulletin.Builder notice = new JmaBulletin.Builder(NotificationSource.JMA_TSUNAMI,
                title, report.action(language), cancelled ? "§7" : "§b");
        report.identify(notice, pattern);
        notice.put("num", text(report.data, "serial"));
        if (!cancelled) {
            notice.put("target_time", format(instant(report.data, "targetTime"), pattern));
            TsunamiAreas.sample(objects(report.data, "observed"), pattern, notice, "observed", language);
            TsunamiAreas.sample(objects(report.data, "estimated"), pattern, notice, "estimated", language);
            notice.put("station", TsunamiAreas.stationForecast(objects(report.data, "areas"), pattern))
                    .warningComment(text(object(report.data, "comments"), "warning"));
        }
        return notice;
    }
}
