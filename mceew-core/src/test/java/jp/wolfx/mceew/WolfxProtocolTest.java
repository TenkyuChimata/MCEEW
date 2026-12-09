package jp.wolfx.mceew;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.List;
import jp.wolfx.mceew.WolfxMessageProcessor.Outcome;
import jp.wolfx.mceew.message.JmaEewEvent;
import jp.wolfx.mceew.message.RealtimeEewEvent;
import jp.wolfx.mceew.notification.NotificationIntentFactory;
import jp.wolfx.mceew.notification.NotificationProfile;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class WolfxProtocolTest {
    // Accept historical issue times for replay. Parsing, sequencing, rendering and caches are real.
    private final WolfxMessageProcessor processor = new WolfxMessageProcessor(new EarthquakeInfoCache(),
            new WolfxMessageProcessor.ProcessingPolicy(true, true, true, true, true, true, "HH:mm:ss"),
            (time, pattern, zone) -> true);

    @Test
    void liveRegionalQueriesPreserveIndependentEventIdsUnknownDepthAndOptionalFinal() throws IOException {
        for (String feed : List.of("fj_eew", "sc_eew", "cenc_eew", "cq_eew")) {
            JsonObject frame = fixture(feed);
            String id = frame.get("EventID").getAsString();
            RealtimeEewEvent first = fresh(frame);
            assertEquals(id, first.getEventId());
            assertEquals(id, render(first, "%event_id%"));
            assertEquals(Outcome.IGNORED, send(frame));
            frame.addProperty("ReportNum", 2);
            if ("fj_eew".equals(feed)) {
                frame.addProperty("isFinal", true);
                assertEquals("最終報", render(fresh(frame), "%type%"));
            } else {
                frame.add("Depth", null);
                assertEquals("不明", render(fresh(frame), "%depth%"));
            }
            frame.addProperty("ReportNum", 1);
            assertEquals(Outcome.IGNORED, send(frame));
        }
    }

    @Test
    void jmaSequenceHonorsWarningEscalationFinalAndCancellationOnce() throws IOException {
        JsonObject first = fixture("forecast_first");
        JsonObject update = fixture("forecast_update");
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
        assertEquals("取消", render(fresh(fixture("cancelled")), "%type%"));
    }

    @Test
    void jmaPublicWarningHasItsOwnSerialAndCancellationCanBeUnnumbered() throws IOException {
        JsonObject publicWarning = fixture("plum_warning");
        JsonObject forecast = fixture("forecast_update");
        forecast.add("EventID", publicWarning.get("EventID"));
        forecast.add("AnnouncedTime", publicWarning.get("AnnouncedTime"));
        assertEquals("4", fresh(forecast).getReportNumber());
        assertEquals("1", fresh(publicWarning).getReportNumber());
        assertEquals(Outcome.IGNORED, send(forecast));
        assertEquals(Outcome.IGNORED, send(publicWarning));
        forecast.addProperty("Serial", 5);
        assertEquals("5", fresh(forecast).getReportNumber());
        JsonObject cancel = fixture("cancelled");
        cancel.add("EventID", publicWarning.get("EventID"));
        cancel.add("AnnouncedTime", publicWarning.get("AnnouncedTime"));
        cancel.remove("Serial");
        assertEquals("取消|—", render(fresh(cancel), "%type%|%num%"));
        assertEquals(Outcome.IGNORED, send(cancel));
        assertEquals(Outcome.IGNORED, send(publicWarning));
    }

    @Test
    void jmaProductsExposeClassificationWarningAreasAndDetectionTime() throws IOException {
        JmaEewEvent warning = (JmaEewEvent) fresh(fixture("plum_warning"));
        assertEquals("一般向け緊急地震速報|石川県能登|仮定値|仮定値",
                render(warning, "%code_type%|%warn_areas%|%depth%|%mag%"));
        JmaEewEvent level = (JmaEewEvent) fresh(fixture("level_method"));
        assertEquals("検知|不明|仮定値", render(level, "%origin_label%|%mag%|%depth%"));
        JmaEewEvent live = (JmaEewEvent) fresh(fixture("jma_eew"));
        assertTrue(live.isFinalReport());
        assertEquals("発生|3.7", render(live, "%origin_label%|%mag%"));
        assertTrue(render(fresh(fixture("forecast_final")), "%warn_areas%").contains("ほか"));
    }

    @Test
    void malformedReportDoesNotConsumeAValidSequenceAndLegacyMagnitudeIsReadable() throws IOException {
        JsonObject frame = fixture("sc_eew");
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
    void jmaUnusedHeadLeavesTheLatestUsableQueryAvailable() throws IOException {
        JsonObject valid = fixture("jma_eqlist");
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
    void jmaListBackfillIsSilentButObservedZeroAndHeadCorrectionsAreDistinct() throws IOException {
        JsonObject list = fixture("jma_eqlist");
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
    void legacyCencHeadFollowsPublicationOrderWhenIssueTimesAreMissing() throws IOException {
        JsonObject list = fixture("cenc_eqlist");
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
    void cencReviewAndReportTimesSurviveHistoryChangesAndStaleReplays() throws IOException {
        JsonObject reviewed = fixture("cenc_eqlist");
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

    private static JsonObject fixture(String name) throws IOException {
        try (InputStream stream = WolfxProtocolTest.class.getResourceAsStream("/wolfx/" + name + ".json")) {
            assertNotNull(stream);
            JsonObject data = JsonParser.parseString(new String(stream.readAllBytes(), StandardCharsets.UTF_8)).getAsJsonObject();
            if (!data.has("type")) data.addProperty("type", "jma_eew");
            return data;
        }
    }
}
