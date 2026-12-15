package jp.wolfx.mceew.notification;

import java.util.Objects;
import java.util.Optional;
import java.util.function.Supplier;
import jp.wolfx.mceew.WolfxMessageProcessor.EarthquakeListPresentation;
import jp.wolfx.mceew.format.EarthquakeTimeFormatter;
import jp.wolfx.mceew.format.LegacyTextFormatter;
import jp.wolfx.mceew.jma.JmaBulletin;
import jp.wolfx.mceew.message.FujianEewEvent;
import jp.wolfx.mceew.message.JmaEewEvent;
import jp.wolfx.mceew.message.RealtimeEewEvent;
import jp.wolfx.mceew.message.RegionalEewEvent;

/**
 * Applies the existing Action gates and constructs platform-neutral notification intents.
 */
public final class NotificationIntentFactory {
    private static final int TITLE_FADE_IN_TICKS = 10;
    private static final int TITLE_STAY_TICKS = 70;
    private static final int TITLE_FADE_OUT_TICKS = 20;

    private NotificationIntentFactory() {
    }

    public static NotificationIntent fromBulletin(JmaBulletin bulletin, NotificationProfile profile,
            boolean chat, boolean title, boolean sound) {
        boolean current = bulletin.isCurrent();
        NotificationIntent.ChatNotice message = current && chat
                ? new NotificationIntent.ChatNotice(bulletin.render(profile.getBroadcastTemplate())) : null;
        NotificationIntent.TitleNotice heading = current && bulletin.prominent() && title
                ? new NotificationIntent.TitleNotice(
                        new NotificationIntent.ChatNotice(bulletin.render(profile.getTitleTemplate())),
                        new NotificationIntent.ChatNotice(bulletin.render(profile.getSubtitleTemplate())),
                        TITLE_FADE_IN_TICKS, TITLE_STAY_TICKS, TITLE_FADE_OUT_TICKS) : null;
        NotificationIntent.SoundNotice tone = current && bulletin.prominent() && sound
                ? new NotificationIntent.SoundNotice(profile.getSoundKey(), profile.getSoundVolume(), profile.getSoundPitch())
                : null;
        return new NotificationIntent(bulletin.source(), message, heading, tone);
    }

    public static NotificationIntent fromRealtime(
            RealtimeEewEvent event, String outputTimeFormat, boolean chat, boolean title,
            boolean sound, NotificationProfile profile
    ) {
        return realtimeChannels(event, outputTimeFormat, chat, title, sound, profile)
                .withBossBar(BossBarNotice.realtime(event));
    }

    public static NotificationIntent earthquakeList(EarthquakeListPresentation list, boolean chat, String template) {
        NotificationIntent.ChatNotice message = chat ? new NotificationIntent.ChatNotice(list.render(template)) : null;
        return new NotificationIntent(list.source(), message, null, null, list.bossBar());
    }

    private static NotificationIntent realtimeChannels(
            RealtimeEewEvent event, String outputTimeFormat, boolean chat, boolean title,
            boolean sound, NotificationProfile profile
    ) {
        boolean isJma = event instanceof JmaEewEvent;
        String pattern = isJma ? EarthquakeTimeFormatter.JMA_TIME : EarthquakeTimeFormatter.CHINA_TIME;
        String zone = EarthquakeTimeFormatter.sourceZone(event.notificationSource()).getId();
        String issued = EarthquakeTimeFormatter.format(pattern, outputTimeFormat, zone, event.getReportTime());
        String origin = event.isCancelled() || event.getOriginTime().isEmpty() ? "不明"
                : EarthquakeTimeFormatter.format(pattern, outputTimeFormat, zone, event.getOriginTime());
        String magnitude = unknownIfEmpty(event.getMagnitude());
        if (isJma) {
            JmaEewEvent jma = (JmaEewEvent) event;
            String depth = LegacyTextFormatter.depthKilometers(jma.getDepth());
            double numericDepth = numberOrZero(jma.getDepth());
            double numericMagnitude = numberOrZero(jma.getMagnitude());
            if (numericMagnitude == 0) magnitude = "不明";
            if (jma.isAssumption() && numericMagnitude == 1) magnitude = "仮定値";
            if (numericDepth == 0) depth = "不明";
            if ((jma.isLevelMethod() || jma.isAssumption()) && numericDepth == 10) depth = "仮定値";
            return jmaNotice(jma.getFlag(), event.getReportTime(), issued, origin, event.getReportNumber(),
                    event.getLatitude(), event.getLongitude(), event.getRegion(), magnitude, depth,
                    LegacyTextFormatter.shindo(unknownIfEmpty(jma.getMaximumIntensity())),
                    LegacyTextFormatter.jmaReportType(jma.isTraining(), jma.isAssumption(),
                            jma.isFinalReport(), jma.isCancelled()),
                    chat, title, sound, profile, jma);
        }
        if (event instanceof FujianEewEvent) {
            return fujianNotice(event.getReportTime(), issued, origin, event.getReportNumber(),
                    event.getLatitude(), event.getLongitude(), event.getRegion(), magnitude,
                    LegacyTextFormatter.finalReportType(event.isFinalReport()), chat, title, sound,
                    profile, event);
        }
        RegionalEewEvent regional = (RegionalEewEvent) event;
        String intensity = regional.getSource() == RegionalEewEvent.Source.CWA
                ? LegacyTextFormatter.shindo(unknownIfEmpty(regional.getMaximumIntensity()))
                : LegacyTextFormatter.intensity(regional.getMaximumIntensity());
        return regionalNotice(event.notificationSource(), event.getReportTime(), issued, origin,
                event.getReportNumber(), event.getLatitude(), event.getLongitude(), event.getRegion(),
                magnitude, LegacyTextFormatter.depthKilometers(numberOrZero(regional.getDepth()) > 0
                        ? regional.getDepth() : ""), intensity, chat, title, sound, profile, regional);
    }

    private static String unknownIfEmpty(String value) {
        return value.isEmpty() ? "不明" : value;
    }

    private static double numberOrZero(String value) {
        return value.isEmpty() ? 0 : Double.parseDouble(value);
    }

    public static NotificationIntent jma(
            String flag,
            String reportTime,
            String originTime,
            String reportNumber,
            String latitude,
            String longitude,
            String region,
            String magnitude,
            String depth,
            String shindo,
            String reportType,
            boolean broadcastEnabled,
            boolean titleEnabled,
            boolean alertEnabled,
            NotificationProfile alertProfile,
            NotificationProfile forecastProfile
    ) {
        boolean alert = Objects.equals(flag, "警報");
        NotificationProfile profile = alert ? alertProfile : forecastProfile;
        return jmaNotice(flag, reportTime, reportTime, originTime, reportNumber, latitude, longitude,
                region, magnitude, depth, shindo, reportType, broadcastEnabled, titleEnabled,
                alertEnabled, profile, null);
    }

    static NotificationIntent jmaNotice(
            String flag, String reportTime, String issuedTime, String originTime, String reportNumber, String latitude,
            String longitude, String region, String magnitude, String depth, String shindo,
            String reportType, boolean broadcastEnabled, boolean titleEnabled, boolean alertEnabled,
            NotificationProfile profile, JmaEewEvent event
    ) {
        NotificationSource source = "警報".equals(flag)
                ? NotificationSource.JMA_ALERT
                : NotificationSource.JMA_FORECAST;
        String color = source == NotificationSource.JMA_ALERT ? "§c" : "§e";
        String status = flag;
        String detail = reportType;
        boolean training = reportType.startsWith("訓練");
        if (training) {
            color = "§b";
            status = "訓練";
            detail = flag + reportType.substring("訓練".length());
        }
        if (reportType.contains("取消")) {
            color = "§7";
            status = "取消";
            detail = (training ? "訓練 " : "") + flag;
            if (LegacyTextFormatter.hasDisplayValue(region)) detail += " " + region;
        } else if (LegacyTextFormatter.hasDisplayValue(shindo)) {
            detail = (detail.isEmpty() ? "" : detail + " ") + "予測震度 " + shindo;
        } else if (detail.isEmpty()) {
            detail = region;
        }
        return realtime(
                source,
                broadcastEnabled,
                titleEnabled,
                alertEnabled,
                profile,
                "%screen_title%", profile.screenTitle(source) + " " + status,
                "%screen_subtitle%", detail,
                "%event_id%", event == null ? "" : event.getEventId(),
                "%code_type%", event == null ? "" : event.getCodeType(),
                "%warn_areas%", event == null ? "" : event.getWarningAreas(),
                "%forecast_areas%", event == null ? "" : event.getForecastAreas(),
                "%area_summary%", event == null ? "" : event.getAreaSummary(),
                "%all_warn_areas%", event == null ? "" : event.getAllWarningAreas(),
                "%all_forecast_areas%", event == null ? "" : event.getAllForecastAreas(),
                "%intensity_change%", event == null ? "" : event.getIntensityChange(),
                "%origin_label%", event != null && event.isLevelMethod() ? "検知" : "発生",
                "%status_color%", color,
                "%flag%", flag,
                "%report_time%", reportTime,
                "%issued_time%", issuedTime,
                "%origin_time%", originTime,
                "%num%", reportNumber,
                "%lat%", latitude,
                "%lon%", longitude,
                "%coordinates%", event != null && (event.isLevelMethod() || event.isAssumption())
                        ? "" : LegacyTextFormatter.coordinates(latitude, longitude),
                "%region_summary%", LegacyTextFormatter.compact(region, 24),
                "%region%", region,
                "%mag%", magnitude,
                "%depth_separator%", LegacyTextFormatter.depthSeparator(magnitude, depth),
                "%depth%", depth,
                "%shindo%", shindo,
                "%type%", reportType);
    }

    public static NotificationIntent regional(
            NotificationSource source,
            String reportTime,
            String originTime,
            String reportNumber,
            String latitude,
            String longitude,
            String region,
            String magnitude,
            String depth,
            String intensity,
            boolean broadcastEnabled,
            boolean titleEnabled,
            boolean alertEnabled,
            NotificationProfile profile
    ) {
        return regionalNotice(source, reportTime, reportTime, originTime, reportNumber, latitude, longitude,
                region, magnitude, depth, intensity, broadcastEnabled, titleEnabled, alertEnabled, profile, null);
    }

    static NotificationIntent regionalNotice(
            NotificationSource source,
            String reportTime,
            String issuedTime,
            String originTime,
            String reportNumber,
            String latitude,
            String longitude,
            String region,
            String magnitude,
            String depth,
            String intensity,
            boolean broadcastEnabled,
            boolean titleEnabled,
            boolean alertEnabled,
            NotificationProfile profile, RegionalEewEvent event
    ) {
        boolean cancelled = event != null && event.isCancelled();
        return realtime(
                source,
                broadcastEnabled,
                titleEnabled,
                alertEnabled,
                profile,
                "%screen_title%", profile.screenTitle(source),
                "%event_id%", event == null ? "" : event.getEventId(),
                "%warning_id%", event == null ? "" : event.getWarningId(),
                "%type%", cancelled ? "取消" : "",
                "%status_color%", cancelled ? "§7" : "§c",
                "%report_time%", reportTime,
                "%issued_time%", issuedTime,
                "%origin_time%", originTime,
                "%num%", reportNumber,
                "%lat%", latitude,
                "%lon%", longitude,
                "%coordinates%", LegacyTextFormatter.coordinates(latitude, longitude),
                "%region_summary%", LegacyTextFormatter.compact(region, 24),
                "%region%", region,
                "%mag%", magnitude,
                "%depth_separator%", LegacyTextFormatter.depthSeparator(magnitude, depth),
                "%depth%", depth,
                "%shindo%", intensity);
    }

    public static NotificationIntent fujian(
            String reportTime,
            String originTime,
            String reportNumber,
            String latitude,
            String longitude,
            String region,
            String magnitude,
            String reportType,
            boolean broadcastEnabled,
            boolean titleEnabled,
            boolean alertEnabled,
            NotificationProfile profile
    ) {
        return fujianNotice(reportTime, reportTime, originTime, reportNumber, latitude, longitude,
                region, magnitude, reportType, broadcastEnabled, titleEnabled, alertEnabled, profile, null);
    }

    static NotificationIntent fujianNotice(
            String reportTime,
            String issuedTime,
            String originTime,
            String reportNumber,
            String latitude,
            String longitude,
            String region,
            String magnitude,
            String reportType,
            boolean broadcastEnabled,
            boolean titleEnabled,
            boolean alertEnabled,
            NotificationProfile profile, RealtimeEewEvent event
    ) {
        return realtime(
                NotificationSource.FUJIAN_EEW,
                broadcastEnabled,
                titleEnabled,
                alertEnabled,
                profile,
                "%screen_title%", profile.screenTitle(NotificationSource.FUJIAN_EEW),
                "%event_id%", event == null ? "" : event.getEventId(),
                "%warning_id%", event == null ? "" : event.getWarningId(),
                "%status_color%", "§c",
                "%report_time%", reportTime,
                "%issued_time%", issuedTime,
                "%origin_time%", originTime,
                "%num%", reportNumber,
                "%lat%", latitude,
                "%lon%", longitude,
                "%coordinates%", LegacyTextFormatter.coordinates(latitude, longitude),
                "%region_summary%", LegacyTextFormatter.compact(region, 24),
                "%region%", region,
                "%mag%", magnitude,
                "%type%", reportType);
    }

    public static Optional<NotificationIntent> earthquakeList(
            NotificationSource source,
            boolean changed,
            boolean enabled,
            Supplier<String> formattedMessage
    ) {
        if (!changed || !enabled) {
            return Optional.empty();
        }
        NotificationIntent.ChatNotice chat = new NotificationIntent.ChatNotice(
                formattedMessage.get());
        return Optional.of(new NotificationIntent(source, chat, null, null));
    }

    private static NotificationIntent realtime(
            NotificationSource source,
            boolean broadcastEnabled,
            boolean titleEnabled,
            boolean alertEnabled,
            NotificationProfile profile,
            String... replacements
    ) {
        NotificationIntent.ChatNotice chat = broadcastEnabled
                ? new NotificationIntent.ChatNotice(
                        profile.getBroadcastTemplate(), replacements)
                : null;
        NotificationIntent.TitleNotice title = titleEnabled
                ? new NotificationIntent.TitleNotice(
                        new NotificationIntent.ChatNotice(
                                profile.getTitleTemplate(), replacements),
                        new NotificationIntent.ChatNotice(
                                profile.getSubtitleTemplate(), replacements),
                        TITLE_FADE_IN_TICKS,
                        TITLE_STAY_TICKS,
                        TITLE_FADE_OUT_TICKS)
                : null;
        NotificationIntent.SoundNotice sound = alertEnabled
                ? new NotificationIntent.SoundNotice(
                        profile.getSoundKey(),
                        profile.getSoundVolume(),
                        profile.getSoundPitch())
                : null;
        return new NotificationIntent(source, chat, title, sound);
    }
}
