package jp.wolfx.mceew.jma;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import java.time.Instant;
import jp.wolfx.mceew.notification.NotificationSource;

import static jp.wolfx.mceew.jma.JmaReport.*;

/** The national forecast and its two independent deadlines. lastKnown is never a forecast input. */
final class TsunamiSnapshot {
    enum State {
        ACTIVE("津波警報・注意報"), FORECAST("津波予報"), CLEARED("津波警報・注意報の解除"),
        EXPIRED("津波情報の公式有効期限満了"), NONE("気象庁の発表区分「津波なし」"),
        CANCELLED("津波情報の電文取消（現在の状況は不明）"), UNKNOWN("津波情報の状況不明"),
        EMPTY("津波情報は未取得"), UNVERIFIED("津波情報の信頼性を確認できません"),
        LEASE_EXPIRED("津波情報の信頼期限切れ（現在の状況は不明）");

        final String label;
        State(String label) { this.label = label; }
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

    JmaBulletin.Builder describe(State state, String action, String pattern) {
        TsunamiAreas.Level level = areas.highest();
        String title = state.label;
        String color = "§b";
        if (state == State.ACTIVE) {
            title = level != null && level.compareTo(TsunamiAreas.Level.ADVISORY) >= 0 ? level.label : state.label;
            color = level == TsunamiAreas.Level.MAJOR_WARNING ? "§d" : level == TsunamiAreas.Level.ADVISORY ? "§e" : "§c";
        } else if (state.unavailable() || state == State.CANCELLED || state == State.EXPIRED) {
            color = "§7";
        }
        JmaBulletin.Builder notice = new JmaBulletin.Builder(NotificationSource.JMA_TSUNAMI, title, action, color);
        String screenAction = action;
        if ("最高区分を引き上げ".equals(action)) screenAction = "引き上げ";
        if ("最高区分を引き下げ".equals(action)) screenAction = "引き下げ";
        notice.put("screen_action", screenAction);
        if (state.unavailable()) notice.put("source_label", "MCEEW").put("time_label", "最終電文");
        if (state == State.EXPIRED) notice.put("time_label", "対象電文の発表");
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

    static JmaBulletin.Builder observation(JmaReport report, String pattern) {
        String title = text(report.data, "title");
        if (title.isEmpty()) title = "VTSE52".equals(report.product) ? "沖合の津波観測情報" : "津波観測情報";
        boolean cancelled = report.status.equals("cancelled");
        JmaBulletin.Builder notice = new JmaBulletin.Builder(NotificationSource.JMA_TSUNAMI,
                title, report.action(), cancelled ? "§7" : "§b");
        report.identify(notice, pattern);
        notice.put("num", text(report.data, "serial"));
        if (!cancelled) {
            notice.put("target_time", format(instant(report.data, "targetTime"), pattern));
            TsunamiAreas.sample(objects(report.data, "observed"), pattern, notice, "observed");
            TsunamiAreas.sample(objects(report.data, "estimated"), pattern, notice, "estimated");
            notice.put("station", TsunamiAreas.stationForecast(objects(report.data, "areas"), pattern))
                    .warningComment(text(object(report.data, "comments"), "warning"));
        }
        return notice;
    }
}
