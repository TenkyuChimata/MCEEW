package jp.wolfx.mceew;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.util.List;
import jp.wolfx.mceew.WolfxMessageProcessor.Outcome;
import jp.wolfx.mceew.WolfxMessageProcessor.ProcessingPolicy;
import jp.wolfx.mceew.WolfxMessageProcessor.ProcessingResult;
import jp.wolfx.mceew.message.WolfxMessageRouter.MessageType;
import org.junit.jupiter.api.Test;

import static jp.wolfx.mceew.testing.WolfxFixtures.fixture;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class WolfxMessageProcessorTest {
    private static final ProcessingPolicy ENABLED = new ProcessingPolicy(true, true, true, true, true, true, "HH:mm:ss");
    private static final ProcessingPolicy DISABLED = new ProcessingPolicy(false, false, false, false, false, false, "HH:mm:ss");

    @Test
    void freshnessUsesEachFeedsIssueTimePatternAndZone() {
        assertFreshness("jma_eew", MessageType.JMA_EEW, "AnnouncedTime", "yyyy/MM/dd HH:mm:ss", "Asia/Tokyo");
        assertFreshness("sc_eew", MessageType.SICHUAN_EEW, "ReportTime", "yyyy-MM-dd HH:mm:ss", "Asia/Shanghai");
        assertFreshness("fj_eew", MessageType.FUJIAN_EEW, "ReportTime", "yyyy-MM-dd HH:mm:ss", "Asia/Shanghai");
        assertFreshness("cwa_eew", MessageType.CWA_EEW, "ReportTime", "yyyy-MM-dd HH:mm:ss", "Asia/Taipei");
        assertFreshness("cenc_eew", MessageType.CENC_EEW, "ReportTime", "yyyy-MM-dd HH:mm:ss", "Asia/Shanghai");
        assertFreshness("cq_eew", MessageType.CHONGQING_EEW, "ReportTime", "yyyy-MM-dd HH:mm:ss", "Asia/Shanghai");
    }

    private static void assertFreshness(String name, MessageType type, String field, String pattern, String zone) {
        String frame = fixture(name);
        String issueTime = JsonParser.parseString(frame).getAsJsonObject().get(field).getAsString();
        WolfxMessageProcessor processor = new WolfxMessageProcessor(new EarthquakeInfoCache(), ENABLED,
                (time, actualPattern, actualZone) -> {
                    assertEquals(issueTime, time, name);
                    assertEquals(pattern, actualPattern, name);
                    assertEquals(zone, actualZone.getId(), name);
                    return false;
                });
        ProcessingResult result = processor.process(frame);
        assertEquals(type, result.messageType(), name);
        assertEquals(Outcome.STALE_REALTIME, result.outcome(), name);
        assertNull(result.realtimeEvent(), name);
    }

    @Test
    void perMessagePolicyGatesBeforeFieldParsingAndKeepsCachedReports() {
        WolfxMessageProcessor processor = new WolfxMessageProcessor(new EarthquakeInfoCache(), ENABLED,
                (time, pattern, zone) -> true);
        for (String type : List.of("jma_eew", "sc_eew", "fj_eew", "cwa_eew", "cenc_eew", "cq_eew")) {
            String incomplete = "{\"type\":\"" + type + "\"}";
            ProcessingResult disabled = processor.process(incomplete, DISABLED);
            assertEquals(Outcome.DISABLED_REALTIME, disabled.outcome(), type);
            assertNull(disabled.realtimeEvent(), type);
            assertThrows(IllegalArgumentException.class, () -> processor.process(incomplete), type);
            ProcessingResult enabled = processor.process(fixture(type));
            assertEquals(Outcome.FRESH_REALTIME, enabled.outcome(), type);
            assertNotNull(enabled.realtimeEvent(), type);
        }

        assertEquals(Outcome.CACHE_FIRST_VALUE, processor.process(fixture("jma_eqlist"), DISABLED).outcome());
        assertEquals(Outcome.CACHE_UNCHANGED, processor.process(fixture("jma_eqlist"), ENABLED).outcome());
    }

    @Test
    void bothListCachesPublishCorrectionsEvenWithRealtimeDisabled() {
        WolfxMessageProcessor processor = new WolfxMessageProcessor(new EarthquakeInfoCache(), DISABLED,
                (time, pattern, zone) -> { throw new AssertionError("List frames have no freshness gate"); });
        assertFalse(processor.hasJmaCacheValue());
        assertFalse(processor.hasCencCacheValue());
        for (String name : List.of("jma_eqlist", "cenc_eqlist")) {
            String first = fixture(name);
            JsonObject corrected = JsonParser.parseString(first).getAsJsonObject();
            JsonObject head = corrected.getAsJsonObject("No1");
            String region = head.get("location").getAsString();
            ProcessingResult initial = processor.process(first);
            assertEquals(Outcome.CACHE_FIRST_VALUE, initial.outcome(), name);
            assertEquals(Outcome.CACHE_UNCHANGED, processor.process(first).outcome(), name);
            head.addProperty("location", name + "訂正");
            ProcessingResult replay = processor.process(corrected.toString());
            assertEquals(Outcome.CACHE_UNCHANGED, replay.outcome(), name);
            assertEquals(region, replay.earthquakeList().render("%region%"), name);

            corrected.addProperty("md5", "c".repeat(32));
            ProcessingResult latest = processor.process(corrected.toString());
            assertEquals(Outcome.CACHE_CHANGED, latest.outcome(), name);
            assertEquals(name + "訂正", latest.earthquakeList().render("%region%"), name);
            assertEquals(region, initial.earthquakeList().render("%region%"), name);
        }
        assertTrue(processor.hasJmaCacheValue());
        assertTrue(processor.hasCencCacheValue());
        assertEquals("jma_eqlist訂正", processor.latestJmaEarthquakeList().orElseThrow().render("%region%"));
        assertEquals("cenc_eqlist訂正", processor.latestCencEarthquakeList().orElseThrow().render("%region%"));
    }

    @Test
    void heartbeatAndUnknownFramesAreIgnoredWhileInvalidJsonIsRejected() {
        WolfxMessageProcessor processor = new WolfxMessageProcessor(new EarthquakeInfoCache(), ENABLED,
                (time, pattern, zone) -> { throw new AssertionError("Unexpected realtime event"); });
        assertEquals(Outcome.IGNORED, processor.process(fixture("heartbeat")).outcome());
        assertEquals(Outcome.IGNORED, processor.process(fixture("unknown")).outcome());
        assertThrows(IllegalStateException.class, () -> processor.process("not-json"));
    }
}
