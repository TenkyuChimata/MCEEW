package jp.wolfx.mceew.bungeecord;

import java.util.Objects;
import jp.wolfx.mceew.BungeeMessageProcessor;
import jp.wolfx.mceew.notification.EewExample;
import jp.wolfx.mceew.format.LegacyTextFormatter;
import jp.wolfx.mceew.message.RealtimeEewEvent;
import jp.wolfx.mceew.notification.NotificationIntent;
import jp.wolfx.mceew.notification.NotificationIntentFactory;
import jp.wolfx.mceew.notification.NotificationProfile;
import jp.wolfx.mceew.jma.JmaBulletin;
import jp.wolfx.mceew.notification.NotificationSource;

/** Converts eligible processing results into deferred, Bungee-delivered core intents. */
final class BungeeNotificationOrchestrator implements BungeeNotificationSink {
    private final BungeeConfigSnapshot config;
    private final BungeeNotificationDispatcher dispatcher;

    BungeeNotificationOrchestrator(
            BungeeConfigSnapshot config,
            BungeeNotificationDispatcher dispatcher
    ) {
        this.config = Objects.requireNonNull(config, "config");
        this.dispatcher = Objects.requireNonNull(dispatcher, "dispatcher");
    }

    @Override
    public void accept(BungeeMessageProcessor.ProcessingResult result) {
        if (result.outcome() == BungeeMessageProcessor.Outcome.JMA_BULLETINS) {
            for (JmaBulletin notice : result.bulletins()) dispatcher.dispatch(bulletin(notice));
        } else if (result.outcome() == BungeeMessageProcessor.Outcome.FRESH_REALTIME) {
            dispatcher.dispatch(realtime(result.realtimeEvent()));
        } else if (result.outcome() == BungeeMessageProcessor.Outcome.CACHE_CHANGED) {
            dispatcher.dispatch(earthquakeList(result.earthquakeList()));
        }
    }

    @Override
    public boolean dispatchTest(String sourceKey) {
        NotificationSource source = JmaBulletin.commandSource(sourceKey);
        if (source != null) {
            JmaBulletin example = JmaBulletin.test(source);
            return dispatcher.dispatch(bulletin(example));
        }
        EewExample example = EewExample.forCommand(sourceKey);
        if (example == null) throw new IllegalArgumentException("Unknown test source: " + sourceKey);
        BungeeNotificationEvent event = deferred(example.source(), channels -> example.notice(
                config.timeFormat(), profile(example.source()), channels.broadcast(), channels.title(), false));
        return dispatcher.dispatchTest(event, config.language().text("test.warning"));
    }

    private BungeeNotificationEvent bulletin(JmaBulletin notice) {
        NotificationSource source = notice.source();
        return deferred(source, channels -> NotificationIntentFactory.fromBulletin(
                notice, profile(source), channels.broadcast(), channels.title(), false));
    }

    private BungeeNotificationEvent realtime(RealtimeEewEvent event) {
        NotificationSource source = event.notificationSource();
        NotificationProfile profile = profile(source);
        return deferred(source, channels -> NotificationIntentFactory.fromRealtime(
                event, config.timeFormat(), channels.broadcast(), channels.title(), false, profile));
    }

    private BungeeNotificationEvent earthquakeList(
            BungeeMessageProcessor.EarthquakeListPresentation presentation
    ) {
        NotificationSource source = presentation.source();
        String template = LegacyTextFormatter.legacyColors(config.source(source).message());
        return deferred(source, channels -> NotificationIntentFactory.earthquakeList(
                source, true, channels.broadcast(), () -> presentation.render(template))
                .orElse(null));
    }

    private NotificationProfile profile(NotificationSource source) {
        BungeeConfigSnapshot.SourceSettings settings = config.source(source);
        return new NotificationProfile(
                LegacyTextFormatter.legacyColors(settings.message()),
                LegacyTextFormatter.legacyColors(settings.title()),
                LegacyTextFormatter.legacyColors(settings.subtitle()),
                null,
                0.0,
                0.0);
    }

    private static BungeeNotificationEvent deferred(
            NotificationSource source,
            IntentBuilder builder
    ) {
        return new BungeeNotificationEvent() {
            // One ordered delivery, with four possible chat/title combinations.
            private final NotificationIntent[] intents = new NotificationIntent[4];

            @Override
            public NotificationSource source() {
                return source;
            }

            @Override
            public NotificationIntent build(BungeeConfigSnapshot.ChannelPolicy channels) {
                // These bulletins may expire or be superseded between recipients.
                if (source == NotificationSource.JMA_TSUNAMI || source == NotificationSource.JMA_SPECIAL_EQ) {
                    return builder.build(channels);
                }
                int index = (channels.broadcast() ? 1 : 0) | (channels.title() ? 2 : 0);
                if (intents[index] == null) intents[index] = builder.build(channels);
                return intents[index];
            }
        };
    }

    @Override
    public void close() {
        dispatcher.close();
    }

    BungeeNotificationDispatcher dispatcher() {
        return dispatcher;
    }

    @FunctionalInterface
    private interface IntentBuilder {
        NotificationIntent build(BungeeConfigSnapshot.ChannelPolicy channels);
    }
}
