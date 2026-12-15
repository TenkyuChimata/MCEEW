package jp.wolfx.mceew.message;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import java.util.LinkedHashSet;
import java.util.Set;
import java.util.stream.Collectors;
import jp.wolfx.mceew.notification.NotificationSource;

/** JMA forecast and warning products share an EventID. isWarn controls delivery. */
public final class JmaEewEvent extends RealtimeEewEvent {
    private final boolean warning;
    private final String codeType;
    private final String warningAreas;
    private final String forecastAreas;
    private final String allWarningAreas;
    private final String allForecastAreas;
    private final String areaSummary;
    private final String intensityChange;
    private final String depth;
    private final boolean training;
    private final boolean assumption;
    private final boolean finalReport;

    JmaEewEvent(JsonObject data) {
        super(data);
        if (data.has("isWarn") && !data.get("isWarn").isJsonNull()) {
            warning = WolfxFields.flag(data, "isWarn", false);
        } else {
            String title = WolfxFields.text(data, "Title");
            if (!title.contains("警報") && !title.contains("予報")) {
                throw new IllegalArgumentException("JMA report has no warning classification");
            }
            warning = title.contains("警報");
        }
        codeType = WolfxFields.text(data, "CodeType");
        Set<String> warnings = new LinkedHashSet<>();
        Set<String> forecasts = new LinkedHashSet<>();
        if (!isCancelled()) collectAreas(data.get("WarnArea"), warnings, forecasts);
        allWarningAreas = String.join("、", warnings);
        allForecastAreas = String.join("、", forecasts);
        warningAreas = summarize(warnings, 8);
        forecastAreas = summarize(forecasts, 8);
        areaSummary = chatAreas(warning ? warnings : forecasts);
        JsonElement change = data.get("MaxIntChange");
        String description = !isCancelled() && change != null && change.isJsonObject()
                ? WolfxFields.optionalString(change.getAsJsonObject(), "String") : "";
        intensityChange = description.startsWith("不明") || "ほとんど変化なし".equals(description) || "変化なし".equals(description)
                ? "" : description;
        depth = isCancelled() ? "" : WolfxFields.decimal(data, "Depth");
        training = WolfxFields.flag(data, "isTraining", false);
        assumption = WolfxFields.flag(data, "isAssumption", false);
        finalReport = WolfxFields.flag(data, "isFinal", false);
    }

    private static void collectAreas(JsonElement areas, Set<String> warnings, Set<String> forecasts) {
        if (areas == null || !areas.isJsonArray()) return;
        for (JsonElement element : areas.getAsJsonArray()) {
            if (!element.isJsonObject()) continue;
            JsonObject area = element.getAsJsonObject();
            String region = WolfxFields.optionalString(area, "Chiiki");
            if (WolfxFields.isUnknown(region)) continue;
            String type = WolfxFields.optionalString(area, "Type");
            if ("警報".equals(type)) warnings.add(region);
            if ("予報".equals(type)) forecasts.add(region);
        }
    }

    private static String summarize(Set<String> names, int limit) {
        String summary = names.stream().limit(limit).collect(Collectors.joining("、"));
        return names.size() <= limit ? summary : summary + " ほか" + (names.size() - limit) + "地域";
    }

    private static String chatAreas(Set<String> names) {
        for (int limit = 2; limit > 0; limit--) {
            String summary = summarize(names, limit);
            if (summary.length() <= 24) return summary;
        }
        return "全" + names.size() + "地域";
    }

    @Override
    public NotificationSource notificationSource() {
        return warning ? NotificationSource.JMA_ALERT : NotificationSource.JMA_FORECAST;
    }

    public String getFlag() {
        return warning ? "警報" : "予報";
    }

    public String getCodeType() {
        return codeType;
    }

    public String getAllWarningAreas() { return allWarningAreas; }

    public String getAllForecastAreas() { return allForecastAreas; }

    public String getAreaSummary() { return areaSummary; }

    public String getWarningAreas() {
        return warningAreas;
    }

    public String getForecastAreas() {
        return forecastAreas;
    }

    public String getIntensityChange() {
        return intensityChange;
    }

    @Override
    public boolean hasEstimate() {
        return super.hasEstimate() || !WolfxFields.isUnknown(predictedIntensity)
                || !warningAreas.isEmpty() || !forecastAreas.isEmpty();
    }

    public boolean isLevelMethod() {
        return "最大予測震度のみの緊急地震速報".equals(codeType);
    }

    public String getDepth() {
        return depth;
    }

    public String getMaximumIntensity() {
        return predictedIntensity;
    }

    public boolean isTraining() {
        return training;
    }

    public boolean isAssumption() {
        return assumption;
    }

    @Override
    public boolean isFinalReport() {
        return finalReport;
    }
}
