package jp.wolfx.mceew.format;

import java.time.DateTimeException;
import java.time.Duration;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.time.format.ResolverStyle;
import jp.wolfx.mceew.notification.NotificationSource;

/**
 * Preserves the time conversion and freshness rules used by MCEEW events.
 */
public final class EarthquakeTimeFormatter {
    public static final String JMA_TIME = "yyyy/MM/dd HH:mm:ss";
    public static final String CHINA_TIME = "yyyy-MM-dd HH:mm:ss";
    private static final Duration FRESHNESS = Duration.ofMinutes(10);

    private EarthquakeTimeFormatter() {
    }

    public static ZoneId sourceZone(NotificationSource source) {
        switch (source) {
            case JMA_TSUNAMI:
            case JMA_SPECIAL_EQ:
            case JMA_ALERT:
            case JMA_FORECAST:
            case JMA_EARTHQUAKE_LIST:
                return ZoneId.of("Asia/Tokyo");
            case CWA_EEW:
                return ZoneId.of("Asia/Taipei");
            default:
                return ZoneId.of("Asia/Shanghai");
        }
    }

    public static String format(
            String inputPattern,
            String outputPattern,
            String timezone,
            String input
    ) {
        return parse(input, inputPattern).atZone(ZoneId.of(timezone))
                .format(DateTimeFormatter.ofPattern(outputPattern));
    }

    public static LocalDateTime parse(String input, String pattern) {
        return LocalDateTime.parse(input, DateTimeFormatter.ofPattern(pattern.replace("yyyy", "uuuu"))
                .withResolverStyle(ResolverStyle.STRICT));
    }

    public static boolean isFresh(String reportTime, String pattern, ZoneId zone) {
        return isFresh(reportTime, pattern, zone, ZonedDateTime.now(zone));
    }

    public static boolean isFresh(
            String reportTime,
            String pattern,
            ZoneId zone,
            ZonedDateTime now
    ) {
        try {
            ZonedDateTime report = parse(reportTime, pattern).atZone(zone);
            return Duration.between(report, now).abs().compareTo(FRESHNESS) <= 0;
        } catch (DateTimeException error) {
            return false;
        }
    }
}
