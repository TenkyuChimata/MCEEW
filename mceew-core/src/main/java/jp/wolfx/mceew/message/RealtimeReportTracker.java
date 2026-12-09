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
            // Within a feed, the validated wire times have fixed-width chronological order.
            if (last != null && (last.isCancelled() || event.getReportTime().compareTo(last.getReportTime()) < 0)) {
                return false;
            }
            if (!event.isCancelled()) {
                if (last != null && last.isFinalReport()) return false;
                if (previous != null && !supersedes(event, previous)) return false;
            }
            last = event;
            if (publicProduct) {
                publicWarning = event;
            } else {
                regular = event;
            }
            return true;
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
