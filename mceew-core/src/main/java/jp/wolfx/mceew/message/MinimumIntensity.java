package jp.wolfx.mceew.message;

import java.math.BigDecimal;
import java.util.EnumMap;
import java.util.Map;
import java.util.regex.Pattern;
import jp.wolfx.mceew.message.WolfxMessageRouter.MessageType;
import jp.wolfx.mceew.notification.NotificationSource;

/** Immutable automatic-notification thresholds, keyed by the Wolfx feed. */
public final class MinimumIntensity {
    public static final String CONFIG_KEY = "minimum_intensity";
    public static final MinimumIntensity NONE = new MinimumIntensity(Map.of());
    private final Map<MessageType, Integer> minimums;

    private MinimumIntensity(Map<MessageType, Integer> minimums) {
        this.minimums = minimums;
    }

    public static MinimumIntensity fromConfig(Object section) {
        if (section == null) return NONE;
        if (!(section instanceof Map)) throw new IllegalArgumentException(CONFIG_KEY + " must be a mapping");
        Map<MessageType, Integer> minimums = new EnumMap<>(MessageType.class);
        for (Map.Entry<?, ?> entry : ((Map<?, ?>) section).entrySet()) {
            String key = String.valueOf(entry.getKey());
            MessageType feed = WolfxMessageRouter.messageType(key);
            Scale scale = scaleOf(feed);
            String path = CONFIG_KEY + "." + key;
            if (scale == null) throw new IllegalArgumentException(path + " is not a feed with intensity");
            if (entry.getValue() == null) continue;
            String text = String.valueOf(entry.getValue()).trim();
            int rank = scale.minimumRank(text);
            if (rank < 0) throw new IllegalArgumentException(path + " expects " + scale.legalValues);
            minimums.put(feed, rank);
        }
        return minimums.isEmpty() ? NONE : new MinimumIntensity(minimums);
    }

    boolean allowsRealtime(MessageType feed, RealtimeEewEvent event, boolean firstSeen) {
        if (!minimums.containsKey(feed)) return true;
        // With no local history, a cancellation can withdraw a warning from before a restart.
        if (event.isCancelled()) return firstSeen;
        if (event.notificationSource() == NotificationSource.JMA_ALERT && !((JmaEewEvent) event).isTraining()) {
            return true;
        }
        return allows(feed, event.predictedIntensity);
    }

    public boolean allows(MessageType feed, String intensity) {
        Integer minimum = minimums.get(feed);
        return minimum == null || scaleOf(feed).allows(intensity, minimum);
    }

    private static Scale scaleOf(MessageType feed) {
        switch (feed) {
            case JMA_EEW: case JMA_EARTHQUAKE_LIST: return Scale.JMA;
            case CWA_EEW: return Scale.CWA;
            case SICHUAN_EEW: case CHONGQING_EEW: case CENC_EEW: case CENC_EARTHQUAKE_LIST:
                return Scale.CHINESE;
            default: return null;
        }
    }

    private enum Scale {
        JMA("a JMA class (0–4, 5弱, 5強, 6弱, 6強, 7 or the +/- notation)"),
        CWA("a CWA class (0–4, 5弱, 5強, 6弱, 6強, 7 or the +/- notation)"),
        CHINESE("a Chinese intensity degree (integer 1–12)");

        private static final Pattern DEGREE = Pattern.compile("[1-9]|1[0-2]");
        private static final Pattern WHOLE_CLASS = Pattern.compile("[0-47](?:\\.0+)?");
        private final String legalValues;

        Scale(String legalValues) {
            this.legalValues = legalValues;
        }

        int minimumRank(String value) {
            if (this == CHINESE) return DEGREE.matcher(value).matches() ? Integer.parseInt(value) : -1;
            return classRank(value);
        }

        boolean allows(String value, int minimum) {
            if (WolfxFields.isUnknown(value)) return true;
            if (this == CHINESE) {
                try {
                    BigDecimal estimate = new BigDecimal(value);
                    // Only a known, nonnegative value below the minimum suppresses a report.
                    return estimate.signum() < 0 || estimate.compareTo(BigDecimal.valueOf(minimum)) >= 0;
                } catch (NumberFormatException unknown) {
                    return true;
                }
            }
            int rank = classRank(value);
            return rank < 0 || rank >= minimum;
        }

        // The two agencies share these ordered class labels. Ranks are local to each feed.
        private static int classRank(String value) {
            switch (value) {
                case "5弱": case "5-": return 5;
                case "5強": case "5强": case "5+": return 6;
                case "6弱": case "6-": return 7;
                case "6強": case "6强": case "6+": return 8;
                default:
                    if (!WHOLE_CLASS.matcher(value).matches()) return -1;
                    int level = value.charAt(0) - '0';
                    return level == 7 ? 9 : level;
            }
        }
    }
}
