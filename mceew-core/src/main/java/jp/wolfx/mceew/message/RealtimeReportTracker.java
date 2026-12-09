package jp.wolfx.mceew.message;

import java.util.LinkedHashMap;
import java.util.Map;
import jp.wolfx.mceew.notification.NotificationSource;

/** Per-runtime state survives reconnects. The source and training status namespace each EventID. */
public final class RealtimeReportTracker {
    public enum Decision { IGNORED, BELOW_MINIMUM, NOTIFY }

    private static final int MAX_EVENTS = 256;
    private final Map<String, EventReports> latest = new LinkedHashMap<>();

    public boolean accept(WolfxMessageRouter.MessageType source, RealtimeEewEvent event) {
        return accept(source, event, MinimumIntensity.NONE) == Decision.NOTIFY;
    }

    public synchronized Decision accept(WolfxMessageRouter.MessageType source, RealtimeEewEvent event,
                                        MinimumIntensity minimum) {
        boolean training = event instanceof JmaEewEvent && ((JmaEewEvent) event).isTraining();
        String key = source.name() + "/" + training + "/" + event.trackingId();
        EventReports reports = latest.get(key);
        boolean firstSeen = reports == null;
        if (firstSeen) reports = new EventReports();
        if (!reports.accept(event)) {
            return Decision.IGNORED;
        }
        reports.admitted = reports.admitted || minimum.allowsRealtime(source, event, firstSeen);
        latest.remove(key);
        latest.put(key, reports);
        if (latest.size() > MAX_EVENTS) {
            latest.remove(latest.keySet().iterator().next());
        }
        return reports.admitted ? Decision.NOTIFY : Decision.BELOW_MINIMUM;
    }

    private static final class EventReports {
        private RealtimeEewEvent last;
        private RealtimeEewEvent regular;
        private RealtimeEewEvent publicWarning;
        private boolean admitted;

        boolean accept(RealtimeEewEvent event) {
            // JMA numbers public warnings (NCP) independently from forecast bulletins (NCN).
            boolean publicProduct = event instanceof JmaEewEvent
                    && "一般向け緊急地震速報".equals(((JmaEewEvent) event).getCodeType());
            RealtimeEewEvent previous = publicProduct ? publicWarning : regular;
            if (last != null && last.isCancelled()) return false;
            // An independent public warning can arrive behind an ongoing forecast.
            // Once the forecast is final, only warnings issued at or after it are current.
            boolean ongoingForecast = regular == null || !regular.isFinalReport();
            boolean allowLateWarning = publicProduct && !event.isCancelled() && ongoingForecast;
            if (earlierThan(event, allowLateWarning ? previous : last)) return false;
            if (!event.isCancelled() && previous != null
                    && (previous.isFinalReport() || !supersedes(event, previous))) return false;

            if (!earlierThan(event, last)) last = event;
            if (publicProduct) {
                publicWarning = event;
            } else {
                regular = event;
            }
            return true;
        }

        private static boolean earlierThan(RealtimeEewEvent event, RealtimeEewEvent previous) {
            return previous != null && event.getReportTime().compareTo(previous.getReportTime()) < 0;
        }

        private static boolean supersedes(RealtimeEewEvent event, RealtimeEewEvent previous) {
            if (event.getSerial() < previous.getSerial()) return false;
            boolean escalation = event.notificationSource() == NotificationSource.JMA_ALERT
                    && previous.notificationSource() == NotificationSource.JMA_FORECAST;
            return event.getSerial() > previous.getSerial() || event.isFinalReport() || escalation
                    || event.getReportTime().compareTo(previous.getReportTime()) > 0;
        }
    }

}
