package jp.wolfx.mceew.bungeecord;

import java.util.Collection;
import java.util.Objects;
import jp.wolfx.mceew.notification.OrderedNotificationQueue;
import java.util.logging.Level;
import java.util.logging.Logger;
import jp.wolfx.mceew.notification.NotificationIntent;

/** Schedules and isolates Bungee player/console delivery for core notification intents. */
final class BungeeNotificationDispatcher implements AutoCloseable {
    private final BungeeNotificationPlatform platform;
    private final OrderedNotificationQueue deliveries;
    private final BungeeConfigSnapshot config;
    private final Logger logger;
    private final BungeeTargetResolver targetResolver;

    BungeeNotificationDispatcher(
            BungeeNotificationPlatform platform,
            BungeeDelayScheduler scheduler,
            BungeeConfigSnapshot config,
            Logger logger
    ) {
        this.platform = Objects.requireNonNull(platform, "platform");
        this.deliveries = new OrderedNotificationQueue(scheduler, (message, error) -> logger.log(Level.WARNING, message, error));
        this.config = Objects.requireNonNull(config, "config");
        this.logger = Objects.requireNonNull(logger, "logger");
        targetResolver = new BungeeTargetResolver(platform, config, logger);
    }

    boolean dispatch(BungeeNotificationEvent event) {
        return deliveries.submit(() -> deliverIfActive(event));
    }

    boolean dispatchTest(BungeeNotificationEvent event, String warning) {
        return deliveries.submit(() -> {
            deliverIfActive(event);
            deliverTestWarning(warning);
        });
    }

    private void deliverIfActive(BungeeNotificationEvent event) {
        if (deliveries.isClosed()) {
            return;
        }
        deliverConsole(event);

        Collection<BungeeTargetResolver.Recipient> recipients;
        try {
            recipients = targetResolver.resolve(event.source());
        } catch (RuntimeException error) {
            logger.log(Level.WARNING,
                    "MCEEW BungeeCord could not resolve notification targets for "
                            + BungeeNotificationSources.key(event.source()) + ".",
                    error);
            return;
        }
        for (BungeeTargetResolver.Recipient recipient : recipients) {
            if (deliveries.isClosed()) {
                return;
            }
            try {
                deliverPlayer(event, recipient);
            } catch (RuntimeException error) {
                logger.log(Level.WARNING,
                        "MCEEW BungeeCord could not deliver "
                                + BungeeNotificationSources.key(event.source())
                                + " to player " + playerIdentifier(recipient.player()) + ".",
                        error);
            }
        }
    }

    private void deliverConsole(BungeeNotificationEvent event) {
        try {
            NotificationIntent intent = event.build(config.proxyChannels(event.source()));
            if (intent != null && intent.isConsoleDelivery()) {
                platform.sendConsole(intent.getChat().render());
            }
        } catch (RuntimeException error) {
            logger.log(Level.WARNING,
                    "MCEEW BungeeCord could not deliver "
                            + BungeeNotificationSources.key(event.source())
                            + " to the proxy console.",
                    error);
        }
    }

    private void deliverPlayer(
            BungeeNotificationEvent event,
            BungeeTargetResolver.Recipient recipient
    ) {
        BungeeNotificationPlatform.Player player = recipient.player();
        if (player.hasPermission(BungeePermissions.SUPPRESS_ALL)
                || player.hasPermission(BungeePermissions.suppressionFor(event.source()))) {
            return;
        }

        NotificationIntent intent = event.build(
                config.playerChannels(event.source(), recipient.backendName()));
        if (intent == null) {
            return;
        }
        if (intent.getChat() != null) {
            safely(event, player, "chat", () -> player.sendChat(intent.getChat().render()));
        }
        if (intent.getTitle() != null) {
            safely(event, player, "title", () -> player.sendTitle(
                    intent.getTitle().renderTitle(),
                    intent.getTitle().renderSubtitle(),
                    intent.getTitle().getFadeInTicks(),
                    intent.getTitle().getStayTicks(),
                    intent.getTitle().getFadeOutTicks()));
        }
    }

    private void deliverTestWarning(String warning) {
        if (deliveries.isClosed()) {
            return;
        }
        try {
            platform.sendConsole(warning);
        } catch (RuntimeException error) {
            logger.log(Level.WARNING,
                    "MCEEW BungeeCord could not deliver the test warning to the proxy console.",
                    error);
        }

        Collection<BungeeNotificationPlatform.Player> players;
        try {
            players = platform.onlinePlayers();
        } catch (RuntimeException error) {
            logger.log(Level.WARNING,
                    "MCEEW BungeeCord could not enumerate players for the test warning.", error);
            return;
        }
        for (BungeeNotificationPlatform.Player player : players) {
            if (deliveries.isClosed()) {
                return;
            }
            try {
                player.sendChat(warning);
            } catch (RuntimeException error) {
                logger.log(Level.WARNING,
                        "MCEEW BungeeCord could not deliver the test warning to player "
                                + playerIdentifier(player) + ".",
                        error);
            }
        }
    }

    private void safely(
            BungeeNotificationEvent event,
            BungeeNotificationPlatform.Player player,
            String channel,
            Runnable delivery
    ) {
        try {
            delivery.run();
        } catch (RuntimeException error) {
            logger.log(Level.WARNING,
                    "MCEEW BungeeCord " + channel + " delivery failed for "
                            + BungeeNotificationSources.key(event.source())
                            + " to player " + playerIdentifier(player) + ".",
                    error);
        }
    }

    private static String playerIdentifier(BungeeNotificationPlatform.Player player) {
        try {
            return String.valueOf(player.uniqueId());
        } catch (RuntimeException ignored) {
            return "<disconnected>";
        }
    }

    @Override
    public void close() {
        deliveries.close();
    }

    boolean isClosed() {
        return deliveries.isClosed();
    }
}
