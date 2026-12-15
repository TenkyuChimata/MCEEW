package jp.wolfx.mceew.velocity;

import com.velocitypowered.api.network.ProtocolVersion;
import com.velocitypowered.api.permission.PermissionSubject;
import com.velocitypowered.api.permission.Tristate;
import com.velocitypowered.api.proxy.Player;
import com.velocitypowered.api.proxy.ProxyServer;
import java.time.Duration;
import java.util.Collection;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.Objects;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.TimeUnit;
import jp.wolfx.mceew.notification.BossBarManager;
import jp.wolfx.mceew.notification.BossBarNotice;
import jp.wolfx.mceew.notification.NotificationIntent;
import jp.wolfx.mceew.notification.OrderedNotificationQueue;
import net.kyori.adventure.bossbar.BossBar;
import net.kyori.adventure.key.Key;
import net.kyori.adventure.sound.Sound;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer;
import net.kyori.adventure.title.Title;
import org.slf4j.Logger;

/** Concrete Velocity delivery boundary for platform-neutral notification events. */
final class VelocityNotificationDispatcher implements AutoCloseable {
    private static final String ALL_PERMISSION = "mceew.notify.all";
    private static final long TICK_MILLIS = 50L;
    private static final LegacyComponentSerializer LEGACY =
            LegacyComponentSerializer.legacySection();

    private final ProxyServer proxyServer;
    private final Logger logger;
    private final OrderedNotificationQueue deliveries;
    private final VelocityNotificationConfig config;
    private final VelocityTargetResolver targetResolver;
    private final BossBarManager<Player, BossBar> bossBars;
    private final Set<String> warnedInvalidSoundKeys = ConcurrentHashMap.newKeySet();

    VelocityNotificationDispatcher(
            ProxyServer proxyServer,
            Logger logger,
            VelocityDelayScheduler scheduler,
            VelocityNotificationConfig config
    ) {
        this.proxyServer = Objects.requireNonNull(proxyServer, "proxyServer");
        this.logger = Objects.requireNonNull(logger, "logger");
        this.deliveries = new OrderedNotificationQueue(scheduler, (message, error) -> logger.warn(message, error));
        this.config = Objects.requireNonNull(config, "config");
        targetResolver = new VelocityTargetResolver(proxyServer, config.targets(), logger);
        bossBars = new BossBarManager<>(config.bossBarDurationSeconds(), config.bossBarMaxPerPlayer(),
                new AdventureBars(scheduler, logger));
    }

    boolean dispatch(VelocityNotificationEvent event) {
        return deliveries.submit(() -> deliverIfActive(event));
    }

    boolean dispatchTest(VelocityNotificationEvent event, String warning) {
        return deliveries.submit(() -> {
            deliverIfActive(event);
            deliverTestWarning(warning);
        });
    }

    private void deliverIfActive(VelocityNotificationEvent event) {
        if (deliveries.isClosed()) {
            return;
        }
        NotificationIntent proxyIntent = event.build(config.proxyChannels(event.source()));
        deliverConsole(event, proxyIntent);
        Set<Player> viewers = Collections.newSetFromMap(new IdentityHashMap<>());

        Collection<VelocityTargetResolver.Recipient> recipients;
        try {
            recipients = targetResolver.resolve(event.source());
        } catch (RuntimeException error) {
            logger.error("MCEEW Velocity could not resolve notification targets for {}.",
                    VelocityNotificationSources.key(event.source()), error);
            return;
        }
        for (VelocityTargetResolver.Recipient recipient : recipients) {
            if (deliveries.isClosed()) {
                return;
            }
            try {
                deliverPlayer(event, recipient, viewers);
            } catch (RuntimeException error) {
                logger.warn("MCEEW Velocity could not deliver {} to player {}.",
                        VelocityNotificationSources.key(event.source()),
                        recipient.player().getUniqueId(), error);
            }
        }
        // In particular, a JMA warning can have different recipients from its forecast.
        if (proxyIntent != null) bossBars.retain(proxyIntent.getBossBar(), viewers);
    }

    private void deliverConsole(VelocityNotificationEvent event, NotificationIntent intent) {
        try {
            if (intent != null && intent.isConsoleDelivery()) {
                proxyServer.getConsoleCommandSource().sendMessage(
                        component(intent.getChat().render()));
            }
        } catch (RuntimeException error) {
            logger.warn("MCEEW Velocity could not deliver {} to the proxy console.",
                    VelocityNotificationSources.key(event.source()), error);
        }
    }

    private void deliverTestWarning(String warning) {
        if (deliveries.isClosed()) {
            return;
        }
        try {
            proxyServer.getConsoleCommandSource().sendMessage(component(warning));
        } catch (RuntimeException error) {
            logger.warn("MCEEW Velocity could not deliver the test warning to the proxy console.",
                    error);
        }
        for (Player player : proxyServer.getAllPlayers()) {
            if (deliveries.isClosed()) {
                return;
            }
            try {
                player.sendMessage(component(warning));
            } catch (RuntimeException error) {
                logger.warn("MCEEW Velocity could not deliver the test warning to player {}.",
                        player.getUniqueId(), error);
            }
        }
    }

    private void deliverPlayer(
            VelocityNotificationEvent event,
            VelocityTargetResolver.Recipient recipient,
            Set<Player> viewers
    ) {
        Player player = recipient.player();
        String node = event.source().getPermissionNode();
        boolean checkEach = VelocityNotificationSources.isJmaRealtime(event.source());
        if (!checkEach && !canReceive(player, node)) return;

        VelocityChannelPolicy channels = config.playerChannels(event.source(), recipient.backendName());
        NotificationIntent intent = event.build(channels);
        if (intent == null) return;
        if (intent.getChat() != null && (!checkEach || canReceive(player, node))) {
            safely(event, player, "chat", () -> sendChat(player, intent.getChat()));
        }
        if (intent.getTitle() != null && (!checkEach || canReceive(player, node))) {
            safely(event, player, "title", () -> sendTitle(player, intent.getTitle()));
        }
        if (intent.getSound() != null && (!checkEach || canReceive(player, node))) {
            safely(event, player, "sound", () -> playSound(recipient, intent.getSound()));
        }
        if (channels.bossBar() && intent.getBossBar() != null && (!checkEach || canReceive(player, node))) {
            safely(event, player, "bossbar", () -> deliverBossBar(recipient, intent.getBossBar(), viewers));
        }
    }

    private void deliverBossBar(VelocityTargetResolver.Recipient recipient, BossBarNotice notice, Set<Player> viewers) {
        Player player = recipient.player();
        if (player.getProtocolVersion().getProtocol() < ProtocolVersion.MINECRAFT_1_9.getProtocol()) return;
        // Serialize the final backend check with disconnect and server-switch cleanup.
        synchronized (bossBars) {
            if (!recipient.isCurrent()) return;
            bossBars.accept(player, notice);
            viewers.add(player);
        }
    }

    private boolean canReceive(Player player, String sourcePermission) {
        return hasNotificationPermission(player, ALL_PERMISSION)
                && hasNotificationPermission(player, sourcePermission);
    }

    private static boolean hasNotificationPermission(
            PermissionSubject subject,
            String permission
    ) {
        return subject.getPermissionValue(permission) != Tristate.FALSE;
    }

    private static void sendChat(Player player, NotificationIntent.ChatNotice chat) {
        player.sendMessage(component(chat.render()));
    }

    private static void sendTitle(Player player, NotificationIntent.TitleNotice notice) {
        Title.Times times = Title.Times.times(
                ticks(notice.getFadeInTicks()),
                ticks(notice.getStayTicks()),
                ticks(notice.getFadeOutTicks()));
        player.showTitle(Title.title(
                component(notice.renderTitle()),
                component(notice.renderSubtitle()),
                times));
    }

    private void playSound(
            VelocityTargetResolver.Recipient recipient,
            NotificationIntent.SoundNotice notice
    ) {
        Player player = recipient.player();
        if (recipient.backendName() == null
                || player.getCurrentServer().isEmpty()
                || player.getProtocolVersion().getProtocol()
                < ProtocolVersion.MINECRAFT_1_19_3.getProtocol()) {
            return;
        }

        Key key;
        try {
            key = Key.key(notice.getKey());
        } catch (RuntimeException error) {
            warnInvalidSoundKey(notice.getKey());
            return;
        }
        Sound sound = Sound.sound(
                key,
                Sound.Source.MASTER,
                (float) notice.getVolume(),
                (float) notice.getPitch());
        player.playSound(sound, Sound.Emitter.self());
    }

    private void warnInvalidSoundKey(String soundKey) {
        String printable = String.valueOf(soundKey);
        if (warnedInvalidSoundKeys.add(printable)) {
            logger.warn("Unknown sound type: {}", printable);
        }
    }

    private void safely(
            VelocityNotificationEvent event,
            Player player,
            String channel,
            Runnable delivery
    ) {
        try {
            delivery.run();
        } catch (RuntimeException error) {
            logger.warn("MCEEW Velocity " + channel + " delivery failed for {} to player {}.",
                    VelocityNotificationSources.key(event.source()),
                    player.getUniqueId(),
                    error);
        }
    }

    private static Component component(String legacy) {
        return LEGACY.deserialize(legacy);
    }

    private static Duration ticks(int ticks) {
        return Duration.ofMillis(ticks * TICK_MILLIS);
    }

    private record AdventureBars(VelocityDelayScheduler scheduler, Logger logger)
            implements BossBarManager.Platform<Player, BossBar> {
        @Override
        public BossBar show(Player player, BossBarNotice notice) {
            BossBar bar = BossBar.bossBar(component(notice.title()), notice.progress(),
                    BossBar.Color.valueOf(notice.color().name()), BossBar.Overlay.PROGRESS);
            player.showBossBar(bar);
            return bar;
        }

        @Override
        public void update(BossBar bar, BossBarNotice notice) {
            bar.name(component(notice.title()))
                    .color(BossBar.Color.valueOf(notice.color().name()))
                    .progress(notice.progress());
        }

        @Override
        public void hide(Player player, BossBar bar) {
            try {
                player.hideBossBar(bar);
            } catch (RuntimeException error) {
                logger.warn("MCEEW Velocity could not hide a boss bar for {}.", player.getUniqueId(), error);
            }
        }

        @Override
        public Runnable schedule(Player player, int seconds, Runnable task) {
            return scheduler.schedule(task, seconds, TimeUnit.SECONDS)::cancel;
        }
    }

    void clearBossBars(Player player) {
        bossBars.clear(player);
    }

    @Override
    public void close() {
        deliveries.close();
        bossBars.close();
    }

    boolean isClosed() {
        return deliveries.isClosed();
    }
}
