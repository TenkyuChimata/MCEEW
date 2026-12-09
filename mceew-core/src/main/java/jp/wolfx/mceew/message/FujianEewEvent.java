package jp.wolfx.mceew.message;

import com.google.gson.JsonObject;
import jp.wolfx.mceew.notification.NotificationSource;

public final class FujianEewEvent extends RealtimeEewEvent {
    private final boolean finalReport;

    FujianEewEvent(JsonObject data) {
        super(data, false);
        finalReport = WolfxFields.flag(data, "isFinal", false);
    }

    @Override
    public NotificationSource notificationSource() {
        return NotificationSource.FUJIAN_EEW;
    }

    @Override
    public boolean isFinalReport() {
        return finalReport;
    }
}
