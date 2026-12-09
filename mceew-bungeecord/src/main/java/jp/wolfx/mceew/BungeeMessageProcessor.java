package jp.wolfx.mceew;

import jp.wolfx.mceew.format.EarthquakeTimeFormatter;

/** Platform entry point for the shared Wolfx processor. */
public final class BungeeMessageProcessor extends WolfxMessageProcessor {
    public BungeeMessageProcessor(
            boolean jmaEnabled,
            boolean sichuanEnabled,
            boolean fujianEnabled,
            boolean cwaEnabled,
            boolean cencEnabled,
            boolean chongqingEnabled,
            String outputTimeFormat
    ) {
        this(jmaEnabled, sichuanEnabled, fujianEnabled, cwaEnabled, cencEnabled,
                chongqingEnabled, outputTimeFormat, EarthquakeTimeFormatter::isFresh);
    }

    BungeeMessageProcessor(
            boolean jmaEnabled,
            boolean sichuanEnabled,
            boolean fujianEnabled,
            boolean cwaEnabled,
            boolean cencEnabled,
            boolean chongqingEnabled,
            String outputTimeFormat,
            FreshnessEvaluator freshnessEvaluator
    ) {
        super(new EarthquakeInfoCache(), new ProcessingPolicy(
                jmaEnabled, sichuanEnabled, fujianEnabled, cwaEnabled, cencEnabled,
                chongqingEnabled, outputTimeFormat), freshnessEvaluator);
    }
}
