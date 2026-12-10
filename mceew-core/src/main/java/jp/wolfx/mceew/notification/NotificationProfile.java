package jp.wolfx.mceew.notification;

/**
 * Immutable runtime templates and sound settings for one real-time notification path.
 */
public final class NotificationProfile {
    private final String broadcastTemplate;
    private final String titleTemplate;
    private final String subtitleTemplate;
    private final String soundKey;
    private final double soundVolume;
    private final double soundPitch;
    private final boolean test;

    public NotificationProfile(
            String broadcastTemplate,
            String titleTemplate,
            String subtitleTemplate,
            String soundKey,
            double soundVolume,
            double soundPitch
    ) {
        this(broadcastTemplate, titleTemplate, subtitleTemplate, soundKey, soundVolume, soundPitch, false);
    }

    private NotificationProfile(String broadcastTemplate, String titleTemplate, String subtitleTemplate,
            String soundKey, double soundVolume, double soundPitch, boolean test) {
        this.test = test;
        this.broadcastTemplate = broadcastTemplate;
        this.titleTemplate = titleTemplate;
        this.subtitleTemplate = subtitleTemplate;
        this.soundKey = soundKey;
        this.soundVolume = soundVolume;
        this.soundPitch = soundPitch;
    }

    NotificationProfile markedForTest(String marker) {
        return new NotificationProfile(marker + broadcastTemplate, marker + titleTemplate, marker + subtitleTemplate,
                soundKey, soundVolume, soundPitch, true);
    }

    String screenTitle(NotificationSource source) {
        return source.screenTitle(test);
    }

    String getBroadcastTemplate() {
        return broadcastTemplate;
    }

    String getTitleTemplate() {
        return titleTemplate;
    }

    String getSubtitleTemplate() {
        return subtitleTemplate;
    }

    String getSoundKey() {
        return soundKey;
    }

    double getSoundVolume() {
        return soundVolume;
    }

    double getSoundPitch() {
        return soundPitch;
    }
}
