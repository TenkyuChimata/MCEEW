package jp.wolfx.mceew.jma;

import com.google.gson.JsonObject;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.concurrent.TimeUnit;
import java.util.function.Consumer;
import jp.wolfx.mceew.i18n.Language;
import jp.wolfx.mceew.jma.TsunamiSnapshot.State;
import jp.wolfx.mceew.notification.NotificationSource;
import jp.wolfx.mceew.websocket.WebSocketConnectionManager.DelayScheduler;
import jp.wolfx.mceew.websocket.WebSocketConnectionManager.ScheduledAction;

/** Per-runtime state. A disconnect revokes current tsunami data but retains official report watermarks. */
public final class JmaBulletinTracker {
    private final Clock clock;
    private final SpecialEarthquakeReports special = new SpecialEarthquakeReports();
    private final Map<String, JmaReport> observations = new TreeMap<>();
    private TsunamiSnapshot current;
    private JmaReport newestNational;
    private Instant newestLease;
    private TsunamiSnapshot lastOfficial;
    private State lastState;
    private boolean announcedHazard;
    private boolean warnedUnavailable;
    private boolean disconnected;
    private boolean awaiting = true;
    private boolean awaitingObservationBaseline = true;
    private DelayScheduler scheduler;
    private Consumer<JmaBulletin> deadlineDelivery;
    private ScheduledAction scheduled;
    private long timerGeneration;
    private long noticeGeneration;

    public JmaBulletinTracker(Clock clock) {
        this.clock = clock;
        special.connectionChanged(true, clock.instant());
    }

    public synchronized void monitorDeadlines(DelayScheduler scheduler, Consumer<JmaBulletin> delivery) {
        this.scheduler = scheduler;
        deadlineDelivery = delivery;
    }

    public synchronized void connectionChanged(boolean open) {
        awaiting = true;
        awaitingObservationBaseline = true;
        disconnected = !open;
        special.connectionChanged(open, clock.instant());
        // Keep the previous lease's deadline running across an outage. Queries already report loss of contact.
    }

    public synchronized void stopMonitoring() {
        cancelDeadline();
    }

    public synchronized List<JmaBulletin> configure(boolean enabled, String pattern) {
        cancelDeadline();
        if (!enabled) {
            noticeGeneration++;
            lastOfficial = null;
            lastState = null;
            announcedHazard = false;
            warnedUnavailable = false;
            return List.of();
        }
        if (current == null) return List.of();
        if (awaiting) {
            if (announcedHazard && !warnedUnavailable && current.lease != null) scheduleAt(current.lease, pattern);
            return List.of();
        }
        State state = current.stateAt(clock.instant());
        List<JmaBulletin> notices = new ArrayList<>();
        nationalNotice(state, lastOfficial == null, true, pattern, notices);
        scheduleDeadline(state, true, pattern);
        return notices;
    }

    public synchronized List<JmaBulletin> special(JsonObject data, boolean enabled, String pattern) {
        return special.accept(data.deepCopy(), enabled, pattern, clock.instant());
    }

    public synchronized List<JmaBulletin> tsunami(JsonObject data, boolean enabled, String pattern) {
        if (disconnected) return List.of();
        TsunamiSnapshot next = new TsunamiSnapshot(data.deepCopy());
        List<JmaBulletin> notices = new ArrayList<>();
        Instant receivedAt = clock.instant();
        boolean first = awaiting;
        boolean nationalAccepted = acceptNational(next, receivedAt);
        if (nationalAccepted) {
            cancelDeadline();
            if (next.report != null) {
                if (!next.report.sameRevision(newestNational)) {
                    if (!sameEvent(next.report, newestNational)) {
                        observations.clear();
                    } else if (!next.report.id.equals(newestNational.id)) {
                        observations.values().removeIf(report -> !overlappingEvents(report, next.report));
                    }
                    newestLease = null;
                }
                newestNational = next.report;
                if (next.trusted && next.lease != null) newestLease = next.lease;
            }
            current = next;
            awaiting = false;
            State state = next.stateAt(receivedAt);
            nationalNotice(state, first || lastOfficial == null, enabled, pattern, notices);
            scheduleDeadline(state, enabled, pattern);
        }
        // Even an older national bulletin can carry a newer, independently timed observation.
        if (!awaiting && current != null && current.report != null && next.report != null
                && next.stateAt(receivedAt).allowsObservations()
                && current.stateAt(receivedAt).allowsObservations()) {
            for (JsonObject dataReport : JmaReport.objects(next.data, "observations")) {
                JmaReport report = JmaReport.read(dataReport);
                if (report == null || report.issuedAfter(receivedAt) || !List.of("VTSE51", "VTSE52").contains(report.product)
                        || !related(report, next, nationalAccepted)) continue;
                if (!report.newerThan(observations.get(report.product))) continue;
                observations.put(report.product, report);
                if (enabled && !awaitingObservationBaseline) {
                    JmaBulletin.Builder notice = TsunamiSnapshot.observation(report, pattern, Language.JA);
                    notice.current = () -> observationCurrent(report);
                    notices.add(notice.build(false));
                }
            }
            awaitingObservationBaseline = false;
        }
        return notices;
    }

    private boolean acceptNational(TsunamiSnapshot next, Instant receivedAt) {
        if (next.report == null) return true; // stateAt() handles missing official authority.
        if (next.report.issuedAfter(receivedAt)) return false;
        if (!next.report.sameRevision(newestNational)) return next.report.newerThan(newestNational);

        // In a single official revision the service can renew its lease or reach the official deadline.
        // An untrusted snapshot may always revoke trust.
        if (!next.trusted || next.lease == null || newestLease == null) return true;
        if (next.lease.isBefore(newestLease)) return false;
        // During a session a replay cannot undo an explicit loss of authority.
        return awaiting || !next.lease.equals(newestLease) || current == null
                || !current.stateAt(receivedAt).unavailable();
    }

    private static boolean sameEvent(JmaReport left, JmaReport right) {
        return right != null && (left.id.equals(right.id) || overlappingEvents(left, right));
    }

    private static boolean overlappingEvents(JmaReport left, JmaReport right) {
        return !Collections.disjoint(JmaReport.strings(left.data, "eventIds"), JmaReport.strings(right.data, "eventIds"));
    }

    private boolean related(JmaReport obs, TsunamiSnapshot envelope, boolean accepted) {
        List<String> events = JmaReport.strings(obs.data, "eventIds");
        List<String> national = JmaReport.strings(current.report.data, "eventIds");
        if (events.isEmpty() || national.isEmpty()) return accepted && envelope.report.sameRevision(current.report);
        return !Collections.disjoint(events, national);
    }

    private synchronized boolean observationCurrent(JmaReport report) {
        return !disconnected && !awaiting && current.stateAt(clock.instant()).allowsObservations()
                && observations.get(report.product) == report && related(report, current, true);
    }

    private void nationalNotice(State state, boolean first, boolean enabled, String pattern, List<JmaBulletin> notices) {
        if (!enabled) return;
        if (state.unavailable()) {
            if (announcedHazard && !warnedUnavailable) {
                notices.add(notice(state, "", pattern, false, ""));
                warnedUnavailable = true;
            }
            return;
        }
        boolean sameReport = lastOfficial != null && current.report != null
                && current.report.sameRevision(lastOfficial.report);
        boolean sameLevels = lastOfficial != null && current.areas.sameLevels(lastOfficial.areas);
        boolean sameForecast = sameLevels && current.areas.sameWaves(lastOfficial.areas);
        boolean changed = state != lastState || !sameReport || state.hazard() && !sameForecast;
        if ((changed || warnedUnavailable) && (!first || state == State.ACTIVE || lastOfficial != null)) {
            boolean continuation = lastState != null && lastState.hazard() && sameEvent(current.report, lastOfficial.report);
            boolean newActive = state == State.ACTIVE && (lastState != State.ACTIVE || !continuation
                    || current.areas.raised(lastOfficial.areas, TsunamiAreas.Level.ADVISORY));
            boolean correction = current.report != null && "corrected".equals(current.report.status);
            String action = correction ? "訂正" : "";
            String changes = "";
            if (state.hazard()) {
                if (warnedUnavailable && !changed) action = "再確認";
                else if (!correction) action = first ? "発表中" : continuation ? "更新" : "発表";
                if (continuation && !sameLevels) {
                    changes = current.areas.changes(lastOfficial.areas);
                    TsunamiAreas.Level before = lastOfficial.areas.highest();
                    TsunamiAreas.Level after = current.areas.highest();
                    if (!correction && before != null && after != null && before != after) {
                        action = before.compareTo(after) < 0 ? "最高区分を引き上げ" : "最高区分を引き下げ";
                    }
                }
            }
            notices.add(notice(state, action, pattern, newActive, changes));
            announcedHazard = state.hazard();
        }
        lastState = state;
        lastOfficial = current;
        warnedUnavailable = false;
    }

    private JmaBulletin notice(State state, String action, String pattern, boolean prominent, String changes) {
        long generation = ++noticeGeneration;
        JmaBulletin.Builder notice = current.describe(state, action, pattern, Language.JA)
                .put("changes", changes);
        if (awaiting && state == State.LEASE_EXPIRED) {
            notice.put("headline", "津波情報の信頼期限切れ（" + (disconnected ? "通信切断中" : "再取得待ち") + "・現在の状況は不明）");
        }
        notice.current = () -> nationalCurrent(generation, state);
        return notice.build(prominent);
    }

    private synchronized boolean nationalCurrent(long generation, State state) {
        if (generation != noticeGeneration) return false;
        // A pending loss-of-verification notice remains relevant across a disconnect.
        if (awaiting && !state.unavailable()) return false;
        return current.stateAt(clock.instant()) == state;
    }

    private void cancelDeadline() {
        timerGeneration++;
        if (scheduled != null) scheduled.cancel();
        scheduled = null;
    }

    private void scheduleDeadline(State state, boolean enabled, String pattern) {
        if (!enabled || !state.hazard()) return;
        Instant end = current.lease;
        if (current.officialUntil != null && current.officialUntil.isBefore(end)) end = current.officialUntil;
        scheduleAt(end, pattern);
    }

    private void scheduleAt(Instant end, String pattern) {
        if (scheduler == null) return;
        long token = timerGeneration;
        // Cap the delay so even a malformed far-future date cannot overflow the scheduler.
        Duration delay = Duration.between(clock.instant(), end);
        long millis = delay.compareTo(Duration.ofDays(1)) > 0 ? TimeUnit.DAYS.toMillis(1) : Math.max(1, delay.toMillis());
        scheduled = scheduler.schedule(() -> deadline(token, pattern), millis, TimeUnit.MILLISECONDS);
    }

    private void deadline(long token, String pattern) {
        List<JmaBulletin> notices = new ArrayList<>();
        Consumer<JmaBulletin> delivery;
        synchronized (this) {
            if (token != timerGeneration) return;
            scheduled = null;
            if (awaiting) {
                if (!announcedHazard || warnedUnavailable) return;
                if (clock.instant().isBefore(current.lease)) {
                    scheduleAt(current.lease, pattern);
                    return;
                }
                nationalNotice(State.LEASE_EXPIRED, false, true, pattern, notices);
            } else {
                State state = current.stateAt(clock.instant());
                nationalNotice(state, false, true, pattern, notices);
                scheduleDeadline(state, true, pattern);
            }
            delivery = deadlineDelivery;
        }
        notices.forEach(delivery);
    }

    // The command localizes MCEEW's labels and status messages. Official fields stay literal.
    public synchronized String information(NotificationSource source, String pattern, String product,
                                           Language language) {
        if (source == NotificationSource.JMA_SPECIAL_EQ) return special.information(pattern, product, language);
        if (disconnected || awaiting) {
            String state = language.text(disconnected ? "tsunami.disconnected" : "tsunami.awaiting");
            if (current != null && current.lease != null && !clock.instant().isBefore(current.lease)) {
                state = language.text("tsunami.stale", state);
            }
            return language.text("tsunami.unavailable", state);
        }
        State state = current.stateAt(clock.instant());
        String revision = !state.unavailable() && current.report != null && "corrected".equals(current.report.status)
                ? current.report.action(language) : "";
        JmaBulletin.Builder details = current.describe(state, revision, pattern, language);
        // A deadline can outlive verification. The query labels it as "Verified until".
        if (state.unavailable() || state == State.CANCELLED) details.put("valid_until", "");
        String result = details.build(false).render(
                language.text("tsunami.detail") + (state.hazard() ? language.text("tsunami.comment") : ""));
        if (state.allowsObservations()) {
            for (JmaReport report : observations.values()) {
                if (observationCurrent(report)) {
                    result += "\n" + TsunamiSnapshot.observation(report, pattern, language).build(false)
                            .render(language.text("tsunami.observation"));
                }
            }
        }
        if (state.unavailable() && current.data.has("lastKnown") && current.data.get("lastKnown").isJsonObject()) {
            result += language.text("tsunami.previous");
        }
        return result;
    }
}
