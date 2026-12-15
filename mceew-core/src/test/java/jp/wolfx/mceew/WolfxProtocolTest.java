package jp.wolfx.mceew;

import com.google.gson.JsonObject;
import java.util.List;
import jp.wolfx.mceew.WolfxMessageProcessor.Outcome;
import jp.wolfx.mceew.message.JmaEewEvent;
import jp.wolfx.mceew.message.RealtimeEewEvent;
import jp.wolfx.mceew.notification.NotificationIntentFactory;
import jp.wolfx.mceew.notification.NotificationProfile;
import org.junit.jupiter.api.Test;
import static jp.wolfx.mceew.testing.WolfxFixtures.recordedReport;
import static org.junit.jupiter.api.Assertions.*;

class WolfxProtocolTest {
    // Accept historical issue times for replay. Parsing, sequencing, rendering and caches are real.
    private final WolfxMessageProcessor processor = new WolfxMessageProcessor(new EarthquakeInfoCache(),
            new WolfxMessageProcessor.ProcessingPolicy(true, true, true, true, true, true, "HH:mm:ss"),
            (time, pattern, zone) -> true);

    @Test
    void liveRegionalQueriesPreserveIndependentEventIdsUnknownDepthAndOptionalFinal() {
        for (String feed : List.of("fj_eew", "sc_eew", "cenc_eew", "cq_eew")) {
            JsonObject frame = recordedReport(feed);
            String id = frame.get("EventID").getAsString();
            RealtimeEewEvent first = fresh(frame);
            assertEquals(id, first.getEventId());
            assertEquals(id, render(first, "%event_id%"));
            assertEquals(frame.get("ID").getAsString(), render(first, "%warning_id%"));
            assertEquals(first.getReportTime().substring(11), render(first, "%issued_time%"));
            if ("sc_eew".equals(feed)) assertEquals("", render(first, "{?深度 %depth%}"));
            assertEquals(Outcome.IGNORED, send(frame));
            frame.addProperty("ReportNum", 2);
            if ("fj_eew".equals(feed)) {
                frame.addProperty("isFinal", true);
                assertEquals("最终报", render(fresh(frame), "%type%"));
            } else {
                frame.add("Depth", null);
                assertEquals("不明", render(fresh(frame), "%depth%"));
            }
            frame.addProperty("ReportNum", 1);
            assertEquals(Outcome.IGNORED, send(frame));
        }
    }

    @Test
    void jmaSequenceHonorsWarningEscalationFinalAndCancellationOnce() {
        JsonObject first = recordedReport("forecast_first");
        JsonObject update = recordedReport("forecast_update");
        assertEquals("予報", render(fresh(first), "%flag%"));
        assertEquals(Outcome.IGNORED, send(first));
        assertEquals("", render(fresh(update), "%warn_areas%"));
        assertEquals(Outcome.IGNORED, send(first));
        update.addProperty("Title", "予報");
        update.addProperty("isWarn", true);
        assertEquals("警報", render(fresh(update), "%flag%"));
        update.addProperty("isFinal", true);
        assertEquals("最終報", render(fresh(update), "%type%"));
        assertEquals(Outcome.IGNORED, send(update));
        update.addProperty("isCancel", true);
        assertEquals("取消", render(fresh(update), "%type%"));
        assertEquals(Outcome.IGNORED, send(update));
        update.addProperty("isCancel", false);
        update.addProperty("Serial", 20);
        assertEquals(Outcome.IGNORED, send(update));
        assertEquals("取消", render(fresh(recordedReport("cancelled")), "%type%"));
    }

    @Test
    void jmaPublicWarningHasItsOwnSerialAndCancellationCanBeUnnumbered() {
        JsonObject publicWarning = recordedReport("plum_warning");
        JsonObject forecast = recordedReport("forecast_update");
        forecast.add("EventID", publicWarning.get("EventID"));
        forecast.add("AnnouncedTime", publicWarning.get("AnnouncedTime"));
        assertEquals("4", fresh(forecast).getReportNumber());
        assertEquals("1", fresh(publicWarning).getReportNumber());
        assertEquals(Outcome.IGNORED, send(forecast));
        assertEquals(Outcome.IGNORED, send(publicWarning));
        forecast.addProperty("Serial", 5);
        assertEquals("5", fresh(forecast).getReportNumber());
        JsonObject cancel = recordedReport("cancelled");
        cancel.add("EventID", publicWarning.get("EventID"));
        cancel.add("AnnouncedTime", publicWarning.get("AnnouncedTime"));
        cancel.remove("Serial");
        assertEquals("取消|—", render(fresh(cancel), "%type%|%num%"));
        assertEquals(Outcome.IGNORED, send(cancel));
        assertEquals(Outcome.IGNORED, send(publicWarning));
    }

    @Test
    void jmaProductsExposeClassificationWarningAreasAndDetectionTime() {
        JmaEewEvent warning = (JmaEewEvent) fresh(recordedReport("plum_warning"));
        assertEquals("一般向け緊急地震速報|石川県能登|仮定値|仮定値",
                render(warning, "%code_type%|%warn_areas%|%depth%|%mag%"));
        assertEquals("37.4|137.4|", render(warning, "%lat%|%lon%|%coordinates%"));
        JmaEewEvent level = (JmaEewEvent) fresh(recordedReport("level_method"));
        assertEquals("検知|不明|仮定値", render(level, "%origin_label%|%mag%|%depth%"));
        assertEquals("", render(level, "%coordinates%"));
        JmaEewEvent live = (JmaEewEvent) fresh(recordedReport("jma_eew"));
        assertTrue(live.isFinalReport());
        assertEquals("発生|3.7", render(live, "%origin_label%|%mag%"));
        assertEquals("23:10:02|2026/12/07 23:10:02", render(live, "%issued_time%|%report_time%"));
        JmaEewEvent finalReport = (JmaEewEvent) fresh(recordedReport("forecast_final"));
        assertEquals("石川県能登、富山県西部 ほか38地域", render(finalReport, "%area_summary%"));
        assertTrue(render(finalReport, "%warn_areas%").endsWith("ほか32地域"));
        String all = render(finalReport, "%all_warn_areas%");
        assertEquals(40, all.split("、").length);
        assertTrue(all.endsWith("宮城県中部"));
    }

    @Test
    void jmaEarthquakeReportDepthCategoriesAreDistinctFromEewPlaceholders() {
        JsonObject list = recordedReport("jma_eqlist");
        JsonObject head = list.getAsJsonObject("No1");
        head.addProperty("depth", "0km");
        assertEquals("ごく浅い", new EarthquakeInfoCache.JmaSnapshot(list, head, "HH:mm").format("%depth%"));
        head.addProperty("depth", "700km");
        assertEquals("700km以上", new EarthquakeInfoCache.JmaSnapshot(list, head, "HH:mm").format("%depth%"));
        head.addProperty("depth", "不明");
        assertEquals("", new EarthquakeInfoCache.JmaSnapshot(list, head, "HH:mm").format("{?深さ %depth%}"));
    }

    @Test
    void cencReferenceReportKeepsFractionalIntensityAndWesternLongitude() {
        JsonObject list = recordedReport("cenc_eqlist");
        JsonObject head = list.getAsJsonObject("No1");
        head.addProperty("latitude", "-24.25");
        head.addProperty("longitude", "-67.15");
        head.addProperty("intensity", "6.3");
        assertEquals(Outcome.CACHE_FIRST_VALUE, send(list));
        assertEquals("24.25°S 67.15°W|§26.3", processor.latestCencEarthquakeList().orElseThrow()
                .render("%coordinates%|%shindo%"));
    }

    @Test
    void forecastAreasAndChangesSurviveAnIntensityOnlyJmaReport() {
        JsonObject update = recordedReport("forecast_update");
        update.remove("Hypocenter");
        update.remove("Magnitude");
        update.remove("Magunitude");
        update.remove("OriginTime");
        update.getAsJsonArray("WarnArea").add(update.getAsJsonArray("WarnArea").get(0).deepCopy());
        update.getAsJsonObject("MaxIntChange").addProperty("String", "最大予測震度が大きくなった");
        assertEquals("静岡県西部||最大予測震度が大きくなった|§a4", render(fresh(update),
                "%forecast_areas%|%warn_areas%|%intensity_change%|%shindo%{? 発生 %origin_time%}"));
        assertEquals("", render(fresh(recordedReport("level_method")), "%intensity_change%"));
    }

    @Test
    void cwaHttpSampleAndSparseCancellationShareTheFeedIdAfterAnOriginRevision() {
        JsonObject first = recordedReport("cwa_eew");
        assertEquals("宜蘭縣南澳鄉|4.6|40.0km|§b2", render(fresh(first), "%region%|%mag%|%depth%|%shindo%"));
        JsonObject update = first.deepCopy();
        update.addProperty("OriginTime", "2026-12-02 20:03:38");
        update.addProperty("ReportNum", 2);
        fresh(update);
        JsonObject cancel = update.deepCopy();
        cancel.addProperty("isCancel", true);
        cancel.remove("ReportNum");
        cancel.remove("OriginTime");
        assertEquals("§7取消 宜蘭縣南澳鄉", render(fresh(cancel),
                "%status_color%%type% %region%{? 第%num%報}{? M%mag%}{? %lat%,%lon%}{? %depth%}{? %shindo%}"));
        assertEquals(Outcome.IGNORED, send(cancel));
        assertEquals(Outcome.IGNORED, send(first));
        update.addProperty("ReportNum", 3);
        assertEquals(Outcome.IGNORED, send(update));
        update.addProperty("ID", 1150089);
        assertEquals(Outcome.FRESH_REALTIME, send(update));
    }

    @Test
    void legacyJmaCancelCategoryWithdrawsThePreviousValuesWhenTheFlagIsAbsent() {
        JsonObject cancel = recordedReport("cancelled");
        cancel.remove("isCancel");
        assertEquals("§7取消", render(fresh(cancel), "%status_color%%type%{? %shindo%}{? M%mag%}{? %depth%}"));
        assertEquals(Outcome.IGNORED, send(cancel));
    }

    @Test
    void malformedReportDoesNotConsumeAValidSequenceAndLegacyMagnitudeIsReadable() {
        JsonObject frame = recordedReport("sc_eew");
        frame.addProperty("ReportNum", 1.5);
        assertThrows(ArithmeticException.class, () -> send(frame));
        frame.addProperty("ReportNum", "1");
        frame.addProperty("OriginTime", "2026-02-30 00:00:00");
        assertThrows(java.time.format.DateTimeParseException.class, () -> send(frame));
        frame.addProperty("OriginTime", "2026-02-28 00:00:00");
        frame.remove("Magnitude");
        frame.addProperty("MaxIntensity", "13");
        assertThrows(IllegalArgumentException.class, () -> send(frame));
        frame.addProperty("MaxIntensity", "6.1");
        assertEquals(frame.get("Magunitude").getAsString(), fresh(frame).getMagnitude());
    }

    @Test
    void regionalReportWithoutAnEstimateCanBeCorrectedWithTheSameSerial() {
        JsonObject frame = recordedReport("sc_eew");
        frame.remove("HypoCenter");
        frame.remove("Magnitude");
        frame.remove("Magunitude");
        frame.remove("MaxIntensity");
        assertThrows(IllegalArgumentException.class, () -> send(frame));

        frame.addProperty("MaxIntensity", "6");
        assertEquals("§26", render(fresh(frame), "%shindo%"));
        assertEquals(Outcome.IGNORED, send(frame));
    }

    @Test
    void jmaUnusedHeadLeavesTheLatestUsableQueryAvailable() {
        JsonObject valid = recordedReport("jma_eqlist");
        JsonObject empty = valid.deepCopy();
        JsonObject slot = empty.getAsJsonObject("No1");
        for (String key : List.copyOf(slot.keySet())) {
            slot.addProperty(key, "");
        }
        assertEquals(Outcome.IGNORED, send(empty));
        assertFalse(processor.hasJmaCacheValue());
        assertEquals(Outcome.CACHE_FIRST_VALUE, send(valid));
        assertEquals(Outcome.IGNORED, send(empty));
        assertEquals(valid.getAsJsonObject("No1").get("EventID").getAsString(), latestJma("%event_id%"));
    }

    @Test
    void jmaListBackfillIsSilentButObservedZeroAndHeadCorrectionsAreDistinct() {
        JsonObject list = recordedReport("jma_eqlist");
        assertEquals(Outcome.CACHE_FIRST_VALUE, send(list));
        assertEquals("", latestJma("%max_lpgm%"));
        list.getAsJsonObject("No2").addProperty("info", "補完");
        list.addProperty("md5", "1".repeat(32));
        assertEquals(Outcome.CACHE_UNCHANGED, send(list));
        list.getAsJsonObject("No1").addProperty("max_lpgm", "0");
        list.addProperty("md5", "2".repeat(32));
        assertEquals(Outcome.CACHE_CHANGED, send(list));
        assertEquals("0", latestJma("%max_lpgm%"));
        assertEquals(Outcome.CACHE_UNCHANGED, send(list));
        list.getAsJsonObject("No1").addProperty("max_lpgm", "4");
        list.addProperty("md5", "3".repeat(32));
        assertEquals(Outcome.CACHE_CHANGED, send(list));
        assertEquals("4", latestJma("%max_lpgm%"));

        // A withdrawal promotes No2. An old earthquake must not be broadcast as new.
        list.add("No1", list.get("No2").deepCopy());
        list.addProperty("md5", "4".repeat(32));
        assertEquals(Outcome.CACHE_UNCHANGED, send(list));
        assertEquals(list.getAsJsonObject("No2").get("EventID").getAsString(), latestJma("%event_id%"));
    }

    @Test
    void officialTitleAndIssueTimeOnlyCorrectionsRefreshTheDisplayedHead() {
        JsonObject jma = recordedReport("jma_eqlist");
        assertEquals(Outcome.CACHE_FIRST_VALUE, send(jma));
        jma.getAsJsonObject("No1").addProperty("Title", "遠地地震に関する情報");
        jma.addProperty("md5", "3".repeat(32));
        assertEquals(Outcome.CACHE_CHANGED, send(jma));
        assertEquals("遠地地震に関する情報", latestJma("%report_title%{? 階級 %max_lpgm%}"));

        JsonObject cenc = recordedReport("cenc_eqlist");
        JsonObject head = cenc.getAsJsonObject("No1");
        head.remove("location");
        head.addProperty("depth", "15km");
        head.addProperty("intensity", "未知");
        assertEquals(Outcome.CACHE_FIRST_VALUE, send(cenc));
        head.addProperty("ReportTime", "2026-12-08 15:37:01");
        cenc.addProperty("md5", "3".repeat(32));
        assertEquals(Outcome.CACHE_CHANGED, send(cenc));
        assertEquals("甘肃甘南州迭部县 15km 2026-12-08 15:37:01",
                processor.latestCencEarthquakeList().orElseThrow()
                        .render("%region% %depth% %report_time%{? 烈度 %shindo%度}"));
        assertEquals(Outcome.CACHE_UNCHANGED, send(cenc));
    }

    @Test
    void legacyCencHeadFollowsPublicationOrderWhenIssueTimesAreMissing() {
        JsonObject list = recordedReport("cenc_eqlist");
        JsonObject first = list.getAsJsonObject("No1");
        first.remove("EventID");
        first.remove("ReportTime");
        assertEquals(Outcome.CACHE_FIRST_VALUE, send(list));

        // A different event can be published later despite having occurred earlier.
        JsonObject laterPublication = list.getAsJsonObject("No2").deepCopy();
        laterPublication.remove("EventID");
        laterPublication.remove("ReportTime");
        list.add("No1", laterPublication);
        list.addProperty("md5", "7".repeat(32));
        assertEquals(Outcome.CACHE_CHANGED, send(list));
        assertEquals(Outcome.CACHE_UNCHANGED, send(list));
        assertEquals(laterPublication.get("location").getAsString(),
                processor.latestCencEarthquakeList().orElseThrow().render("%region%"));
    }

    @Test
    void cencReviewAndReportTimesSurviveHistoryChangesAndStaleReplays() {
        JsonObject reviewed = recordedReport("cenc_eqlist");
        JsonObject automatic = reviewed.deepCopy();
        JsonObject head = automatic.getAsJsonObject("No1");
        head.addProperty("ReportTime", head.get("time").getAsString());
        head.addProperty("type", "automatic");
        automatic.addProperty("md5", "5".repeat(32));
        assertEquals(Outcome.CACHE_FIRST_VALUE, send(automatic));
        assertEquals(Outcome.CACHE_CHANGED, send(reviewed));
        assertEquals(Outcome.CACHE_UNCHANGED, send(automatic));
        WolfxMessageProcessor.EarthquakeListPresentation latest = processor.latestCencEarthquakeList().orElseThrow();
        assertEquals("正式测定|2026-12-08 15:35:46|15:30:51", latest.render("%flag%|%report_time%|%origin_time%"));
        assertEquals("15:35:46", latest.render("%issued_time%"));
        assertEquals("2026-12-08", latest.render("%issued_time%", "yyyy-MM-dd"));
        assertEquals("2026-12-08", latest.render("%origin_time%", "yyyy-MM-dd"));
        reviewed.getAsJsonObject("No2").addProperty("location", "訂正");
        reviewed.addProperty("md5", "6".repeat(32));
        assertEquals(Outcome.CACHE_UNCHANGED, send(reviewed));
    }

    private String latestJma(String template) {
        return processor.latestJmaEarthquakeList().orElseThrow().render(template);
    }

    private Outcome send(JsonObject object) {
        return processor.process(object.toString()).outcome();
    }

    private RealtimeEewEvent fresh(JsonObject object) {
        WolfxMessageProcessor.ProcessingResult result = processor.process(object.toString());
        assertEquals(Outcome.FRESH_REALTIME, result.outcome());
        return result.realtimeEvent();
    }

    private String render(RealtimeEewEvent event, String template) {
        NotificationProfile profile = new NotificationProfile(template, "", "", "", 0, 0);
        return NotificationIntentFactory.fromRealtime(event, "HH:mm:ss", true, false, false, profile).getChat().render();
    }
}
