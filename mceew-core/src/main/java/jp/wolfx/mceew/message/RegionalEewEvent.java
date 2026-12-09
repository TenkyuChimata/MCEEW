package jp.wolfx.mceew.message;

import com.google.gson.JsonObject;
import java.math.BigDecimal;
import java.math.RoundingMode;
import jp.wolfx.mceew.notification.NotificationSource;

/** Sichuan, CENC and Chongqing publish numeric intensity. CWA uses its own intensity scale. */
public final class RegionalEewEvent extends RealtimeEewEvent {
    public enum Source {
        SICHUAN(NotificationSource.SICHUAN_EEW),
        CWA(NotificationSource.CWA_EEW),
        CENC(NotificationSource.CENC_EEW),
        CHONGQING(NotificationSource.CHONGQING_EEW);

        private final NotificationSource notificationSource;

        Source(NotificationSource notificationSource) {
            this.notificationSource = notificationSource;
        }
    }

    private final Source source;
    private final String depth;
    private final String maximumIntensity;

    RegionalEewEvent(JsonObject data, Source source) {
        super(data);
        this.source = source;
        depth = isCancelled() ? "" : WolfxFields.decimal(data, "Depth");
        if (isCancelled()) {
            maximumIntensity = "";
        } else if (source == Source.CWA) {
            maximumIntensity = WolfxFields.text(data, "MaxIntensity");
        } else {
            String intensity = WolfxFields.decimal(data, "MaxIntensity");
            maximumIntensity = intensity.isEmpty() ? "" : roundIntensity(intensity);
        }
    }

    private static String roundIntensity(String text) {
        BigDecimal value = new BigDecimal(text);
        if (value.signum() < 0 || value.compareTo(BigDecimal.valueOf(12)) > 0) {
            throw new IllegalArgumentException("Maximum intensity outside the Chinese intensity scale");
        }
        if (value.compareTo(BigDecimal.valueOf(0.5)) < 0) {
            return "0";
        }
        return value.setScale(0, RoundingMode.HALF_UP).toString();
    }

    @Override
    public NotificationSource notificationSource() {
        return source.notificationSource;
    }

    public Source getSource() {
        return source;
    }

    public String getDepth() {
        return depth;
    }

    @Override
    public boolean hasEstimate() {
        return super.hasEstimate() || !WolfxFields.isUnknown(maximumIntensity);
    }

    public String getMaximumIntensity() {
        return maximumIntensity;
    }
}
