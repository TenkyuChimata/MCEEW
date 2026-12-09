package jp.wolfx.mceew;

import jp.wolfx.mceew.format.EarthquakeTimeFormatter;

/** Platform entry point for the shared Wolfx processor. */
public final class VelocityMessageProcessor extends WolfxMessageProcessor {
    public VelocityMessageProcessor(
            boolean jmaEnabled,
            boolean sichuanEnabled,
            boolean fujianEnabled,
            boolean cwaEnabled,
            boolean cencEnabled,
            boolean chongqingEnabled
    ) {
        this(
                jmaEnabled,
                sichuanEnabled,
                fujianEnabled,
                cwaEnabled,
                cencEnabled,
                chongqingEnabled,
                EarthquakeTimeFormatter.JMA_TIME,
                EarthquakeTimeFormatter::isFresh);
    }

    public VelocityMessageProcessor(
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

    VelocityMessageProcessor(
            boolean jmaEnabled,
            boolean sichuanEnabled,
            boolean fujianEnabled,
            boolean cwaEnabled,
            boolean cencEnabled,
            boolean chongqingEnabled,
            FreshnessEvaluator freshnessEvaluator
    ) {
        this(jmaEnabled, sichuanEnabled, fujianEnabled, cwaEnabled, cencEnabled,
                chongqingEnabled, EarthquakeTimeFormatter.JMA_TIME, freshnessEvaluator);
    }

    VelocityMessageProcessor(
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
