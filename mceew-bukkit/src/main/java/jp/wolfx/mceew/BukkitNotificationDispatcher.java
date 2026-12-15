package jp.wolfx.mceew;

import jp.wolfx.mceew.notification.NotificationIntent;
import jp.wolfx.mceew.notification.NotificationSource;
import jp.wolfx.mceew.scheduler.PlatformScheduler;
import org.bukkit.Bukkit;
import org.bukkit.boss.BarColor;
import org.bukkit.boss.BarStyle;
import org.bukkit.boss.BossBar;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerQuitEvent;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Consumer;
import java.util.function.Supplier;
import java.util.logging.Logger;
import java.util.regex.Pattern;

/**
 * Delivers platform-neutral notification intents through the Bukkit/Folia APIs.
 */
final class BukkitNotificationDispatcher implements Listener {
    private static final Pattern SOUND_KEY_PATTERN = Pattern.compile(
            "(?:[a-z0-9._-]+:)?[a-z0-9/._-]+"
    );

    private final PlatformScheduler platformScheduler;
    private final Logger logger;
    private final Map<NotificationSource, String> invalidSoundKeys = new ConcurrentHashMap<>();
    private final Consumer<String> consoleSender;
    private final Supplier<BossBar> createBar;
    private volatile BukkitBossBars bossBars;

    BukkitNotificationDispatcher(PlatformScheduler platformScheduler, Logger logger) {
        this(platformScheduler, logger,
                message -> Bukkit.getConsoleSender().sendMessage(message),
                () -> Bukkit.createBossBar("", BarColor.WHITE, BarStyle.SOLID));
    }

    BukkitNotificationDispatcher(
            PlatformScheduler platformScheduler,
            Logger logger,
            Consumer<String> consoleSender,
            Supplier<BossBar> createBar
    ) {
        this.platformScheduler = platformScheduler;
        this.logger = logger;
        this.consoleSender = consoleSender;
        this.createBar = createBar;
    }

    void configureBossBars(boolean enabled, int seconds, int maxPerPlayer) {
        BukkitBossBars previous = bossBars;
        bossBars = enabled ? new BukkitBossBars(platformScheduler, createBar, seconds, maxPerPlayer) : null;
        if (previous != null) previous.close(true);
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        BukkitBossBars bars = bossBars;
        if (bars != null) bars.clear(event.getPlayer());
    }

    void close() {
        BukkitBossBars bars = bossBars;
        bossBars = null;
        if (bars != null) bars.close(false);
    }

    void deliver(NotificationIntent intent) {
        deliverConsole(intent);
        NotificationSource source = intent.getSource();
        if (source == NotificationSource.JMA_ALERT || source == NotificationSource.JMA_FORECAST) {
            deliverJmaPlayers(intent);
        } else {
            deliverPlayers(source, () -> intent);
        }
    }

    private void deliverJmaPlayers(NotificationIntent intent) {
        BukkitBossBars bars = bossBars;
        platformScheduler.forEachPlayer(player -> {
            if (intent.getChat() != null
                    && canReceive(player, intent.getPermissionNode())) {
                player.sendMessage(intent.getChat().render());
            }
            if (intent.getTitle() != null
                    && canReceive(player, intent.getPermissionNode())) {
                sendTitle(player, intent.getTitle());
            }
            if (intent.getSound() != null
                    && canReceive(player, intent.getPermissionNode())) {
                playSound(player, intent.getSource(), intent.getSound());
            }
            if (bars != null && intent.getBossBar() != null) {
                bars.deliver(player, intent.getBossBar(), canReceive(player, intent.getPermissionNode()));
            }
        });
    }

    void deliverBulletin(NotificationSource source, Supplier<NotificationIntent> intentSupplier) {
        // Recheck a tsunami lease when the scheduled task actually reaches the console/player.
        platformScheduler.runGlobal(() -> {
            NotificationIntent intent = intentSupplier.get();
            if (intent.isConsoleDelivery()) consoleSender.accept(intent.getChat().render());
        });
        deliverPlayers(source, intentSupplier);
    }

    private void deliverPlayers(NotificationSource source, Supplier<NotificationIntent> intentSupplier) {
        BukkitBossBars bars = bossBars;
        platformScheduler.forEachPlayer(player -> {
            boolean allowed = canReceive(player, source.getPermissionNode());
            NotificationIntent intent = intentSupplier.get();
            if (allowed) {
                if (intent.getChat() != null) {
                    player.sendMessage(intent.getChat().render());
                }
                if (intent.getTitle() != null) {
                    sendTitle(player, intent.getTitle());
                }
                if (intent.getSound() != null) {
                    playSound(player, intent.getSource(), intent.getSound());
                }
            }
            if (bars != null && intent.getBossBar() != null) {
                bars.deliver(player, intent.getBossBar(), allowed);
            }
        });
    }

    void deliverTestWarning(String message) {
        sendConsoleMessage(message);
        platformScheduler.forEachPlayer(player -> player.sendMessage(message));
    }

    private boolean canReceive(Player player, String node) {
        return player.hasPermission("mceew.notify.all") && player.hasPermission(node);
    }

    private void deliverConsole(NotificationIntent intent) {
        if (intent.isConsoleDelivery()) {
            sendConsoleMessage(intent.getChat().render());
        }
    }

    private void sendConsoleMessage(String message) {
        platformScheduler.runGlobal(() -> consoleSender.accept(message));
    }

    private void sendTitle(Player player, NotificationIntent.TitleNotice title) {
        player.sendTitle(
                title.renderTitle(),
                title.renderSubtitle(),
                title.getFadeInTicks(),
                title.getStayTicks(),
                title.getFadeOutTicks()
        );
    }

    private void playSound(Player player, NotificationSource source, NotificationIntent.SoundNotice sound) {
        String soundKey = sound.getKey();
        if (soundKey == null || !SOUND_KEY_PATTERN.matcher(soundKey).matches()) {
            warnInvalidSound(source, soundKey);
            return;
        }
        try {
            player.playSound(
                    player.getLocation(),
                    soundKey,
                    (float) sound.getVolume(),
                    (float) sound.getPitch()
            );
        } catch (IllegalArgumentException exception) {
            warnInvalidSound(source, soundKey);
        }
    }

    private void warnInvalidSound(NotificationSource source, String key) {
        String printable = String.valueOf(key);
        if (!printable.equals(invalidSoundKeys.put(source, printable))) {
            logger.warning("Unknown sound type: " + printable);
        }
    }
}
