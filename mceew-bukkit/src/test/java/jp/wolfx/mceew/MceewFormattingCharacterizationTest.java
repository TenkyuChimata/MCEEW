package jp.wolfx.mceew;

import com.google.gson.JsonObject;
import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class MceewFormattingCharacterizationTest {

    @Test
    void invalidReportTimeProducesNoNotification() {
        MceewCharacterizationSupport.Harness harness = MceewCharacterizationSupport.harness();
        JsonObject payload = MceewCharacterizationSupport.fixture("jma_eew");
        payload.addProperty("AnnouncedTime", "invalid");
        harness.route(payload.toString());
        assertTrue(harness.console.isEmpty());
    }

    @Test
    void stalePayloadFromEveryRealtimeSourceIsIgnored() {
        Map<String, String> timeFieldByFixture = Map.of(
                "jma_eew", "AnnouncedTime",
                "sc_eew", "ReportTime",
                "fj_eew", "ReportTime",
                "cwa_eew", "ReportTime",
                "cenc_eew", "ReportTime",
                "cq_eew", "ReportTime");
        for (Map.Entry<String, String> entry : timeFieldByFixture.entrySet()) {
            MceewCharacterizationSupport.Harness harness =
                    MceewCharacterizationSupport.harness();
            JsonObject payload = MceewCharacterizationSupport.fixture(entry.getKey());
            payload.addProperty(entry.getValue(), entry.getKey().equals("jma_eew")
                    ? "2000/01/01 00:00:00" : "2000-01-01 00:00:00");
            harness.route(payload.toString());
            assertTrue(harness.console.isEmpty(), entry.getKey());
            assertTrue(harness.player.chat.isEmpty(), entry.getKey());
            assertTrue(harness.player.titles.isEmpty(), entry.getKey());
            assertTrue(harness.player.sounds.isEmpty(), entry.getKey());
        }
    }

    @Test
    void runtimeConfigurationUnconditionallyReplacesEveryAmpersand() {
        YamlConfiguration config = MceewCharacterizationSupport.defaultConfiguration();
        config.set("Message.Alert.broadcast", "&cTest|A&B|&&");
        MceewCharacterizationSupport.Harness harness =
                MceewCharacterizationSupport.harness(config);
        harness.routeFresh("jma_eew");

        assertEquals(List.of("§cTest|A§B|§§"), harness.console);
    }

    @Test
    void replacementCharactersInRegionReachConsoleAndPlayerLiterally() {
        YamlConfiguration config = MceewCharacterizationSupport.defaultConfiguration();
        config.set("Message.Alert.broadcast", "%region%");
        config.set("Message.Alert.title", "fixed");
        config.set("Message.Alert.subtitle", "fixed");
        MceewCharacterizationSupport.Harness harness =
                MceewCharacterizationSupport.harness(config);
        JsonObject payload = freshJma();
        payload.addProperty("Hypocenter", "A$1\\B");
        harness.route(payload.toString());

        assertEquals(List.of("A$1\\B"), harness.console);
        assertEquals(List.of("A$1\\B"), harness.player.chat);
    }

    @Test
    void earthquakeListTemplatesCoverInfoAndCencFlagPlaceholdersExactly() {
        YamlConfiguration config = MceewCharacterizationSupport.defaultConfiguration();
        config.set("Message.Jma.broadcast",
                "%origin_time%|%lat%|%lon%|%region%|%mag%|%depth%|%shindo%|%info%");
        config.set("Message.Cenc.broadcast",
                "%flag%|%origin_time%|%lat%|%lon%|%region%|%mag%|%depth%|%shindo%");
        MceewCharacterizationSupport.Harness harness =
                MceewCharacterizationSupport.harness(config);
        JsonObject jma = MceewCharacterizationSupport.fixture("jma_eqlist");
        JsonObject cenc = MceewCharacterizationSupport.fixture("cenc_eqlist");
        cenc.getAsJsonObject("No1").addProperty("type", "automatic");
        harness.route(jma.toString());
        harness.route(cenc.toString());
        jma.addProperty("md5", "11111111111111111111111111111111");
        jma.getAsJsonObject("No1").addProperty("max_lpgm", "0");
        cenc.addProperty("md5", "22222222222222222222222222222222");
        cenc.getAsJsonObject("No1").addProperty("type", "reviewed");
        harness.route(jma.toString());
        harness.route(cenc.toString());

        assertEquals("2024-01-01 16:10:08|37.6|137.2|能登半島沖|7.4|10km|§d7|"
                        + "津波警報等（大津波警報・津波警報あるいは津波注意報）を発表中",
                harness.console.get(0));
        assertEquals("正式测定|2026-08-09 12:34:56|30.1|120.2|四川测试地区|5.2|10km|§26",
                harness.console.get(1));
    }

    private static JsonObject freshJma() {
        return com.google.gson.JsonParser.parseString(
                MceewCharacterizationSupport.freshPayload("jma_eew")).getAsJsonObject();
    }
}
