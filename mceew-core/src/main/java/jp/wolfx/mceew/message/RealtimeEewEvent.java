package jp.wolfx.mceew.message;

import com.google.gson.JsonObject;
import java.math.BigDecimal;
import jp.wolfx.mceew.notification.NotificationSource;

/** Immutable common fields of one Wolfx early warning report. */
public abstract class RealtimeEewEvent {
    private final String eventId;
    private final String warningId;
    private final String trackingId;
    private final boolean cancelled;
    private final String reportTime;
    private final String originTime;
    private final int serial;
    private final String latitude;
    private final String longitude;
    private final String region;
    private final String magnitude;
    final String predictedIntensity;

    RealtimeEewEvent(JsonObject data) {
        String feed = WolfxFields.text(data, "type");
        boolean jma = "jma_eew".equals(feed);
        boolean cwa = "cwa_eew".equals(feed);
        boolean cancelProduct = jma && "キャンセル報".equals(WolfxFields.optionalString(data, "CodeType"));
        cancelled = (jma || cwa) && WolfxFields.flag(data, "isCancel", cancelProduct);
        eventId = WolfxFields.knownText(data, "EventID");
        reportTime = WolfxFields.text(data, jma ? "AnnouncedTime" : "ReportTime");
        originTime = WolfxFields.knownText(data, "OriginTime");
        warningId = jma ? "" : WolfxFields.knownText(data, "ID");
        if (!eventId.isEmpty()) {
            trackingId = eventId;
        } else {
            trackingId = cwa && !warningId.isEmpty() ? "ID/" + warningId : originTime;
        }
        if (trackingId.isEmpty()) {
            throw new IllegalArgumentException("Missing EEW identity");
        }
        String number = WolfxFields.text(data, jma ? "Serial" : "ReportNum");
        if (number.isEmpty() && cancelled) {
            serial = -1;
        } else {
            serial = new BigDecimal(number).intValueExact();
            if (serial < 0) throw new IllegalArgumentException("Negative EEW report number");
        }
        region = WolfxFields.text(data, jma ? "Hypocenter" : "HypoCenter");
        // Cancellations may repeat or omit the previous estimate. Keep only identifying context.
        latitude = cancelled ? "" : WolfxFields.decimal(data, "Latitude");
        longitude = cancelled ? "" : WolfxFields.decimal(data, "Longitude");
        String value = cancelled ? "" : WolfxFields.decimal(data, "Magnitude");
        magnitude = !cancelled && value.isEmpty() ? WolfxFields.decimal(data, "Magunitude") : value;
        predictedIntensity = cancelled || "fj_eew".equals(feed) ? "" : WolfxFields.text(data, "MaxIntensity");
    }

    public abstract NotificationSource notificationSource();

    public String getEventId() {
        return eventId;
    }

    public String getWarningId() {
        return warningId;
    }

    public String trackingId() {
        return trackingId;
    }

    public boolean isCancelled() {
        return cancelled;
    }

    public boolean hasEstimate() {
        return !WolfxFields.isUnknown(region) || !magnitude.isEmpty();
    }

    public String getReportTime() {
        return reportTime;
    }

    public String getOriginTime() {
        return originTime;
    }

    public int getSerial() {
        return serial;
    }

    public String getReportNumber() {
        return serial < 0 ? "—" : Integer.toString(serial);
    }

    public String getLatitude() {
        return latitude;
    }

    public String getLongitude() {
        return longitude;
    }

    public String getRegion() {
        return region;
    }

    public String getMagnitude() {
        return magnitude;
    }

    public boolean isFinalReport() {
        return false;
    }
}
