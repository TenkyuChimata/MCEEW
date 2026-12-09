package jp.wolfx.mceew.testing;

import java.util.List;
import jp.wolfx.mceew.WolfxMessageProcessor;
import jp.wolfx.mceew.WolfxMessageProcessor.Outcome;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

/** Checks the positional source switches and time format exposed by each proxy constructor. */
public interface ProxyProcessorContract {
    WolfxMessageProcessor createProcessor(boolean[] enabled, String timeFormat);

    @Test
    default void constructorForwardsEachSourceSwitchIndependently() {
        List<String> types = List.of("jma_eew", "sc_eew", "fj_eew", "cwa_eew", "cenc_eew", "cq_eew");
        for (int source = 0; source < types.size(); source++) {
            boolean[] enabled = new boolean[types.size()];
            enabled[source] = true;
            WolfxMessageProcessor processor = createProcessor(enabled, "HH:mm:ss");
            for (int i = 0; i < types.size(); i++) {
                String type = types.get(i);
                Outcome expected = i == source ? Outcome.FRESH_REALTIME : Outcome.DISABLED_REALTIME;
                String frame = i == source ? WolfxFixtures.currentReport(type).toString() : "{\"type\":\"" + type + "\"}";
                assertEquals(expected, processor.process(frame).outcome(),
                        "enabled=" + types.get(source) + ", frame=" + type);
            }
        }
    }

    @Test
    default void constructorForwardsConfiguredListTimeFormat() {
        WolfxMessageProcessor processor = createProcessor(new boolean[6], "yyyy年MM月dd日 HH時mm分ss秒");
        assertEquals("2024年01月01日 16時10分08秒 能登半島沖 §d7", processor.process(WolfxFixtures.fixture("jma_eqlist"))
                .earthquakeList().render("%origin_time% %region% %shindo%"));
    }
}
