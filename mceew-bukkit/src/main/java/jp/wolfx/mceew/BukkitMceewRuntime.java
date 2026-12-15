package jp.wolfx.mceew;

import java.time.format.DateTimeFormatter;
import java.util.EnumMap;
import java.util.Objects;
import jp.wolfx.mceew.format.EarthquakeTimeFormatter;
import jp.wolfx.mceew.format.LegacyTextFormatter;
import jp.wolfx.mceew.i18n.Language;
import jp.wolfx.mceew.jma.JmaBulletin;
import jp.wolfx.mceew.message.MinimumIntensity;
import jp.wolfx.mceew.message.RealtimeEewEvent;
import jp.wolfx.mceew.notification.EewExample;
import jp.wolfx.mceew.notification.NotificationIntentFactory;
import jp.wolfx.mceew.notification.NotificationProfile;
import jp.wolfx.mceew.notification.NotificationSource;
import jp.wolfx.mceew.websocket.WebSocketConnectionManager.DelayScheduler;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.FileConfiguration;

/** Publishes complete configuration snapshots to command, WebSocket and scheduler threads. */
final class BukkitMceewRuntime {
    private final EarthquakeInfoCache earthquakeInfoCache;
    private final WolfxMessageProcessor processor;
    private final BukkitNotificationDispatcher notificationDispatcher;
    private volatile Settings settings;

    BukkitMceewRuntime(EarthquakeInfoCache cache, BukkitNotificationDispatcher dispatcher) {
        earthquakeInfoCache = Objects.requireNonNull(cache);
        processor = new WolfxMessageProcessor(cache, null, EarthquakeTimeFormatter::isFresh);
        notificationDispatcher = Objects.requireNonNull(dispatcher);
    }

    synchronized void applyConfiguration(FileConfiguration configuration) {
        Settings next = new Settings(configuration);
        notificationDispatcher.configureBossBars(configuration.getBoolean("Action.bossbar", true),
                positiveInteger(configuration, "BossBar.duration_seconds"),
                positiveInteger(configuration, "BossBar.max_per_player"));
        settings = next;
        // Bukkit reconnects after reload. The next verified snapshot announces any newly enabled alert.
        if (!settings.policy.bulletinEnabled(NotificationSource.JMA_TSUNAMI)) {
            processor.configureTsunamiNotifications(settings.policy);
        }
    }

    private static int positiveInteger(FileConfiguration config, String path) {
        if (!config.isInt(path) || config.getInt(path) <= 0) {
            throw new IllegalArgumentException(path + " must be a positive integer");
        }
        return config.getInt(path);
    }

    Language language() {
        Settings current = settings;
        return current == null ? Language.resolve("auto") : current.language;
    }

    private static final class Settings {
        final Language language;
        final WolfxMessageProcessor.ProcessingPolicy policy;
        final String timeFormat;
        final boolean broadcast;
        final boolean listBroadcast;
        final boolean title;
        final boolean alert;
        final EnumMap<NotificationSource, BulletinChannels> bulletinChannels = new EnumMap<>(NotificationSource.class);
        final boolean jmaList;
        final boolean cencList;
        final String jmaTemplate;
        final String cencTemplate;
        final EnumMap<NotificationSource, NotificationProfile> profiles = new EnumMap<>(NotificationSource.class);

        Settings(FileConfiguration config) {
            language = Language.resolve(config.get("language"));
            timeFormat = Objects.requireNonNull(config.getString("time_format"));
            DateTimeFormatter.ofPattern(timeFormat);
            Object minimums = config.get(MinimumIntensity.CONFIG_KEY, null);
            if (minimums instanceof ConfigurationSection) {
                minimums = ((ConfigurationSection) minimums).getValues(false);
            }
            policy = new WolfxMessageProcessor.ProcessingPolicy(
                    config.getBoolean("enable_jp"), config.getBoolean("enable_sc"),
                    config.getBoolean("enable_fj"), config.getBoolean("enable_cwa"),
                    config.getBoolean("enable_cenceew"), config.getBoolean("enable_cq"), timeFormat,
                    MinimumIntensity.fromConfig(minimums), config.getBoolean("enable_jma_tsunami", true),
                    config.getBoolean("enable_jma_special_eq", true));
            broadcast = config.getBoolean("Action.broadcast");
            listBroadcast = config.getBoolean("Action.list_broadcast", true);
            title = config.getBoolean("Action.title");
            alert = config.getBoolean("Action.alert");
            jmaList = config.getBoolean("Action.jma");
            cencList = config.getBoolean("Action.cenc");
            jmaTemplate = template(config, "Message.Jma.broadcast");
            cencTemplate = template(config, "Message.Cenc.broadcast");
            addBulletin(config, NotificationSource.JMA_TSUNAMI, "Tsunami");
            addBulletin(config, NotificationSource.JMA_SPECIAL_EQ, "SpecialEarthquake");
            profiles.put(NotificationSource.JMA_ALERT, profile(config, "Alert"));
            profiles.put(NotificationSource.JMA_FORECAST, profile(config, "Forecast"));
            profiles.put(NotificationSource.SICHUAN_EEW, profile(config, "Sichuan"));
            profiles.put(NotificationSource.FUJIAN_EEW, profile(config, "Fjea"));
            profiles.put(NotificationSource.CWA_EEW, profile(config, "Cwa"));
            profiles.put(NotificationSource.CENC_EEW, profile(config, "CencEEW"));
            profiles.put(NotificationSource.CHONGQING_EEW, profile(config, "Chongqing"));
        }

        private void addBulletin(FileConfiguration config, NotificationSource source, String key) {
            profiles.put(source, profile(config, key));
            bulletinChannels.put(source, new BulletinChannels(config, key));
        }

        private static String template(FileConfiguration config, String path) {
            return LegacyTextFormatter.legacyColors(Objects.requireNonNull(config.getString(path), path));
        }

        private static NotificationProfile profile(FileConfiguration config, String name) {
            String message = "Message." + name;
            String sound = "Sound." + name;
            return new NotificationProfile(template(config, message + ".broadcast"),
                    template(config, message + ".title"), template(config, message + ".subtitle"),
                    config.getString(sound + ".type"), config.getDouble(sound + ".volume"),
                    config.getDouble(sound + ".pitch"));
        }
    }

    private static final class BulletinChannels {
        final boolean broadcast;
        final boolean title;
        final boolean sound;

        BulletinChannels(FileConfiguration config, String key) {
            String path = "Action." + key + ".";
            broadcast = config.getBoolean(path + "broadcast", true);
            title = config.getBoolean(path + "title", true);
            sound = config.getBoolean(path + "alert", true);
        }
    }

    void monitorTsunamiDeadlines(DelayScheduler scheduler) {
        processor.monitorTsunamiDeadlines(scheduler, result -> result.bulletins().forEach(this::deliverBulletin));
    }

    void stopTsunamiDeadlines() {
        processor.stopTsunamiDeadlines();
    }

    void connectionChanged(boolean open) {
        processor.connectionChanged(open);
    }

    String bulletinInformation(NotificationSource source, String product) {
        Settings current = settings;
        return processor.bulletinInformation(source, current.timeFormat, product, current.language);
    }

    void deliverBulletin(JmaBulletin bulletin) {
        NotificationSource source = bulletin.source();
        notificationDispatcher.deliverBulletin(source, () -> {
            Settings current = settings;
            boolean enabled = bulletin.isTest() || current.policy.bulletinEnabled(source);
            BulletinChannels channels = current.bulletinChannels.get(source);
            return NotificationIntentFactory.fromBulletin(bulletin, current.profiles.get(source),
                    enabled && current.broadcast && channels.broadcast, enabled && current.title && channels.title,
                    enabled && current.alert && channels.sound);
        });
    }

    synchronized void handleWebSocketMessage(String message) {
        Settings current = settings;
        WolfxMessageProcessor.ProcessingResult result = processor.process(message, current.policy);
        if (result.outcome() == WolfxMessageProcessor.Outcome.JMA_BULLETINS) {
            result.bulletins().forEach(this::deliverBulletin);
        } else if (result.outcome() == WolfxMessageProcessor.Outcome.FRESH_REALTIME) {
            RealtimeEewEvent event = result.realtimeEvent();
            NotificationSource source = event.notificationSource();
            notificationDispatcher.deliver(NotificationIntentFactory.fromRealtime(
                    event, current.timeFormat, current.broadcast, current.title, current.alert,
                    current.profiles.get(source)));
        } else if (result.outcome() == WolfxMessageProcessor.Outcome.CACHE_CHANGED) {
            WolfxMessageProcessor.EarthquakeListPresentation list = result.earthquakeList();
            boolean jma = list.source() == NotificationSource.JMA_EARTHQUAKE_LIST;
            if (jma ? current.jmaList : current.cencList) {
                notificationDispatcher.deliver(NotificationIntentFactory.earthquakeList(
                        list, current.listBroadcast, jma ? current.jmaTemplate : current.cencTemplate));
            }
        }
    }

    synchronized void eewTest(EewExample example) {
        Settings current = settings;
        notificationDispatcher.deliver(example.notice(current.timeFormat, current.profiles.get(example.source()),
                current.broadcast, current.title, current.alert));
        notificationDispatcher.deliverTestWarning(current.language.text("test.warning"));
    }

    String earthquakeInfo(boolean cenc) {
        Settings current = settings;
        EarthquakeInfoCache.Snapshot value = cenc ? earthquakeInfoCache.getCenc() : earthquakeInfoCache.getJma();
        return value == null ? current.language.text("info.empty")
                : value.format(cenc ? current.cencTemplate : current.jmaTemplate, current.timeFormat);
    }

    EarthquakeInfoCache earthquakeInfoCache() {
        return earthquakeInfoCache;
    }
}
