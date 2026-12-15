package jp.wolfx.mceew.notification;

import jp.wolfx.mceew.format.LegacyTextFormatter;
import jp.wolfx.mceew.message.JmaEewEvent;
import jp.wolfx.mceew.message.RealtimeEewEvent;
import jp.wolfx.mceew.message.RegionalEewEvent;
import jp.wolfx.mceew.message.WolfxFields;

/** A measurement on the source's scale, or a withdrawal of an earlier estimate. */
public final class BossBarNotice {
    public enum Color { WHITE, BLUE, GREEN, YELLOW, RED, PURPLE }

    private static final Color[] CLASS_COLORS = {
            Color.WHITE, Color.WHITE, Color.BLUE, Color.BLUE, Color.GREEN,
            Color.YELLOW, Color.YELLOW, Color.RED, Color.RED, Color.PURPLE
    };

    private static final Color[] DEGREE_COLORS = {
            Color.WHITE, Color.BLUE, Color.GREEN, Color.YELLOW, Color.RED, Color.PURPLE
    };

    private final String key;
    private final String issued;
    private final boolean simulated;
    private final String title;
    private final Color color;
    private final float progress;

    private BossBarNotice(String key, String issued, boolean simulated, String title, Color color, float progress) {
        this.key = key;
        this.issued = issued;
        this.simulated = simulated;
        this.title = title;
        this.color = color;
        this.progress = progress;
    }

    String key() { return key; }
    boolean simulated() { return simulated; }
    boolean withdraws() { return color == null; }
    boolean earlierThan(BossBarNotice previous) { return issued.compareTo(previous.issued) < 0; }

    public String title() { return title; }
    public Color color() { return color; }
    public float progress() { return progress; }

    static BossBarNotice realtime(RealtimeEewEvent event) {
        NotificationSource source = event.notificationSource();
        String level;
        String key;
        boolean training = false;
        String region = event.getRegion();
        if (event instanceof JmaEewEvent) {
            JmaEewEvent jma = (JmaEewEvent) event;
            training = jma.isTraining();
            if (jma.isLevelMethod() || jma.isAssumption()) region = "";
            // Forecasts and public warnings have independent serial numbers but share an EventID.
            key = (training ? "training/" : "jma/") + event.trackingId();
            level = jma.getMaximumIntensity();
        } else if (event instanceof RegionalEewEvent) {
            key = source + "/" + event.trackingId();
            level = ((RegionalEewEvent) event).getMaximumIntensity();
        } else {
            return null;
        }
        return create(source, key, event.getReportTime(), training ? "§b【訓練】§r" : "",
                region, level, event.isFinalReport());
    }

    public static BossBarNotice earthquakeList(NotificationSource source, String id, String region, String level) {
        return create(source, source + "/" + id, "", "", region, level, false);
    }

    static BossBarNotice example(NotificationSource source, String marker, String region, String level, boolean last) {
        return create(source, "test/" + source, "", marker, region, level, last);
    }

    private static BossBarNotice create(NotificationSource source, String key, String issued, String marker,
                                        String region, String level, boolean last) {
        String label;
        boolean degrees = false;
        switch (source) {
            case JMA_ALERT: label = "§cJMA 警報"; break;
            case JMA_FORECAST: label = "§eJMA 予報"; break;
            case JMA_EARTHQUAKE_LIST: label = "§bJMA"; break;
            case CWA_EEW: label = "§cCWA"; break;
            case SICHUAN_EEW: label = "§c四川"; degrees = true; break;
            case CHONGQING_EEW: label = "§c重庆"; degrees = true; break;
            case CENC_EEW: label = "§c中国地震台网"; degrees = true; break;
            case CENC_EARTHQUAKE_LIST: label = "§b中国地震台网"; degrees = true; break;
            default: return null;
        }
        boolean simulated = !marker.isEmpty();
        String value;
        float progress;
        Color color;
        if (degrees) {
            String formatted = LegacyTextFormatter.intensity(level);
            if (!LegacyTextFormatter.hasDisplayValue(formatted)) {
                return new BossBarNotice(key, issued, simulated, "", null, 0);
            }
            float degree = Float.parseFloat(level);
            progress = degree / 12;
            // Two consecutive degrees per color, retaining fractional progress for reference values.
            color = DEGREE_COLORS[((int) degree - 1) / 2];
            value = (source == NotificationSource.CENC_EARTHQUAKE_LIST ? "参考" : "预估")
                    + "最大烈度 " + formatted + "度";
        } else {
            // JMA and CWA have the same ordered class names, not equivalent physical thresholds.
            int rank = WolfxFields.isUnknown(level) ? -1 : WolfxFields.shindoRank(level);
            if (rank < 0) return new BossBarNotice(key, issued, simulated, "", null, 0);
            progress = rank / 9f;
            color = CLASS_COLORS[rank];
            value = (source == NotificationSource.JMA_EARTHQUAKE_LIST ? "最大観測震度 "
                    : source == NotificationSource.CWA_EEW ? "預估最大震度 " : "最大予測震度 ")
                    + LegacyTextFormatter.shindo(level);
        }
        String location = LegacyTextFormatter.compact(region, simulated ? 9 : 13);
        String place = location.isEmpty() ? "" : " §7· §f" + location;
        String title = marker + label + (last ? " 最終報" : "") + " §f" + value + place;
        return new BossBarNotice(key, issued, simulated, title, color, progress);
    }
}
