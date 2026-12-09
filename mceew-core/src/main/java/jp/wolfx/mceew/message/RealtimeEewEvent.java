package jp.wolfx.mceew.message;

import com.google.gson.JsonObject;
import java.math.BigDecimal;
import jp.wolfx.mceew.notification.NotificationSource;

/** Immutable common fields of one Wolfx early warning report. */
public abstract class RealtimeEewEvent {
    private final String eventId;
    private final String reportTime;
    private final String originTime;
    private final int serial;
    private final String latitude;
    private final String longitude;
    private final String region;
    private final String magnitude;

    RealtimeEewEvent(JsonObject data, boolean jma) {
        eventId = WolfxFields.text(data, "EventID");
        reportTime = WolfxFields.text(data, jma ? "AnnouncedTime" : "ReportTime");
        originTime = WolfxFields.text(data, "OriginTime");
        if (eventId.isEmpty() && originTime.isEmpty()) {
            throw new IllegalArgumentException("Missing EEW identity");
        }
        String number = WolfxFields.text(data, jma ? "Serial" : "ReportNum");
        if (number.isEmpty() && jma && WolfxFields.flag(data, "isCancel", false)) {
            serial = -1;
        } else {
            serial = new BigDecimal(number).intValueExact();
            if (serial < 0) throw new IllegalArgumentException("Negative EEW report number");
        }
        latitude = WolfxFields.decimal(data, "Latitude");
        longitude = WolfxFields.decimal(data, "Longitude");
        region = WolfxFields.text(data, jma ? "Hypocenter" : "HypoCenter");
        String value = WolfxFields.decimal(data, "Magnitude");
        magnitude = value.isEmpty() ? WolfxFields.decimal(data, "Magunitude") : value;
    }

    public abstract NotificationSource notificationSource();

    public String getEventId() {
        return eventId;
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
