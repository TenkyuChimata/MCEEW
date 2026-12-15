package jp.wolfx.mceew;

import com.google.gson.JsonObject;
import jp.wolfx.mceew.notification.NotificationSource;
import jp.wolfx.mceew.testing.WolfxFixtures;
import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class MceewFormattingCharacterizationTest {

    @Test
    void mixedTsunamiUpdatePrioritizesLevelChangesAndDeadlineWhileTheFullCommentRemainsOnRequest() {
        var harness = MceewCharacterizationSupport.harness();
        JsonObject frame = WolfxFixtures.recordedReport("jma_tsunami/warning", "jma_tsunami");
        frame.addProperty("validUntil", Instant.now().plusSeconds(120).toString());
        frame.getAsJsonObject("report").addProperty("validUntil", Instant.now().plusSeconds(3600).toString());
        harness.route(frame.toString());
        assertTrue(harness.player.chat.get(0).contains("ただちに避難してください。"));
        frame.getAsJsonArray("areas").get(0).getAsJsonObject().addProperty("level", "advisory");
        harness.route(frame.toString());
        String chat = harness.player.chat.get(1);
        assertEquals(8, chat.lines().count());
        assertTrue(chat.contains("津波警報→津波注意報"));
        assertTrue(chat.contains("公式期限"));
        assertFalse(chat.contains("ただちに避難してください。"));
        assertTrue(harness.runtime.bulletinInformation(NotificationSource.JMA_TSUNAMI, "")
                .contains(frame.getAsJsonObject("comments").get("warning").getAsString()));
    }

    @Test
    void longOfficialAreaListAndCommentFitTheDefaultChatWhileQueriesKeepTheComment() {
        var harness = MceewCharacterizationSupport.harness();
        JsonObject warning = WolfxFixtures.recordedReport("forecast_final");
        warning.add("AnnouncedTime", freshJma().get("AnnouncedTime"));
        harness.route(warning.toString());
        String alert = harness.player.chat.get(0);
        assertTrue(alert.contains("石川県能登、富山県西部 ほか38地域"));
        assertEquals(8, alert.lines().count());

        JsonObject list = WolfxFixtures.recordedReport("jma_eqlist");
        harness.route(list.toString());
        String comment = "震源の近傍で津波発生の可能性があります。\n" + "続報をお待ちください。".repeat(30);
        list.addProperty("md5", "e".repeat(32));
        list.getAsJsonObject("No1").addProperty("info", comment);
        list.getAsJsonObject("No1").addProperty("max_lpgm", "0");
        harness.route(list.toString());
        String summary = harness.player.chat.get(1);
        assertEquals(8, summary.lines().count());
        assertTrue(summary.contains("震源の近傍で津波発生の可能性があります。"));
        assertTrue(summary.endsWith("/eew info jma"));
        assertTrue(harness.runtime.earthquakeInfo(false).endsWith(comment.trim()));
    }

    @Test
    void sparseForecastKeepsDepthSeparateAndDoesNotDisplayUnsupportedIntensityOrMissingFields() {
        var harness = MceewCharacterizationSupport.harness();
        JsonObject report = WolfxFixtures.recordedReport("forecast_update");
        report.add("AnnouncedTime", freshJma().get("AnnouncedTime"));
        for (String field : List.of("Hypocenter", "Magnitude", "Magunitude", "OriginTime", "Latitude")) {
            report.remove(field);
        }
        report.addProperty("MaxIntensity", "unexpected");
        harness.route(report.toString());
        String chat = harness.player.chat.get(0);
        assertTrue(chat.contains("静岡県西部\n§7深さ §f30km\n"));
        for (String missing : List.of("座標", "マグニチュード", "発生", "最大予測震度", "unexpected", "不明", "\n\n")) {
            assertFalse(chat.contains(missing), chat);
        }
        assertFalse(harness.player.titles.get(0).subtitle.contains("unexpected"));
    }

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
