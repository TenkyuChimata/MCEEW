package jp.wolfx.mceew;

import com.google.gson.JsonObject;
import java.time.Clock;
import java.time.ZoneId;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.function.Consumer;
import jp.wolfx.mceew.format.EarthquakeTimeFormatter;
import jp.wolfx.mceew.i18n.Language;
import jp.wolfx.mceew.jma.JmaBulletin;
import jp.wolfx.mceew.jma.JmaBulletinTracker;
import jp.wolfx.mceew.message.MinimumIntensity;
import jp.wolfx.mceew.message.RealtimeEewEvent;
import jp.wolfx.mceew.message.RealtimeReportTracker;
import jp.wolfx.mceew.message.WolfxFields;
import jp.wolfx.mceew.message.WolfxMessageRouter;
import jp.wolfx.mceew.notification.BossBarNotice;
import jp.wolfx.mceew.notification.NotificationSource;
import jp.wolfx.mceew.websocket.WebSocketConnectionManager.DelayScheduler;

/** Shared per-runtime source gates, sequence tracking and earthquake list state. */
public class WolfxMessageProcessor {
    @FunctionalInterface
    interface FreshnessEvaluator {
        boolean isFresh(String reportTime, String pattern, ZoneId zone);
    }

    /** Source switches, notification minimums and time format captured for one application message. */
    public static final class ProcessingPolicy {
        private final boolean jmaEnabled;
        private final boolean sichuanEnabled;
        private final boolean fujianEnabled;
        private final boolean cwaEnabled;
        private final boolean cencEnabled;
        private final boolean chongqingEnabled;
        private final boolean tsunamiEnabled;
        private final boolean specialEnabled;
        private final String outputTimeFormat;
        private final MinimumIntensity minimumIntensity;

        public ProcessingPolicy(
                boolean jmaEnabled,
                boolean sichuanEnabled,
                boolean fujianEnabled,
                boolean cwaEnabled,
                boolean cencEnabled,
                boolean chongqingEnabled,
                String outputTimeFormat
        ) {
            this(jmaEnabled, sichuanEnabled, fujianEnabled, cwaEnabled, cencEnabled,
                    chongqingEnabled, outputTimeFormat, MinimumIntensity.NONE);
        }

        public ProcessingPolicy(
                boolean jmaEnabled, boolean sichuanEnabled, boolean fujianEnabled,
                boolean cwaEnabled, boolean cencEnabled, boolean chongqingEnabled,
                String outputTimeFormat, MinimumIntensity minimumIntensity
        ) {
            this(jmaEnabled, sichuanEnabled, fujianEnabled, cwaEnabled, cencEnabled, chongqingEnabled,
                    outputTimeFormat, minimumIntensity, true, true);
        }

        public ProcessingPolicy(
                boolean jmaEnabled, boolean sichuanEnabled, boolean fujianEnabled,
                boolean cwaEnabled, boolean cencEnabled, boolean chongqingEnabled,
                String outputTimeFormat, MinimumIntensity minimumIntensity, boolean tsunamiEnabled, boolean specialEnabled
        ) {
            this.tsunamiEnabled = tsunamiEnabled;
            this.specialEnabled = specialEnabled;
            this.jmaEnabled = jmaEnabled;
            this.sichuanEnabled = sichuanEnabled;
            this.fujianEnabled = fujianEnabled;
            this.cwaEnabled = cwaEnabled;
            this.cencEnabled = cencEnabled;
            this.chongqingEnabled = chongqingEnabled;
            this.outputTimeFormat = Objects.requireNonNull(
                    outputTimeFormat, "outputTimeFormat");
            this.minimumIntensity = Objects.requireNonNull(minimumIntensity, "minimumIntensity");
        }
        public boolean bulletinEnabled(NotificationSource source) {
            return source == NotificationSource.JMA_TSUNAMI && tsunamiEnabled
                    || source == NotificationSource.JMA_SPECIAL_EQ && specialEnabled;
        }
    }

    public enum Outcome {
        FRESH_REALTIME,
        STALE_REALTIME,
        DISABLED_REALTIME,
        CACHE_FIRST_VALUE,
        CACHE_UNCHANGED,
        CACHE_CHANGED,
        /** Accepted and tracked EEW or changed list head that is ineligible for automatic delivery. */
        BELOW_MINIMUM,
        IGNORED,
        JMA_BULLETINS
    }

    public static final class ProcessingResult {
        private final WolfxMessageRouter.MessageType messageType;
        private final Outcome outcome;
        private final RealtimeEewEvent realtimeEvent;
        private final EarthquakeListPresentation earthquakeList;
        private final List<JmaBulletin> bulletins;

        private ProcessingResult(
                WolfxMessageRouter.MessageType messageType,
                Outcome outcome,
                RealtimeEewEvent realtimeEvent,
                EarthquakeListPresentation earthquakeList,
                List<JmaBulletin> bulletins
        ) {
            this.messageType = messageType;
            this.outcome = outcome;
            this.realtimeEvent = realtimeEvent;
            this.earthquakeList = earthquakeList;
            this.bulletins = List.copyOf(bulletins);
        }

        public WolfxMessageRouter.MessageType messageType() {
            return messageType;
        }

        public List<JmaBulletin> bulletins() {
            return bulletins;
        }

        public Outcome outcome() {
            return outcome;
        }

        /** A value is present only when a real-time event is enabled and fresh. */
        public RealtimeEewEvent realtimeEvent() {
            return realtimeEvent;
        }

        /** Immutable list snapshot present for a successful earthquake-list cache transition. */
        public EarthquakeListPresentation earthquakeList() {
            return earthquakeList;
        }
    }

    /** Read-only presentation boundary over an immutable cached earthquake-list snapshot. */
    public static final class EarthquakeListPresentation {
        private final NotificationSource source;
        private final EarthquakeInfoCache.Snapshot snapshot;

        private EarthquakeListPresentation(NotificationSource source, EarthquakeInfoCache.Snapshot snapshot) {
            this.source = source;
            this.snapshot = snapshot;
        }

        public NotificationSource source() {
            return source;
        }

        public BossBarNotice bossBar() {
            return BossBarNotice.earthquakeList(source, snapshot.identity(), snapshot.region, snapshot.intensity);
        }

        public String render(String template) {
            return snapshot.format(template);
        }

        public String render(String template, String timeFormat) {
            return snapshot.format(template, timeFormat);
        }
    }

    private final WolfxMessageRouter router = new WolfxMessageRouter();
    private final EarthquakeInfoCache earthquakeInfoCache;
    private final RealtimeReportTracker reports = new RealtimeReportTracker();
    private final JmaBulletinTracker bulletins = new JmaBulletinTracker(Clock.systemUTC());
    private final ProcessingPolicy defaultPolicy;
    private final FreshnessEvaluator freshnessEvaluator;

    WolfxMessageProcessor(EarthquakeInfoCache cache, ProcessingPolicy policy, FreshnessEvaluator freshness) {
        earthquakeInfoCache = Objects.requireNonNull(cache, "cache");
        defaultPolicy = policy;
        freshnessEvaluator = Objects.requireNonNull(freshness, "freshness");
    }

    public ProcessingResult process(String message) {
        return process(message, defaultPolicy);
    }

    /** Processes one message entirely against the supplied immutable configuration policy. */
    public ProcessingResult process(String message, ProcessingPolicy policy) {
        Objects.requireNonNull(policy, "policy");
        WolfxMessageRouter.RoutedMessage routed = router.route(message);
        WolfxMessageRouter.MessageType type = routed.getType();
        switch (type) {
            case JMA_EEW:
            case SICHUAN_EEW:
            case FUJIAN_EEW:
            case CWA_EEW:
            case CENC_EEW:
            case CHONGQING_EEW:
                return processRealtime(routed, policy);
            case JMA_EARTHQUAKE_LIST:
                return cacheJma(routed.getPayload(), policy);
            case CENC_EARTHQUAKE_LIST:
                return cacheCenc(routed.getPayload(), policy);
            case JMA_TSUNAMI:
                return bulletinResult(type, bulletins.tsunami(routed.getPayload(), policy.tsunamiEnabled, policy.outputTimeFormat));
            case JMA_SPECIAL_EQ:
                return bulletinResult(type, bulletins.special(routed.getPayload(), policy.specialEnabled, policy.outputTimeFormat));
            case HEARTBEAT:
            case UNKNOWN:
                return result(type, Outcome.IGNORED, null, null);
            default:
                throw new IllegalStateException("Unhandled Wolfx message type: " + type);
        }
    }

    private static ProcessingResult bulletinResult(WolfxMessageRouter.MessageType type, List<JmaBulletin> notices) {
        return new ProcessingResult(type, notices.isEmpty() ? Outcome.IGNORED : Outcome.JMA_BULLETINS, null, null, notices);
    }

    public void connectionChanged(boolean open) {
        bulletins.connectionChanged(open);
    }

    public void monitorTsunamiDeadlines(DelayScheduler scheduler, Consumer<ProcessingResult> delivery) {
        bulletins.monitorDeadlines(scheduler, notice -> delivery.accept(
                bulletinResult(WolfxMessageRouter.MessageType.JMA_TSUNAMI, List.of(notice))));
    }

    public ProcessingResult configureTsunamiNotifications(ProcessingPolicy policy) {
        return bulletinResult(WolfxMessageRouter.MessageType.JMA_TSUNAMI,
                bulletins.configure(policy.tsunamiEnabled, policy.outputTimeFormat));
    }

    public void stopTsunamiDeadlines() {
        bulletins.stopMonitoring();
    }

    public String bulletinInformation(NotificationSource source, String timeFormat, String product,
                                      Language language) {
        return bulletins.information(source, timeFormat, product, language);
    }

    public boolean hasJmaCacheValue() {
        return earthquakeInfoCache.getJma() != null;
    }

    public boolean hasCencCacheValue() {
        return earthquakeInfoCache.getCenc() != null;
    }

    public Optional<EarthquakeListPresentation> latestJmaEarthquakeList() {
        EarthquakeInfoCache.JmaSnapshot snapshot = earthquakeInfoCache.getJma();
        return snapshot == null
                ? Optional.empty()
                : Optional.of(jmaPresentation(snapshot));
    }

    public Optional<EarthquakeListPresentation> latestCencEarthquakeList() {
        EarthquakeInfoCache.CencSnapshot snapshot = earthquakeInfoCache.getCenc();
        return snapshot == null
                ? Optional.empty()
                : Optional.of(cencPresentation(snapshot));
    }

    private ProcessingResult processRealtime(
            WolfxMessageRouter.RoutedMessage routed,
            ProcessingPolicy policy
    ) {
        WolfxMessageRouter.MessageType type = routed.getType();
        if (!sourceEnabled(type, policy)) {
            return result(type, Outcome.DISABLED_REALTIME, null, null);
        }

        RealtimeEewEvent event = router.parseRealtime(routed);
        String pattern = type == WolfxMessageRouter.MessageType.JMA_EEW
                ? EarthquakeTimeFormatter.JMA_TIME
                : EarthquakeTimeFormatter.CHINA_TIME;
        ZoneId zone = EarthquakeTimeFormatter.sourceZone(event.notificationSource());
        if (!freshnessEvaluator.isFresh(event.getReportTime(), pattern, zone)) {
            return result(type, Outcome.STALE_REALTIME, null, null);
        }
        if (!event.isCancelled() && !event.getOriginTime().isEmpty()) {
            EarthquakeTimeFormatter.parse(event.getOriginTime(), pattern);
        }
        if (!event.isCancelled() && !event.hasEstimate()) {
            throw new IllegalArgumentException("EEW report contains no earthquake estimate");
        }
        RealtimeReportTracker.Decision decision = reports.accept(type, event, policy.minimumIntensity);
        if (decision == RealtimeReportTracker.Decision.IGNORED) {
            return result(type, Outcome.IGNORED, null, null);
        }
        return result(type, decision == RealtimeReportTracker.Decision.NOTIFY
                ? Outcome.FRESH_REALTIME : Outcome.BELOW_MINIMUM, event, null);
    }

    private boolean sourceEnabled(
            WolfxMessageRouter.MessageType type,
            ProcessingPolicy policy
    ) {
        switch (type) {
            case JMA_EEW:
                return policy.jmaEnabled;
            case SICHUAN_EEW:
                return policy.sichuanEnabled;
            case FUJIAN_EEW:
                return policy.fujianEnabled;
            case CWA_EEW:
                return policy.cwaEnabled;
            case CENC_EEW:
                return policy.cencEnabled;
            case CHONGQING_EEW:
                return policy.chongqingEnabled;
            default:
                throw new IllegalArgumentException("Not a real-time source: " + type);
        }
    }

    private ProcessingResult cacheJma(JsonObject data, ProcessingPolicy policy) {
        JsonObject latest = data.getAsJsonObject("No1");
        if (latest != null && latest.has("time") && latest.has("location")
                && WolfxFields.text(latest, "EventID").isEmpty() && WolfxFields.text(latest, "time").isEmpty()
                && WolfxFields.text(latest, "time_full").isEmpty() && WolfxFields.text(latest, "location").isEmpty()) {
            // The API represents unused slots with an object of empty fields.
            return result(WolfxMessageRouter.MessageType.JMA_EARTHQUAKE_LIST, Outcome.IGNORED, null, null);
        }
        EarthquakeInfoCache.JmaSnapshot snapshot = new EarthquakeInfoCache.JmaSnapshot(
                data, latest, policy.outputTimeFormat);
        WolfxMessageRouter.MessageType type = WolfxMessageRouter.MessageType.JMA_EARTHQUAKE_LIST;
        boolean significantLongPeriod = "3".equals(snapshot.maxLpgm) || "4".equals(snapshot.maxLpgm);
        EarthquakeInfoCache.UpdateResult update = earthquakeInfoCache.updateJma(snapshot,
                significantLongPeriod || policy.minimumIntensity.allows(type, snapshot.intensity));
        return cacheResult(
                type,
                update,
                jmaPresentation(update == EarthquakeInfoCache.UpdateResult.UNCHANGED
                        ? earthquakeInfoCache.getJma() : snapshot));
    }

    private ProcessingResult cacheCenc(JsonObject data, ProcessingPolicy policy) {
        JsonObject latest = data.getAsJsonObject("No1");
        EarthquakeInfoCache.CencSnapshot snapshot = new EarthquakeInfoCache.CencSnapshot(
                data, latest, policy.outputTimeFormat);
        WolfxMessageRouter.MessageType type = WolfxMessageRouter.MessageType.CENC_EARTHQUAKE_LIST;
        EarthquakeInfoCache.UpdateResult update = earthquakeInfoCache.updateCenc(snapshot,
                policy.minimumIntensity.allows(type, snapshot.intensity));
        return cacheResult(
                type,
                update,
                cencPresentation(update == EarthquakeInfoCache.UpdateResult.UNCHANGED
                        ? earthquakeInfoCache.getCenc() : snapshot));
    }

    private static ProcessingResult cacheResult(
            WolfxMessageRouter.MessageType type,
            EarthquakeInfoCache.UpdateResult update,
            EarthquakeListPresentation presentation
    ) {
        switch (update) {
            case FIRST_VALUE:
                return result(type, Outcome.CACHE_FIRST_VALUE, null, presentation);
            case UNCHANGED:
                return result(type, Outcome.CACHE_UNCHANGED, null, presentation);
            case CHANGED:
                return result(type, Outcome.CACHE_CHANGED, null, presentation);
            case BELOW_MINIMUM:
                return result(type, Outcome.BELOW_MINIMUM, null, presentation);
            default:
                throw new IllegalStateException("Unhandled cache transition: " + update);
        }
    }

    private static ProcessingResult result(
            WolfxMessageRouter.MessageType type,
            Outcome outcome,
            RealtimeEewEvent event,
            EarthquakeListPresentation presentation
    ) {
        return new ProcessingResult(type, outcome, event, presentation, List.of());
    }

    private static EarthquakeListPresentation jmaPresentation(
            EarthquakeInfoCache.JmaSnapshot snapshot
    ) {
        return new EarthquakeListPresentation(
                NotificationSource.JMA_EARTHQUAKE_LIST, snapshot);
    }

    private static EarthquakeListPresentation cencPresentation(
            EarthquakeInfoCache.CencSnapshot snapshot
    ) {
        return new EarthquakeListPresentation(
                NotificationSource.CENC_EARTHQUAKE_LIST, snapshot);
    }
}
