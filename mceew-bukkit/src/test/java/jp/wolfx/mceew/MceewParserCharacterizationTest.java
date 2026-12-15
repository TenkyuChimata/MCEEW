package jp.wolfx.mceew;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class MceewParserCharacterizationTest {
    @Test
    void canonicalRealtimePayloadsProduceCurrentGoldenNotifications() {
        assertRealtimeGolden("jma_eew",
                "§c緊急地震速報（警報） 最終報 §f第46報\n§f最大予測震度 §d7\n"
                        + "§e能登半島沖\n§7マグニチュード §b7.4　§7深さ §f10km\n§7座標 §f37.6°N 137.2°E\n"
                        + "§7発生（JST） §f2024-01-01 16:10:08\n§7発表（JST） §f%s",
                "§c緊急地震速報 警報", "§f最終報 予測震度 §d7");
        assertRealtimeGolden("sc_eew",
                "§c四川地震预警 §f第1报\n§f预估最大烈度 §a5度\n"
                        + "§7震中 §e四川雅安市汉源县\n§7震级 §b3.3　§7深度 §f10km\n§7坐标 §f29.3°N 102.82°E\n"
                        + "§7发震（UTC+8） §f2024-02-28 21:23:30\n§7发布（UTC+8） §f%s",
                "§c四川地震预警 §a5度", "§e四川雅安市汉源县");
        assertRealtimeGolden("fj_eew",
                "§c福建地震预警 最终报 §f第4报\n§7震中 §e台湾嘉义县\n§7预估震级 §b4.4\n§7坐标 §f23.47°N 120.26°E\n"
                        + "§7发震（UTC+8） §f2024-02-29 13:26:28\n§7发布（UTC+8） §f%s",
                "§c福建预警 最终报", "§e台湾嘉义县 §fM4.4");
        assertRealtimeGolden("cwa_eew",
                "§c中央氣象署 地震預警 §f第2報\n§f預估最大震度 §c6弱\n"
                        + "§e花蓮縣壽豐鄉\n§7規模 §b6.8　§7深度 §f20km\n§7座標 §f23.89°N 121.56°E\n"
                        + "§7發震（UTC+8） §f2024-04-03 07:58:10\n§7發布（UTC+8） §f%s",
                "§c氣象署預警", "§e花蓮縣壽豐鄉 §f預估震度 §c6弱");
        assertRealtimeGolden("cenc_eew",
                "§c中国地震台网地震预警 §f第1报\n§f预估最大烈度 §26度\n"
                        + "§7震中 §e四川阿坝州红原县\n§7震级 §b4.4　§7深度 §f5km\n§7坐标 §f33.002°N 102.89°E\n"
                        + "§7发震（UTC+8） §f2025-09-12 05:50:58\n§7发布（UTC+8） §f%s",
                "§c台网地震预警 §26度", "§e四川阿坝州红原县");
        assertRealtimeGolden("cq_eew",
                "§c重庆地震预警 §f第1报\n§f预估最大烈度 §e7度\n"
                        + "§7震中 §e四川宜宾市高县\n§7震级 §b4.8　§7深度 §f4km\n§7坐标 §f28.517°N 104.673°E\n"
                        + "§7发震（UTC+8） §f2026-08-07 13:08:30\n§7发布（UTC+8） §f%s",
                "§c重庆地震预警 §e7度", "§e四川宜宾市高县");
    }

    @Test
    void jmaForecastProducesItsCurrentGoldenNotification() {
        JsonObject payload = freshObject("jma_eew");
        payload.addProperty("Title", "緊急地震速報（予報）");
        payload.addProperty("isFinal", false);
        assertPayloadGolden(payload.toString(),
                "§e緊急地震速報（予報） §f第46報\n§f最大予測震度 §d7\n"
                        + "§e能登半島沖\n§7マグニチュード §b7.4　§7深さ §f10km\n§7座標 §f37.6°N 137.2°E\n"
                        + "§7発生（JST） §f2024-01-01 16:10:08\n§7発表（JST） §f%s",
                "§e緊急地震速報 予報", "§f予測震度 §d7");
    }

    @Test
    void compactTemplatesExposeEveryCurrentRealtimeParserValue() {
        YamlConfiguration config = MceewCharacterizationSupport.defaultConfiguration();
        config.set("time_format", "yyyy年MM月dd日 HH時mm分ss秒");
        String jma = "%flag%|%report_time%|%origin_time%|%num%|%lat%|%lon%|%region%|%mag%|%depth%|%shindo%|%type%";
        config.set("Message.Alert.broadcast", jma);
        config.set("Message.Forecast.broadcast", jma);
        String common = "%report_time%|%origin_time%|%num%|%lat%|%lon%|%region%|%mag%|%depth%|%shindo%";
        config.set("Message.Sichuan.broadcast", common);
        config.set("Message.Cwa.broadcast", common);
        config.set("Message.CencEEW.broadcast", common);
        config.set("Message.Chongqing.broadcast", common);
        config.set("Message.Fjea.broadcast",
                "%report_time%|%origin_time%|%num%|%lat%|%lon%|%region%|%mag%|%type%");

        assertCompact(config, "jma_eew",
                "警報|%s|2024年01月01日 16時10分08秒|46|37.6|137.2|能登半島沖|7.4|10km|§d7|最終報");
        assertCompact(config, "sc_eew",
                "%s|2024年02月28日 21時23分30秒|1|29.3|102.82|四川雅安市汉源县|3.3|10km|§a5");
        assertCompact(config, "fj_eew",
                "%s|2024年02月29日 13時26分28秒|4|23.47|120.26|台湾嘉义县|4.4|最终报");
        assertCompact(config, "cwa_eew",
                "%s|2024年04月03日 07時58分10秒|2|23.89|121.56|花蓮縣壽豐鄉|6.8|20km|§c6弱");
        assertCompact(config, "cenc_eew",
                "%s|2025年09月12日 05時50分58秒|1|33.002|102.89|四川阿坝州红原县|4.4|5km|§26");
        assertCompact(config, "cq_eew",
                "%s|2026年08月07日 13時08分30秒|1|28.517|104.673|四川宜宾市高县|4.8|4km|§e7");
    }

    @Test
    void jmaForecastAlertTrainingAssumptionFinalAndCancelTypesRemainDistinct() {
        assertJmaType("緊急地震速報（予報）", false, false, false, false, "予報||");
        assertJmaType("緊急地震速報（警報）", false, false, false, false, "警報||");
        assertJmaType("緊急地震速報（予報）", true, false, false, false, "予報|訓練|");
        assertJmaType("緊急地震速報（予報）", true, false, true, false, "予報|訓練 (最終報)|");
        assertJmaType("緊急地震速報（予報）", false, true, false, false, "予報|仮定震源|");
        assertJmaType("緊急地震速報（予報）", false, true, true, false, "予報|仮定震源 (最終報)|");
        assertJmaType("緊急地震速報（警報）", true, true, true, true, "警報|訓練 (取消)|");
    }

    @Test
    void cancellationDefaultsWithdrawEstimatesFromChatTitleAndSubtitle() {
        JsonObject cancel = freshObject("jma_eew");
        cancel.addProperty("isCancel", true);
        cancel.addProperty("isTraining", true);
        cancel.addProperty("isAssumption", true);
        cancel.remove("Serial");
        assertPayloadGolden(cancel.toString(), "§7緊急地震速報（警報） 訓練 (取消)\n§e能登半島沖\n§7発表（JST） §f%s",
                "§7緊急地震速報 取消", "§f訓練 警報 能登半島沖");

        JsonObject cwa = freshObject("cwa_eew");
        cwa.addProperty("isCancel", true);
        assertPayloadGolden(cwa.toString(), "§7中央氣象署 地震預警 取消 §f第2報\n§e花蓮縣壽豐鄉\n§7發布（UTC+8） §f%s",
                "§7氣象署預警 取消", "§e花蓮縣壽豐鄉");
    }

    @Test
    void nullDepthIsDisplayedAsUnknown() {
        for (String fixture : List.of("sc_eew", "cenc_eew", "cq_eew")) {
            JsonObject payload = freshObject(fixture);
            payload.add("Depth", null);
            MceewCharacterizationSupport.Harness harness = compactDepthHarness(fixture);
            harness.route(payload.toString());
            assertEquals(List.of("不明"), harness.console, fixture);
        }

        JsonObject jma = freshObject("jma_eew");
        jma.add("Depth", null);
        MceewCharacterizationSupport.Harness harness = compactDepthHarness("jma_eew");
        harness.route(jma.toString());
        assertEquals(List.of("不明"), harness.console);
    }

    @Test
    void changedEarthquakeListsProduceCurrentGoldenInformationMessages() {
        MceewCharacterizationSupport.Harness harness = MceewCharacterizationSupport.harness();
        JsonObject jma = MceewCharacterizationSupport.fixture("jma_eqlist");
        JsonObject cenc = MceewCharacterizationSupport.fixture("cenc_eqlist");
        cenc.getAsJsonObject("No1").addProperty("type", "automatic");
        harness.route(jma.toString());
        harness.route(cenc.toString());
        jma.addProperty("md5", "11111111111111111111111111111111");
        jma.getAsJsonObject("No1").addProperty("max_lpgm", "0");
        jma.getAsJsonObject("No1").addProperty("Title", "震源・震度情報");
        cenc.getAsJsonObject("No1").addProperty("ReportTime", "2026-08-09 12:40:03");
        cenc.addProperty("md5", "22222222222222222222222222222222");
        cenc.getAsJsonObject("No1").addProperty("type", "reviewed");
        harness.route(jma.toString());
        harness.route(cenc.toString());

        assertEquals("§b気象庁 震源・震度情報\n§f最大震度（観測） §d7\n§f最大長周期地震動階級 §e0\n"
                        + "§e能登半島沖\n§7マグニチュード §b7.4　§7深さ §f10km\n§7座標 §f37.6°N 137.2°E\n"
                        + "§7時刻（JST） §f2024-01-01 16:10:08\n"
                        + "§7気象庁コメント §e津波警報等（大津波警報・津波警報あるいは津波注意報）を発表中",
                harness.console.get(0));
        assertEquals("§b中国地震台网 地震速报（正式测定）\n"
                        + "§f参考最大烈度 §26度\n§7震中 §e四川测试地区\n§7震级 §b5.2　§7深度 §f10km\n§7坐标 §f30.1°N 120.2°E\n"
                        + "§7发震（UTC+8） §f2026-08-09 12:34:56\n§7发布（UTC+8） §f2026-08-09 12:40:03",
                harness.console.get(1));
        assertEquals(harness.console, harness.player.chat);
        assertTrue(harness.player.titles.isEmpty());
        assertTrue(harness.player.sounds.isEmpty());
    }

    @Test
    void sparseListHeadsProduceOnlyAvailableLinesInInfoCommands() {
        MceewCharacterizationSupport.Harness harness = MceewCharacterizationSupport.harness();
        JsonObject jma = MceewCharacterizationSupport.fixture("jma_eqlist");
        JsonObject jmaHead = new JsonObject();
        jmaHead.addProperty("EventID", "20261209054200");
        jmaHead.addProperty("Title", "震度速報");
        jmaHead.addProperty("location", "震源 調査中");
        jmaHead.addProperty("magnitude", "-.-");
        jmaHead.addProperty("max_lpgm", "");
        jmaHead.addProperty("time", "2026/12/09 05:41");
        jma.add("No1", jmaHead);
        harness.route(jma.toString());
        assertEquals("§b気象庁 震度速報\n§e震源 調査中\n§7時刻（JST） §f2026/12/09 05:41",
                harness.runtime.earthquakeInfo(false));

        JsonObject cenc = MceewCharacterizationSupport.fixture("cenc_eqlist");
        JsonObject cencHead = new JsonObject();
        cencHead.addProperty("EventID", "e1");
        cencHead.addProperty("placeName", "四川测试地区");
        cencHead.addProperty("type", "unknown");
        cencHead.addProperty("ReportTime", "未知");
        cencHead.addProperty("intensity", "--");
        cenc.add("No1", cencHead);
        harness.route(cenc.toString());
        assertEquals("§b中国地震台网 地震速报\n§7震中 §e四川测试地区", harness.runtime.earthquakeInfo(true));
    }

    private static void assertRealtimeGolden(
            String fixture, String messagePattern, String title, String subtitle) {
        assertPayloadGolden(MceewCharacterizationSupport.freshPayload(fixture),
                messagePattern, title, subtitle);
    }

    private static void assertPayloadGolden(
            String payload, String messagePattern, String title, String subtitle) {
        MceewCharacterizationSupport.Harness harness = MceewCharacterizationSupport.harness();
        JsonObject json = JsonParser.parseString(payload).getAsJsonObject();
        String fixture = json.get("type").getAsString();
        String reportTime = json.has("AnnouncedTime")
                ? json.get("AnnouncedTime").getAsString()
                : json.get("ReportTime").getAsString();
        harness.route(payload);

        String expected = String.format(messagePattern, reportTime.replace('/', '-'));
        assertEquals(List.of(expected), harness.console, fixture);
        assertEquals(List.of(expected), harness.player.chat, fixture);
        assertEquals(1, harness.player.titles.size(), fixture);
        MceewCharacterizationSupport.RecordedTitle actualTitle = harness.player.titles.get(0);
        assertEquals(title, actualTitle.title, fixture);
        assertEquals(subtitle, actualTitle.subtitle, fixture);
        assertEquals(10, actualTitle.fadeIn, fixture);
        assertEquals(70, actualTitle.stay, fixture);
        assertEquals(20, actualTitle.fadeOut, fixture);
        assertEquals(500, actualTitle.fadeIn * 50, fixture);
        assertEquals(3500, actualTitle.stay * 50, fixture);
        assertEquals(1000, actualTitle.fadeOut * 50, fixture);
        assertEquals(1, harness.player.sounds.size(), fixture);
        MceewCharacterizationSupport.RecordedSound sound = harness.player.sounds.get(0);
        assertEquals("block.note_block.pling", sound.key, fixture);
        assertEquals(1000.0F, sound.volume, fixture);
        assertEquals(1.0F, sound.pitch, fixture);
    }

    private static void assertCompact(YamlConfiguration config, String fixture, String pattern) {
        MceewCharacterizationSupport.Harness harness =
                MceewCharacterizationSupport.harness(config);
        String payload = MceewCharacterizationSupport.freshPayload(fixture);
        JsonObject json = JsonParser.parseString(payload).getAsJsonObject();
        String report = json.has("AnnouncedTime")
                ? json.get("AnnouncedTime").getAsString()
                : json.get("ReportTime").getAsString();
        harness.route(payload);
        assertEquals(List.of(String.format(pattern, report)), harness.console, fixture);
    }

    private static void assertJmaType(
            String title, boolean training, boolean assumption, boolean last, boolean cancel,
            String expected) {
        YamlConfiguration config = MceewCharacterizationSupport.defaultConfiguration();
        config.set("Message.Alert.broadcast", "%flag%|%type%|");
        config.set("Message.Forecast.broadcast", "%flag%|%type%|");
        MceewCharacterizationSupport.Harness harness =
                MceewCharacterizationSupport.harness(config);
        JsonObject payload = freshObject("jma_eew");
        payload.addProperty("Title", title);
        payload.addProperty("isTraining", training);
        payload.addProperty("isAssumption", assumption);
        payload.addProperty("isFinal", last);
        payload.addProperty("isCancel", cancel);
        harness.route(payload.toString());
        assertEquals(List.of(expected), harness.console);
    }

    private static MceewCharacterizationSupport.Harness compactDepthHarness(String fixture) {
        YamlConfiguration config = MceewCharacterizationSupport.defaultConfiguration();
        String path;
        switch (fixture) {
            case "sc_eew": path = "Message.Sichuan.broadcast"; break;
            case "cenc_eew": path = "Message.CencEEW.broadcast"; break;
            case "cq_eew": path = "Message.Chongqing.broadcast"; break;
            default: path = "Message.Alert.broadcast";
        }
        config.set(path, "%depth%");
        return MceewCharacterizationSupport.harness(config);
    }

    private static JsonObject freshObject(String fixture) {
        return JsonParser.parseString(
                MceewCharacterizationSupport.freshPayload(fixture)).getAsJsonObject();
    }
}
