package jp.wolfx.mceew.velocity;

import java.util.Objects;
import jp.wolfx.mceew.VelocityMessageProcessor;
import jp.wolfx.mceew.notification.EewExample;
import jp.wolfx.mceew.message.JmaEewEvent;
import jp.wolfx.mceew.message.RealtimeEewEvent;
import jp.wolfx.mceew.notification.NotificationIntent;
import jp.wolfx.mceew.notification.NotificationIntentFactory;
import jp.wolfx.mceew.notification.NotificationProfile;
import jp.wolfx.mceew.jma.JmaBulletin;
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

    boolean dispatchTest(String sourceKey) {
        NotificationSource source = JmaBulletin.commandSource(sourceKey);
        if (source != null) {
            JmaBulletin example = JmaBulletin.test(source);
            return dispatcher.dispatch(bulletin(example));
        }
        EewExample example = EewExample.forCommand(sourceKey);
        if (example == null) throw new IllegalArgumentException("Unknown test source: " + sourceKey);
        VelocityNotificationEvent.DeliveryStyle style = example.isJma()
                ? VelocityNotificationEvent.DeliveryStyle.JMA : VelocityNotificationEvent.DeliveryStyle.REGIONAL;
        VelocityNotificationEvent event = deferred(example.source(), style, channels -> example.notice(
                config.timeFormat(), config.source(example.source()).profile(), channels.chat(), channels.title(), channels.sound()));
        return dispatcher.dispatchTest(event, EewExample.WARNING);
    }

    private VelocityNotificationEvent bulletin(JmaBulletin notice) {
        NotificationSource source = notice.source();
        return deferred(source, VelocityNotificationEvent.DeliveryStyle.REGIONAL, channels -> NotificationIntentFactory.fromBulletin(
                notice, config.source(source).profile(), channels.chat(), channels.title(), channels.sound()));
    }

    private VelocityNotificationEvent realtime(RealtimeEewEvent event) {
        NotificationSource source = event.notificationSource();
        NotificationProfile profile = config.source(source).profile();
        VelocityNotificationEvent.DeliveryStyle style = event instanceof JmaEewEvent
                ? VelocityNotificationEvent.DeliveryStyle.JMA : VelocityNotificationEvent.DeliveryStyle.REGIONAL;
        return deferred(source, style, channels -> NotificationIntentFactory.fromRealtime(
                event, config.timeFormat(), channels.chat(), channels.title(), channels.sound(), profile));
    }

    private VelocityNotificationEvent earthquakeList(
            VelocityMessageProcessor.EarthquakeListPresentation presentation
    ) {
        NotificationSource source = presentation.source();
        String template = config.source(source).earthquakeListTemplate();
        return deferred(source, VelocityNotificationEvent.DeliveryStyle.EARTHQUAKE_LIST,
                channels -> NotificationIntentFactory.earthquakeList(
                        source, true, channels.chat(), () -> presentation.render(template))
                        .orElse(null));
    }

    private static VelocityNotificationEvent deferred(
            NotificationSource source,
            VelocityNotificationEvent.DeliveryStyle style,
            IntentBuilder builder
    ) {
        return new VelocityNotificationEvent() {
            @Override
            public NotificationSource source() {
                return source;
            }

            @Override
            public DeliveryStyle deliveryStyle() {
                return style;
            }

            @Override
            public NotificationIntent build(VelocityChannelPolicy channels) {
                return builder.build(channels);
            }
        };
    }

    @Override
    public void close() {
        dispatcher.close();
    }

    @FunctionalInterface
    private interface IntentBuilder {
        NotificationIntent build(VelocityChannelPolicy channels);
    }
}
