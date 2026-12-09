package jp.wolfx.mceew.message;

import java.util.LinkedHashMap;
import java.util.Map;
import jp.wolfx.mceew.notification.NotificationSource;

/** Per-runtime state survives reconnects. The source and training status namespace each EventID. */
public final class RealtimeReportTracker {
    private static final int MAX_EVENTS = 256;
    private final Map<String, EventReports> latest = new LinkedHashMap<>();

    public synchronized boolean accept(WolfxMessageRouter.MessageType source, RealtimeEewEvent event) {
        boolean training = event instanceof JmaEewEvent && ((JmaEewEvent) event).isTraining();
        String id = event.getEventId().isEmpty() ? event.getOriginTime() : event.getEventId();
        String key = source.name() + "/" + training + "/" + id;
        EventReports reports = latest.get(key);
        if (reports == null) reports = new EventReports();
        if (!reports.accept(event)) {
            return false;
        }
        latest.remove(key);
        latest.put(key, reports);
        if (latest.size() > MAX_EVENTS) {
            latest.remove(latest.keySet().iterator().next());
        }
        return true;
    }

    private static final class EventReports {
        private RealtimeEewEvent last;
        private RealtimeEewEvent regular;
        private RealtimeEewEvent publicWarning;

        boolean accept(RealtimeEewEvent event) {
            // JMA numbers public warnings (NCP) independently from forecast bulletins (NCN).
            boolean publicProduct = event instanceof JmaEewEvent
                    && "一般向け緊急地震速報".equals(((JmaEewEvent) event).getCodeType());
            RealtimeEewEvent previous = publicProduct ? publicWarning : regular;
            // Within a feed, the validated wire times have fixed-width chronological order.
            if (last != null && (cancelled(last) || event.getReportTime().compareTo(last.getReportTime()) < 0)) {
                return false;
            }
            if (!cancelled(event)) {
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

    private static boolean cancelled(RealtimeEewEvent event) {
        return event instanceof JmaEewEvent && ((JmaEewEvent) event).isCancelled();
    }
}
