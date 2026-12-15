package jp.wolfx.mceew.velocity;

import java.util.HashMap;
import java.util.Map;
import java.util.function.Function;
import jp.wolfx.mceew.notification.NotificationIntent;
import jp.wolfx.mceew.notification.NotificationSource;

/** Built on the ordered delivery queue, once per distinct channel policy. */
final class VelocityNotificationEvent {
    private final NotificationSource source;
    private final Function<VelocityChannelPolicy, NotificationIntent> builder;
    private final Map<VelocityChannelPolicy, NotificationIntent> intents = new HashMap<>();

    VelocityNotificationEvent(NotificationSource source, Function<VelocityChannelPolicy, NotificationIntent> builder) {
        this.source = source;
        this.builder = builder;
    }

    NotificationSource source() {
        return source;
    }

    NotificationIntent build(VelocityChannelPolicy channels) {
        // A bulletin can expire or be superseded between recipients.
        if (source == NotificationSource.JMA_TSUNAMI || source == NotificationSource.JMA_SPECIAL_EQ) {
            return builder.apply(channels);
        }
        return intents.computeIfAbsent(channels, builder);
    }
}
