package jp.wolfx.mceew.velocity;

import jp.wolfx.mceew.i18n.Language;
import jp.wolfx.mceew.message.MinimumIntensity;

final class VelocityConfigSnapshot {
    private final int platformConfigVersion;
    private final Language language;
    private final boolean runtimeEnabled;
    private final boolean tsunamiEnabled;
    private final boolean specialEnabled;
    private final boolean jmaEnabled;
    private final boolean sichuanEnabled;
    private final boolean fujianEnabled;
    private final boolean cwaEnabled;
    private final boolean cencEnabled;
    private final boolean chongqingEnabled;
    private final VelocityNotificationConfig notificationConfig;
    private final MinimumIntensity minimumIntensity;

    VelocityConfigSnapshot(
            int platformConfigVersion,
            Language language,
            boolean runtimeEnabled,
            boolean jmaEnabled,
            boolean sichuanEnabled,
            boolean fujianEnabled,
            boolean cwaEnabled,
            boolean cencEnabled,
            boolean chongqingEnabled
    ) {
        this(platformConfigVersion, language, runtimeEnabled, jmaEnabled, sichuanEnabled,
                fujianEnabled, cwaEnabled, cencEnabled, chongqingEnabled, true, true, null, MinimumIntensity.NONE);
    }

    VelocityConfigSnapshot(
            int platformConfigVersion,
            Language language,
            boolean runtimeEnabled,
            boolean jmaEnabled,
            boolean sichuanEnabled,
            boolean fujianEnabled,
            boolean cwaEnabled,
            boolean cencEnabled,
            boolean chongqingEnabled,
            boolean tsunamiEnabled,
            boolean specialEnabled,
            VelocityNotificationConfig notificationConfig,
            MinimumIntensity minimumIntensity
    ) {
        this.platformConfigVersion = platformConfigVersion;
        this.language = language;
        this.runtimeEnabled = runtimeEnabled;
        this.tsunamiEnabled = tsunamiEnabled;
        this.specialEnabled = specialEnabled;
        this.jmaEnabled = jmaEnabled;
        this.sichuanEnabled = sichuanEnabled;
        this.fujianEnabled = fujianEnabled;
        this.cwaEnabled = cwaEnabled;
        this.cencEnabled = cencEnabled;
        this.chongqingEnabled = chongqingEnabled;
        this.notificationConfig = notificationConfig;
        this.minimumIntensity = minimumIntensity;
    }

    int platformConfigVersion() {
        return platformConfigVersion;
    }

    Language language() {
        return language;
    }

    boolean runtimeEnabled() {
        return runtimeEnabled;
    }

    boolean tsunamiEnabled() { return tsunamiEnabled; }
    boolean specialEnabled() { return specialEnabled; }

    boolean jmaEnabled() {
        return jmaEnabled;
    }

    boolean sichuanEnabled() {
        return sichuanEnabled;
    }

    boolean fujianEnabled() {
        return fujianEnabled;
    }

    boolean cwaEnabled() {
        return cwaEnabled;
    }

    boolean cencEnabled() {
        return cencEnabled;
    }

    boolean chongqingEnabled() {
        return chongqingEnabled;
    }

    VelocityNotificationConfig notificationConfig() {
        if (notificationConfig == null) {
            throw new IllegalStateException("Notification configuration is unavailable");
        }
        return notificationConfig;
    }

    VelocityNotificationConfig notificationConfigOrNull() {
        return notificationConfig;
    }

    MinimumIntensity minimumIntensity() {
        return minimumIntensity;
    }
}
