package jp.wolfx.mceew;

import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.util.EnumMap;
import java.util.Objects;
import java.util.function.Supplier;
import jp.wolfx.mceew.format.EarthquakeTimeFormatter;
import jp.wolfx.mceew.format.LegacyTextFormatter;
import jp.wolfx.mceew.message.JmaEewEvent;
import jp.wolfx.mceew.message.MinimumIntensity;
import jp.wolfx.mceew.message.RealtimeEewEvent;
import jp.wolfx.mceew.notification.NotificationIntent;
import jp.wolfx.mceew.notification.NotificationIntentFactory;
import jp.wolfx.mceew.notification.NotificationProfile;
import jp.wolfx.mceew.jma.JmaBulletin;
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

    void applyConfiguration(FileConfiguration configuration) {
        settings = new Settings(configuration);
        // Bukkit reconnects after reload. The next verified snapshot announces any newly enabled alert.
        if (!settings.policy.bulletinEnabled(NotificationSource.JMA_TSUNAMI)) {
            processor.configureTsunamiNotifications(settings.policy);
        }
    }

    private static final class Settings {
        final WolfxMessageProcessor.ProcessingPolicy policy;
        final String timeFormat;
        final boolean broadcast;
        final boolean title;
        final boolean alert;
        final EnumMap<NotificationSource, BulletinChannels> bulletinChannels = new EnumMap<>(NotificationSource.class);
        final boolean jmaList;
        final boolean cencList;
        final String jmaTemplate;
        final String cencTemplate;
        final EnumMap<NotificationSource, NotificationProfile> profiles = new EnumMap<>(NotificationSource.class);

        Settings(FileConfiguration config) {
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
        return processor.bulletinInformation(source, settings.timeFormat, product);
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

    void handleWebSocketMessage(String message) {
        Settings current = settings;
        WolfxMessageProcessor.ProcessingResult result = processor.process(message, current.policy);
        if (result.outcome() == WolfxMessageProcessor.Outcome.JMA_BULLETINS) {
            result.bulletins().forEach(this::deliverBulletin);
        } else if (result.outcome() == WolfxMessageProcessor.Outcome.FRESH_REALTIME) {
            RealtimeEewEvent event = result.realtimeEvent();
            NotificationSource source = event.notificationSource();
            Supplier<NotificationIntent> notice = () -> {
                Settings delivery = settings;
                return NotificationIntentFactory.fromRealtime(event, delivery.timeFormat, delivery.broadcast,
                        delivery.title, delivery.alert, delivery.profiles.get(source));
            };
            if (event instanceof JmaEewEvent) {
                notificationDispatcher.deliverJma(notice);
            } else {
                notificationDispatcher.deliverRegional(source, notice);
            }
        } else if (result.outcome() == WolfxMessageProcessor.Outcome.CACHE_CHANGED) {
            WolfxMessageProcessor.EarthquakeListPresentation list = result.earthquakeList();
            boolean jma = list.source() == NotificationSource.JMA_EARTHQUAKE_LIST;
            NotificationIntentFactory.earthquakeList(list.source(), true, jma ? current.jmaList : current.cencList,
                    () -> list.render(jma ? current.jmaTemplate : current.cencTemplate))
                    .ifPresent(notificationDispatcher::deliverEarthquakeList);
        }
    }

    void eewTest(int flag) {
        if (flag == 1) {
            String flags = "警報";
            String originTimeStr = "2024/01/01 16:10:08";
            String reportTime = "2024/01/01 16:14:18";
            String num = "46";
            String lat = "37.6";
            String lon = "137.2";
            String region = "能登半島沖";
            String mag = "7.4";
            String depth = "10km";
            String shindo = "7";
            String type = "最終報";
            String originTime = getDate("yyyy/MM/dd HH:mm:ss", settings.timeFormat, "Asia/Tokyo", originTimeStr);
            jmaEewAction(flags, reportTime, originTime, num, lat, lon, region, mag, depth, getShindoColor(shindo), type);
        } else if (flag == 2) {
            String originTimeStr = "2024-02-28 21:23:30";
            String reportTime = "2024-02-28 21:23:37";
            String num = "1";
            String lat = "29.3";
            String lon = "102.82";
            String region = "四川雅安市汉源县";
            String mag = "3.3";
            String depth = "10km";
            String intensity = "5";
            String originTime = getDate("yyyy-MM-dd HH:mm:ss", settings.timeFormat, "Asia/Shanghai", originTimeStr);
            testRegional(NotificationSource.SICHUAN_EEW, reportTime, originTime, num, lat, lon, region, mag, depth, getIntensityColor(intensity));
        } else if (flag == 3) {
            String originTimeStr = "2024-02-29 13:26:28";
            String reportTime = "2024-02-29 13:27:40";
            String num = "4";
            String lat = "23.47";
            String lon = "120.26";
            String region = "台湾嘉义县";
            String mag = "4.4";
            String type = LegacyTextFormatter.finalReportType(true);
            String originTime = getDate("yyyy-MM-dd HH:mm:ss", settings.timeFormat, "Asia/Shanghai", originTimeStr);
            fjEewAction(reportTime, originTime, num, lat, lon, region, mag, type);
        } else if (flag == 4) {
            String originTimeStr = "2024-04-03 07:58:10";
            String reportTime = "2024-04-03 07:58:27";
            String num = "2";
            String lat = "23.89";
            String lon = "121.56";
            String region = "花蓮縣壽豐鄉";
            String mag = "6.8";
            String depth = "20km";
            String shindo = "6弱";
            String originTime = getDate("yyyy-MM-dd HH:mm:ss", settings.timeFormat, "Asia/Taipei", originTimeStr);
            testRegional(NotificationSource.CWA_EEW, reportTime, originTime, num, lat, lon, region, mag, depth, getShindoColor(shindo));
        } else if (flag == 5) {
            String originTimeStr = "2025-09-12 05:50:58";
            String reportTime = "2025-09-12 05:50:58";
            String num = "1";
            String lat = "33.002";
            String lon = "102.89";
            String region = "四川阿坝州红原县";
            String mag = "4.4";
            String depth = "5km";
            String intensity = "6";
            String originTime = getDate("yyyy-MM-dd HH:mm:ss", settings.timeFormat, "Asia/Shanghai", originTimeStr);
            testRegional(NotificationSource.CENC_EEW, reportTime, originTime, num, lat, lon, region, mag, depth, getIntensityColor(intensity));
        } else if (flag == 6) {
            String originTimeStr = "2026-08-07 13:08:30";
            String reportTime = "2026-08-07 13:08:30";
            String num = "1";
            String lat = "28.517";
            String lon = "104.673";
            String region = "四川宜宾市高县";
            String mag = "4.8";
            String depth = "4km";
            String intensity = "7";
            String originTime = getDate("yyyy-MM-dd HH:mm:ss", settings.timeFormat, "Asia/Shanghai", originTimeStr);
            testRegional(NotificationSource.CHONGQING_EEW, reportTime, originTime, num, lat, lon, region, mag, depth, getIntensityColor(intensity));
        } else {
            String flags = "予報";
            String originTimeStr = "2024/02/29 18:35:38";
            String reportTime = "2024/02/29 18:36:36";
            String num = "6";
            String lat = "35.4";
            String lon = "140.6";
            String region = "千葉県東方沖";
            String mag = "4.7";
            String depth = "10km";
            String shindo = "3";
            String type = "";
            String originTime = getDate("yyyy/MM/dd HH:mm:ss", settings.timeFormat, "Asia/Tokyo", originTimeStr);
            jmaEewAction(flags, reportTime, originTime, num, lat, lon, region, mag, depth, getShindoColor(shindo), type);
        }
        notificationDispatcher.deliverTestWarning(
                "§eWarning: This is an Earthquake Early Warning test.");
    }

    String earthquakeInfo(boolean cenc) {
        Settings current = settings;
        EarthquakeInfoCache.Snapshot value = cenc ? earthquakeInfoCache.getCenc() : earthquakeInfoCache.getJma();
        return value == null ? EarthquakeInfoCache.NOT_AVAILABLE
                : value.format(cenc ? current.cencTemplate : current.jmaTemplate, current.timeFormat);
    }

    EarthquakeInfoCache earthquakeInfoCache() {
        return earthquakeInfoCache;
    }

    boolean isFresh(
            String reportTimeStr, String pattern, ZoneId zone, ZonedDateTime now) {
        return EarthquakeTimeFormatter.isFresh(reportTimeStr, pattern, zone, now);
    }

    String getShindoColor(String shindo) {
        return LegacyTextFormatter.shindo(shindo);
    }

    String getIntensityColor(String intensity) {
        return LegacyTextFormatter.intensity(intensity);
    }

    private String getDate(String pattern, String targetFormat, String timezone, String originTime) {
        return EarthquakeTimeFormatter.format(pattern, targetFormat, timezone, originTime);
    }

    private void jmaEewAction(String flag, String reportTime, String originTime, String num, String lat, String lon, String region, String mag, String depth, String shindo, String type) {
        notificationDispatcher.deliverJma(() -> {
            Settings current = settings;
            return NotificationIntentFactory.jma(
                flag, reportTime, originTime, num, lat, lon, region, mag, depth, shindo, type,
                current.broadcast, current.title, current.alert,
                current.profiles.get(NotificationSource.JMA_ALERT),
                current.profiles.get(NotificationSource.JMA_FORECAST));
        });
    }

    private void fjEewAction(String reportTime, String originTime, String num, String lat, String lon, String region, String mag, String type) {
        notificationDispatcher.deliverRegional(NotificationSource.FUJIAN_EEW, () -> {
            Settings current = settings;
            return NotificationIntentFactory.fujian(
                reportTime, originTime, num, lat, lon, region, mag, type,
                current.broadcast, current.title, current.alert,
                current.profiles.get(NotificationSource.FUJIAN_EEW));
        });
    }

    private void testRegional(NotificationSource source, String reportTime, String originTime,
                              String num, String lat, String lon, String region, String mag,
                              String depth, String intensity) {
        notificationDispatcher.deliverRegional(source, () -> {
            Settings current = settings;
            return NotificationIntentFactory.regional(
                    source, reportTime, originTime, num, lat, lon, region, mag, depth, intensity,
                    current.broadcast, current.title, current.alert, current.profiles.get(source));
        });
    }
}
