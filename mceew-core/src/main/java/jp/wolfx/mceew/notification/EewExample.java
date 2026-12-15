package jp.wolfx.mceew.notification;

import jp.wolfx.mceew.format.EarthquakeTimeFormatter;
import jp.wolfx.mceew.format.LegacyTextFormatter;

/** Historical examples used by the administrator's /eew test command on every platform. */
public enum EewExample {
    FORECAST("forecast", NotificationSource.JMA_FORECAST, "2024/02/29 18:36:36", "2024/02/29 18:35:38",
            "6", "35.4", "140.6", "千葉県東方沖", "4.7", "10km", "3"),
    ALERT("alert", NotificationSource.JMA_ALERT, "2024/01/01 16:14:18", "2024/01/01 16:10:08",
            "46", "37.6", "137.2", "能登半島沖", "7.4", "10km", "7"),
    SICHUAN("sc", NotificationSource.SICHUAN_EEW, "2024-02-28 21:23:37", "2024-02-28 21:23:30",
            "1", "29.3", "102.82", "四川雅安市汉源县", "3.3", "10km", "5"),
    FUJIAN("fj", NotificationSource.FUJIAN_EEW, "2024-02-29 13:27:40", "2024-02-29 13:26:28",
            "4", "23.47", "120.26", "台湾嘉义县", "4.4", "", ""),
    CWA("cwa", NotificationSource.CWA_EEW, "2024-04-03 07:58:27", "2024-04-03 07:58:10",
            "2", "23.89", "121.56", "花蓮縣壽豐鄉", "6.8", "20km", "6弱"),
    CENC("cenc", NotificationSource.CENC_EEW, "2025-09-12 05:50:58", "2025-09-12 05:50:58",
            "1", "33.002", "102.89", "四川阿坝州红原县", "4.4", "5km", "6"),
    CHONGQING("cq", NotificationSource.CHONGQING_EEW, "2026-08-07 13:08:30", "2026-08-07 13:08:30",
            "1", "28.517", "104.673", "四川宜宾市高县", "4.8", "4km", "7");

    public static final String WARNING = "§eWarning: This is an Earthquake Early Warning test.";
    private final String command;
    private final NotificationSource source;
    private final String issued;
    private final String origin;
    private final String serial;
    private final String latitude;
    private final String longitude;
    private final String region;
    private final String magnitude;
    private final String depth;
    private final String intensity;

    EewExample(String command, NotificationSource source, String issued, String origin, String serial,
            String latitude, String longitude, String region, String magnitude, String depth, String intensity) {
        this.command = command;
        this.source = source;
        this.issued = issued;
        this.origin = origin;
        this.serial = serial;
        this.latitude = latitude;
        this.longitude = longitude;
        this.region = region;
        this.magnitude = magnitude;
        this.depth = depth;
        this.intensity = intensity;
    }

    public static EewExample forCommand(String command) {
        for (EewExample example : values()) {
            if (example.command.equalsIgnoreCase(command)) return example;
        }
        return null;
    }

    public NotificationSource source() { return source; }

    public boolean isJma() { return this == ALERT || this == FORECAST; }

    public NotificationIntent notice(String timeFormat, NotificationProfile profile,
            boolean chat, boolean title, boolean sound) {
        String pattern = isJma() ? EarthquakeTimeFormatter.JMA_TIME : EarthquakeTimeFormatter.CHINA_TIME;
        String zone = EarthquakeTimeFormatter.sourceZone(source).getId();
        String time = EarthquakeTimeFormatter.format(pattern, timeFormat, zone, origin);
        String report = EarthquakeTimeFormatter.format(pattern, timeFormat, zone, issued);
        String marker = isJma() ? "§b【テスト】§r" : this == CWA ? "§b【測試】§r" : "§b【测试】§r";
        NotificationProfile marked = profile.markedForTest(marker);
        BossBarNotice bar = BossBarNotice.example(source, marker, region, intensity, this == ALERT);
        if (isJma()) {
            return NotificationIntentFactory.jmaNotice(this == ALERT ? "警報" : "予報", issued, report, time, serial,
                    latitude, longitude, region, magnitude, depth, LegacyTextFormatter.shindo(intensity),
                    this == ALERT ? "最終報" : "", chat, title, sound, marked, null).withBossBar(bar);
        }
        if (this == FUJIAN) {
            return NotificationIntentFactory.fujianNotice(issued, report, time, serial, latitude, longitude,
                    region, magnitude, "最终报", chat, title, sound, marked, null);
        }
        String level = this == CWA ? LegacyTextFormatter.shindo(intensity) : LegacyTextFormatter.intensity(intensity);
        return NotificationIntentFactory.regionalNotice(source, issued, report, time, serial, latitude, longitude,
                region, magnitude, depth, level, chat, title, sound, marked, null).withBossBar(bar);
    }
}
