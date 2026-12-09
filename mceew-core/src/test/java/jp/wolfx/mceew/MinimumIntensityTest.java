package jp.wolfx.mceew;

import com.google.gson.JsonObject;
import java.util.List;
import java.util.Map;
import jp.wolfx.mceew.WolfxMessageProcessor.Outcome;
import jp.wolfx.mceew.WolfxMessageProcessor.ProcessingPolicy;
import jp.wolfx.mceew.message.MinimumIntensity;
import jp.wolfx.mceew.message.WolfxMessageRouter.MessageType;
import org.junit.jupiter.api.Test;

import static jp.wolfx.mceew.testing.WolfxFixtures.recordedReport;
import static org.junit.jupiter.api.Assertions.*;

class MinimumIntensityTest {
    private final WolfxMessageProcessor processor = new WolfxMessageProcessor(new EarthquakeInfoCache(),
            null, (time, pattern, zone) -> true);

    @Test
    void classMinimumsAreInclusiveAndRecognizeBothSplitClassNotations() {
        List<String> classes = List.of("0", "1", "2", "3", "4", "5弱", "5強", "6弱", "6強", "7");
        List<String> aliases = List.of("0", "1", "2.0", "3", "4", "5-", "5+", "6-", "6+", "7");
        Map<String, MessageType> feeds = Map.of("jma_eew", MessageType.JMA_EEW,
                "cwa_eew", MessageType.CWA_EEW, "jma_eqlist", MessageType.JMA_EARTHQUAKE_LIST);
        feeds.forEach((key, feed) -> {
            for (int min = 0; min < classes.size(); min++) {
                MinimumIntensity words = MinimumIntensity.fromConfig(Map.of(key, classes.get(min)));
                MinimumIntensity signs = MinimumIntensity.fromConfig(Map.of(key, aliases.get(min)));
                for (int i = 0; i < classes.size(); i++) {
                    assertEquals(i >= min, words.allows(feed, aliases.get(i)), key + " " + aliases.get(i));
                    assertEquals(i >= min, signs.allows(feed, classes.get(i)), key + " " + classes.get(i));
                }
            }
        });
    }

    @Test
    void missingAmbiguousOrUnknownClassPassesButAnInvalidConfiguredMinimumIsRejected() {
        MinimumIntensity minimum = MinimumIntensity.fromConfig(Map.of("cwa_eew", "6强"));
        for (String unknown : List.of("", "不明", "未知", "-", "5", "6", "5.5", "new label")) {
            assertTrue(minimum.allows(MessageType.CWA_EEW, unknown), unknown);
        }
        assertTrue(minimum.allows(MessageType.JMA_EEW, "1"));
        assertThrows(IllegalArgumentException.class, () -> MinimumIntensity.fromConfig("5-"));
        for (Map<?, ?> invalid : List.of(Map.of("jma_eew", 5), Map.of("cwa_eew", "6.5"),
                Map.of("sc_eew", "5-"), Map.of("cq_eew", 0), Map.of("cenc_eqlist", 13),
                Map.of("cenc_eew", true), Map.of("fj_eew", 5), Map.of("typo", 2))) {
            Exception error = assertThrows(IllegalArgumentException.class, () -> MinimumIntensity.fromConfig(invalid));
            assertTrue(error.getMessage().contains("minimum_intensity." + invalid.keySet().iterator().next()));
        }
    }

    @Test
    void mainlandFeedsCompareRawEstimatesAndTrackEvenTheFirstSuppressedReport() {
        ProcessingPolicy policy = policy(Map.of("sc_eew", 6, "cq_eew", "6", "cenc_eew", 6));
        for (String feed : List.of("sc_eew", "cq_eew", "cenc_eew")) {
            JsonObject report = recordedReport(feed);
            report.addProperty("EventID", "same-id-across-feeds");
            report.addProperty("Magnitude", 7.0);
            report.addProperty("MaxIntensity", 5.99);
            assertEquals(Outcome.BELOW_MINIMUM, send(report, policy));
            report.addProperty("MaxIntensity", "6.00");
            assertEquals(Outcome.IGNORED, send(report, policy), "same serial and time");
            report.addProperty("ReportNum", 2);
            assertEquals(Outcome.FRESH_REALTIME, send(report, policy));
            report.addProperty("ReportNum", 3);
            report.addProperty("MaxIntensity", 4);
            assertEquals(Outcome.FRESH_REALTIME, send(report, policy));
            report.addProperty("EventID", "unknown-estimate");
            report.addProperty("MaxIntensity", "未知");
            assertEquals(Outcome.FRESH_REALTIME, send(report, policy));
        }
        assertEquals(Outcome.FRESH_REALTIME, send(recordedReport("fj_eew"), policy));
    }

    @Test
    void jmaSameSerialCorrectionCanOpenAnEventThenDowngradeFinalAndCancelPassOnce() {
        ProcessingPolicy policy = policy(Map.of("jma_eew", "5+"));
        JsonObject report = recordedReport("forecast_first");
        report.addProperty("MaxIntensity", "5弱");
        assertEquals(Outcome.BELOW_MINIMUM, send(report, policy));
        report.addProperty("MaxIntensity", "5強");
        report.addProperty("AnnouncedTime", "2026/11/08 01:04:48");
        assertEquals(Outcome.FRESH_REALTIME, send(report, policy));
        assertEquals(Outcome.IGNORED, send(report, policy));

        ProcessingPolicy higher = policy(Map.of("jma_eew", 7));
        report.addProperty("MaxIntensity", 2);
        report.addProperty("isFinal", true);
        assertEquals(Outcome.FRESH_REALTIME, send(report, higher));
        report.remove("MaxIntensity");
        report.remove("Serial");
        report.addProperty("isCancel", true);
        assertEquals(Outcome.FRESH_REALTIME, send(report, higher));
        assertEquals(Outcome.IGNORED, send(report, higher));
    }

    @Test
    void officialWarningBypassesShindoButCannotOpenTrainingReportsWithTheSameId() {
        ProcessingPolicy policy = policy(Map.of("jma_eew", 7));
        JsonObject report = recordedReport("forecast_first");
        assertEquals(Outcome.BELOW_MINIMUM, send(report, policy));
        report.addProperty("isWarn", true);
        assertEquals(Outcome.FRESH_REALTIME, send(report, policy));
        report.addProperty("isTraining", true);
        assertEquals(Outcome.BELOW_MINIMUM, send(report, policy));
        report.addProperty("isFinal", true);
        assertEquals(Outcome.BELOW_MINIMUM, send(report, policy));
        report.addProperty("isCancel", true);
        assertEquals(Outcome.BELOW_MINIMUM, send(report, policy));
        assertEquals(Outcome.IGNORED, send(report, policy));
        report.addProperty("isTraining", false);
        assertEquals(Outcome.FRESH_REALTIME, send(report, policy));
    }

    @Test
    void separatelyIssuedPublicWarningCanQualifyAfterANewerForecast() {
        ProcessingPolicy policy = policy(Map.of("jma_eew", 7));
        JsonObject warning = recordedReport("plum_warning");
        JsonObject forecast = recordedReport("forecast_update");
        forecast.add("EventID", warning.get("EventID"));
        forecast.addProperty("AnnouncedTime", "2023/05/05 21:58:17");
        assertEquals(Outcome.BELOW_MINIMUM, send(forecast, policy));
        assertEquals(Outcome.FRESH_REALTIME, send(warning, policy));
        assertEquals(Outcome.IGNORED, send(warning, policy));
        forecast.addProperty("Serial", 5);
        forecast.addProperty("AnnouncedTime", "2023/05/05 21:58:16");
        assertEquals(Outcome.IGNORED, send(forecast, policy));
        forecast.addProperty("AnnouncedTime", "2023/05/05 21:58:18");
        forecast.addProperty("isFinal", true);
        assertEquals(Outcome.FRESH_REALTIME, send(forecast, policy));
        warning.addProperty("Serial", 2);
        assertEquals(Outcome.IGNORED, send(warning, policy));
        warning.add("AnnouncedTime", forecast.get("AnnouncedTime"));
        assertEquals(Outcome.FRESH_REALTIME, send(warning, policy));
        assertEquals(Outcome.IGNORED, send(warning, policy));
        forecast.addProperty("Serial", 6);
        forecast.addProperty("isFinal", false);
        assertEquals(Outcome.IGNORED, send(forecast, policy));
    }

    @Test
    void sparseCwaCancellationUsesFeedIdAndPassesWhenLocalHistoryIsMissing() {
        ProcessingPolicy policy = policy(Map.of("cwa_eew", "6弱"));
        JsonObject report = recordedReport("cwa_eew");
        assertEquals(Outcome.BELOW_MINIMUM, send(report, policy));
        JsonObject cancel = report.deepCopy();
        cancel.addProperty("isCancel", true);
        cancel.remove("OriginTime");
        cancel.remove("ReportNum");
        cancel.remove("MaxIntensity");
        assertEquals(Outcome.BELOW_MINIMUM, send(cancel, policy));
        cancel.addProperty("ID", 100);
        assertEquals(Outcome.FRESH_REALTIME, send(cancel, policy));
        assertEquals(Outcome.IGNORED, send(cancel, policy));
        report.addProperty("ID", 101);
        report.remove("MaxIntensity");
        assertEquals(Outcome.FRESH_REALTIME, send(report, policy));
    }

    @Test
    void jmaBootstrapStaysSilentAndLongPeriodCanOpenAChangedReportIndependently() {
        ProcessingPolicy policy = policy(Map.of("jma_eqlist", "6+"));
        JsonObject list = recordedReport("jma_eqlist");
        JsonObject head = list.getAsJsonObject("No1");
        head.addProperty("shindo", "7");
        assertEquals(Outcome.CACHE_FIRST_VALUE, send(list, policy));
        head.addProperty("shindo", "5+");
        head.addProperty("max_lpgm", "2");
        list.addProperty("md5", "0".repeat(32));
        assertEquals(Outcome.BELOW_MINIMUM, send(list, policy));
        assertEquals("§65+|2", processor.latestJmaEarthquakeList().orElseThrow().render("%shindo%|%max_lpgm%"));
        head.addProperty("max_lpgm", 3);
        list.addProperty("md5", "1".repeat(32));
        assertEquals(Outcome.CACHE_CHANGED, send(list, policy));
        head.addProperty("max_lpgm", "0");
        list.addProperty("md5", "2".repeat(32));
        assertEquals(Outcome.CACHE_CHANGED, send(list, policy));
        assertEquals(Outcome.CACHE_UNCHANGED, send(list, policy));
    }

    @Test
    void cencReferenceCorrectionsFollowTheAdmittedEventAcrossInterveningHeads() {
        ProcessingPolicy policy = policy(Map.of("cenc_eew", 2, "cenc_eqlist", 10));
        JsonObject list = recordedReport("cenc_eqlist");
        JsonObject head = list.getAsJsonObject("No1");
        head.addProperty("EventID", "A");
        head.addProperty("intensity", "9");
        assertEquals(Outcome.CACHE_FIRST_VALUE, send(list, policy));
        head.addProperty("location", "revised A");
        list.addProperty("md5", "a".repeat(32));
        assertEquals(Outcome.BELOW_MINIMUM, send(list, policy));
        assertEquals("revised A", processor.latestCencEarthquakeList().orElseThrow().render("%region%"));
        head.addProperty("intensity", "10");
        list.addProperty("md5", "b".repeat(32));
        assertEquals(Outcome.CACHE_CHANGED, send(list, policy));
        head.addProperty("EventID", "B");
        head.addProperty("intensity", 3);
        list.addProperty("md5", "c".repeat(32));
        assertEquals(Outcome.BELOW_MINIMUM, send(list, policy));
        head.addProperty("EventID", "A");
        list.addProperty("md5", "d".repeat(32));
        assertEquals(Outcome.CACHE_CHANGED, send(list, policy));
        assertEquals(Outcome.CACHE_UNCHANGED, send(list, policy));
    }

    private ProcessingPolicy policy(Map<String, ?> values) {
        return new ProcessingPolicy(true, true, true, true, true, true, "HH:mm:ss",
                MinimumIntensity.fromConfig(values));
    }

    private Outcome send(JsonObject report, ProcessingPolicy policy) {
        return processor.process(report.toString(), policy).outcome();
    }
}
