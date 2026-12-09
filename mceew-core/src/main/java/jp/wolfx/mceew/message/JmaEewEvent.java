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
    private final String depth;
    private final String maximumIntensity;
    private final boolean training;
    private final boolean assumption;
    private final boolean finalReport;
    private final boolean cancelled;

    JmaEewEvent(JsonObject data) {
        super(data, true);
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
        warningAreas = parseWarningAreas(data.get("WarnArea"));
        depth = WolfxFields.decimal(data, "Depth");
        maximumIntensity = WolfxFields.text(data, "MaxIntensity");
        training = WolfxFields.flag(data, "isTraining", false);
        assumption = WolfxFields.flag(data, "isAssumption", false);
        finalReport = WolfxFields.flag(data, "isFinal", false);
        cancelled = WolfxFields.flag(data, "isCancel", false);
    }

    private static String parseWarningAreas(JsonElement areas) {
        Set<String> names = new LinkedHashSet<>();
        if (areas != null && areas.isJsonArray()) {
            for (JsonElement element : areas.getAsJsonArray()) {
                if (!element.isJsonObject()) continue;
                JsonObject area = element.getAsJsonObject();
                JsonElement name = area.get("Chiiki");
                JsonElement type = area.get("Type");
                if (type != null && type.isJsonPrimitive() && "警報".equals(type.getAsString())
                        && name != null && name.isJsonPrimitive() && name.getAsJsonPrimitive().isString()
                        && !name.getAsString().isBlank()) {
                    names.add(name.getAsString().trim());
                }
            }
        }
        int limit = 8;
        String summary = names.stream().limit(limit).collect(Collectors.joining("、"));
        return names.size() <= limit ? summary : summary + " ほか" + (names.size() - limit) + "地域";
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

    public String getWarningAreas() {
        return warningAreas;
    }

    public boolean isLevelMethod() {
        return "最大予測震度のみの緊急地震速報".equals(codeType);
    }

    public String getDepth() {
        return depth;
    }

    public String getMaximumIntensity() {
        return maximumIntensity;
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

    public boolean isCancelled() {
        return cancelled;
    }
}
