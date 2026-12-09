package jp.wolfx.mceew;

import com.google.gson.JsonObject;
import jp.wolfx.mceew.testing.ProxyProcessorContract;
import jp.wolfx.mceew.testing.WolfxFixtures;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

class VelocityMessageProcessorTest implements ProxyProcessorContract {
    @Override
    public WolfxMessageProcessor createProcessor(boolean[] enabled, String timeFormat) {
        return new VelocityMessageProcessor(
                enabled[0], enabled[1], enabled[2], enabled[3], enabled[4], enabled[5], timeFormat);
    }

    @Test
    void defaultConstructorRejectsInvalidReportTime() {
        VelocityMessageProcessor processor = new VelocityMessageProcessor(true, true, true, true, true, true);
        JsonObject frame = WolfxFixtures.currentReport("jma_eew");
        frame.addProperty("AnnouncedTime", "not-a-timestamp");

        WolfxMessageProcessor.ProcessingResult result = processor.process(frame.toString());
        assertEquals(WolfxMessageProcessor.Outcome.STALE_REALTIME, result.outcome());
        assertNull(result.realtimeEvent());
    }
}
