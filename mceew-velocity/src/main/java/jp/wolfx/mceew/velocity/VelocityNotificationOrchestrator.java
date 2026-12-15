package jp.wolfx.mceew.velocity;

import com.velocitypowered.api.proxy.Player;
import java.util.Objects;
import jp.wolfx.mceew.VelocityMessageProcessor;
import jp.wolfx.mceew.i18n.Language;
import jp.wolfx.mceew.jma.JmaBulletin;
import jp.wolfx.mceew.message.RealtimeEewEvent;
import jp.wolfx.mceew.notification.EewExample;
import jp.wolfx.mceew.notification.NotificationIntentFactory;
import jp.wolfx.mceew.notification.NotificationProfile;
import jp.wolfx.mceew.notification.NotificationSource;

/** Converts fresh/cache-changed processing results into deferred notification events. */
final class VelocityNotificationOrchestrator implements AutoCloseable {
    private final VelocityNotificationConfig config;
    private final VelocityNotificationDispatcher dispatcher;

    VelocityNotificationOrchestrator(
            VelocityNotificationConfig config,
            VelocityNotificationDispatcher dispatcher
    ) {
        this.config = Objects.requireNonNull(config, "config");
        this.dispatcher = Objects.requireNonNull(dispatcher, "dispatcher");
    }

    void accept(VelocityMessageProcessor.ProcessingResult result) {
        if (result.outcome() == VelocityMessageProcessor.Outcome.JMA_BULLETINS) {
            for (JmaBulletin notice : result.bulletins()) dispatcher.dispatch(bulletin(notice));
        } else if (result.outcome() == VelocityMessageProcessor.Outcome.FRESH_REALTIME) {
            dispatcher.dispatch(realtime(result.realtimeEvent()));
        } else if (result.outcome() == VelocityMessageProcessor.Outcome.CACHE_CHANGED) {
            dispatcher.dispatch(earthquakeList(result.earthquakeList()));
        }
    }

    boolean dispatchTest(String sourceKey, Language language) {
        NotificationSource source = JmaBulletin.commandSource(sourceKey);
        if (source != null) {
            JmaBulletin example = JmaBulletin.test(source);
            return dispatcher.dispatch(bulletin(example));
        }
        EewExample example = EewExample.forCommand(sourceKey);
        if (example == null) throw new IllegalArgumentException("Unknown test source: " + sourceKey);
        VelocityNotificationEvent event = new VelocityNotificationEvent(example.source(), channels -> example.notice(
                config.timeFormat(), config.source(example.source()).profile(), channels.chat(), channels.title(), channels.sound()));
        return dispatcher.dispatchTest(event, language.text("test.warning"));
    }

    private VelocityNotificationEvent bulletin(JmaBulletin notice) {
        NotificationSource source = notice.source();
        return new VelocityNotificationEvent(source, channels -> NotificationIntentFactory.fromBulletin(
                notice, config.source(source).profile(), channels.chat(), channels.title(), channels.sound()));
    }

    private VelocityNotificationEvent realtime(RealtimeEewEvent event) {
        NotificationSource source = event.notificationSource();
        NotificationProfile profile = config.source(source).profile();
        return new VelocityNotificationEvent(source, channels -> NotificationIntentFactory.fromRealtime(
                event, config.timeFormat(), channels.chat(), channels.title(), channels.sound(), profile));
    }

    private VelocityNotificationEvent earthquakeList(
            VelocityMessageProcessor.EarthquakeListPresentation presentation
    ) {
        NotificationSource source = presentation.source();
        String template = config.source(source).earthquakeListTemplate();
        return new VelocityNotificationEvent(source,
                channels -> NotificationIntentFactory.earthquakeList(presentation, channels.chat(), template));
    }

    void clearBossBars(Player player) {
        dispatcher.clearBossBars(player);
    }

    @Override
    public void close() {
        dispatcher.close();
    }
}
