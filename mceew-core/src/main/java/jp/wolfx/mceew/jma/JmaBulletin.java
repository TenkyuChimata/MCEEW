package jp.wolfx.mceew.jma;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.BooleanSupplier;
import jp.wolfx.mceew.format.LegacyTextFormatter;
import jp.wolfx.mceew.format.PlaceholderRenderer;
import jp.wolfx.mceew.notification.NotificationSource;

/** A short player-facing bulletin plus optional literal official fields for custom templates. */
public final class JmaBulletin {
    private static final List<String> FIELDS = List.of("source_label", "time_label", "headline", "action", "status_color",
            "screen_title", "screen_subtitle", "product", "report_id", "report_time", "report_title", "event_ids",
            "areas", "all_areas", "changes", "primary_areas", "screen_area", "screen_action", "first_wave", "forecast_height", "observed", "estimated",
            "observed_first_wave", "estimated_first_wave", "station", "reason",
            "valid_until", "official_until", "comment", "kind", "code", "label", "text", "notice", "next", "appendix",
            "comment_summary", "text_summary", "notice_summary", "next_summary", "other_levels", "num", "target_time");
    private final NotificationSource source;
    private final boolean prominent;
    private final boolean test;
    private final BooleanSupplier current;
    private final String[] fields;

    private JmaBulletin(Builder builder) {
        source = builder.source;
        prominent = builder.prominent;
        test = builder.test;
        current = builder.current;
        fields = new String[FIELDS.size() * 2];
        int i = 0;
        for (String key : FIELDS) {
            fields[i++] = "%" + key + "%";
            fields[i++] = builder.fields.getOrDefault(key, "");
        }
    }

    public NotificationSource source() { return source; }
    public boolean prominent() { return prominent; }
    public boolean isTest() { return test; }
    public boolean isCurrent() { return current.getAsBoolean(); }

    public String render(String template) {
        return (test ? "§b【テスト】§r" : "") + PlaceholderRenderer.render(template, fields);
    }

    public static final List<String> SPECIAL_PRODUCTS = List.of("VYSE50", "VYSE51", "VYSE52", "VYSE60");

    public static NotificationSource commandSource(String key) {
        if ("tsunami".equalsIgnoreCase(key)) return NotificationSource.JMA_TSUNAMI;
        if ("special".equalsIgnoreCase(key)) return NotificationSource.JMA_SPECIAL_EQ;
        return null;
    }

    public static JmaBulletin test(NotificationSource source) {
        Builder example;
        if (source == NotificationSource.JMA_TSUNAMI) {
            example = new Builder(source, "津波警報", "発表", "§c")
                    .put("product", "VTSE41").put("areas", "テスト沿岸").put("primary_areas", "テスト沿岸")
                    .put("screen_action", "発表").put("screen_area", "テスト沿岸").put("forecast_height", "テスト沿岸 ３ｍ")
                    .put("first_wave", "テスト沿岸 2024-08-08 19:30:00 JST")
                    .warningComment("テスト用の例です。実際の発表ではありません。");
        } else if (source == NotificationSource.JMA_SPECIAL_EQ) {
            // Leave room on both screen lines for the mandatory test prefix.
            example = new Builder(source, "南海トラフ地震臨時情報（巨大地震注意）", "発表", "§6")
                    .put("product", "VYSE50").put("kind", "南海トラフ地震臨時情報").put("label", "巨大地震注意")
                    .put("code", "130").put("text", "テスト用の例です。実際の発表ではありません。")
                    .put("screen_title", "臨時情報").put("screen_subtitle", "南海トラフ　巨大地震注意");
        } else {
            throw new IllegalArgumentException("Unknown JMA bulletin source: " + source);
        }
        example.test = true;
        return example.put("report_id", "TEST").put("report_time", "2024-08-08 19:15:00")
                .build(true);
    }

    static final class Builder {
        final NotificationSource source;
        final Map<String, String> fields = new HashMap<>();
        boolean prominent;
        boolean test;
        BooleanSupplier current = () -> true;

        Builder(NotificationSource source, String headline, String action, String color) {
            this.source = source;
            put("source_label", "気象庁").put("time_label", "発表");
            put("headline", headline).put("action", action).put("status_color", color);
        }

        Builder put(String key, String value) {
            fields.put(key, value);
            return this;
        }

        Builder warningComment(String value) {
            return put("comment", value).put("comment_summary", LegacyTextFormatter.excerpt(value, 28, ""));
        }

        JmaBulletin build(boolean prominent) {
            this.prominent = prominent;
            if (source == NotificationSource.JMA_TSUNAMI) {
                // A regional update with a deadline can already occupy eight lines.
                if (!fields.getOrDefault("changes", "").isEmpty() && !fields.getOrDefault("official_until", "").isEmpty()) {
                    fields.remove("comment_summary");
                }
            } else {
                put("notice_summary", LegacyTextFormatter.excerpt(fields.get("notice"), 28, "全文参照"));
                if (!"取消".equals(fields.get("action"))) {
                    put("next_summary", LegacyTextFormatter.excerpt(fields.get("next"), 28, "全文参照"));
                    // Leave room for the other seven lines, including a long headline.
                    boolean busy = !fields.get("notice_summary").isEmpty() && !fields.get("next_summary").isEmpty();
                    put("text_summary", LegacyTextFormatter.excerpt(fields.get("text"), busy ? 52 : 70, ""));
                }
            }
            return new JmaBulletin(this);
        }
    }
}
