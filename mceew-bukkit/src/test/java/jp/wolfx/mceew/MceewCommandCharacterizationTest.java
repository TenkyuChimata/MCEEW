package jp.wolfx.mceew;

import com.google.gson.JsonObject;
import jp.wolfx.mceew.i18n.Language;
import org.bukkit.command.CommandSender;
import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.StandardOpenOption;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import java.util.logging.Logger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

class MceewCommandCharacterizationTest {
    @TempDir
    Path temporaryDirectory;

    @Test
    void specialTestCommandMarksBothCompactScreenLinesAndKeepsTheFullChatHeadline() {
        MceewCharacterizationSupport.Harness harness = englishHarness();
        CommandSender admin = MceewCharacterizationSupport.sender(true, new ArrayList<>());
        assertTrue(command(harness, admin, "test", "special"));
        assertEquals("§b【テスト】§r§6臨時情報", harness.player.titles.get(0).title);
        assertEquals("§b【テスト】§r§f南海トラフ　巨大地震注意", harness.player.titles.get(0).subtitle);
        assertTrue(harness.player.chat.get(0).contains("特別地震情報　発表\n§6南海トラフ地震臨時情報（巨大地震注意）"));
        assertTrue(harness.player.chat.get(0).contains("2024-08-08 19:15:00 JST"));
    }

    @Test
    void testCommandsFormatIssueAndOriginTimesWithoutChangingTheRawReportTime() {
        var config = MceewCharacterizationSupport.defaultConfiguration();
        config.set("time_format", "HH:mm:ss");
        for (String source : List.of("Alert", "Fjea", "Cwa")) {
            config.set("Message." + source + ".broadcast", "%issued_time%|%origin_time%|%report_time%");
        }
        var harness = MceewCharacterizationSupport.harness(config);
        CommandSender sender = MceewCharacterizationSupport.sender(true, new ArrayList<>());
        for (String key : List.of("alert", "fj", "cwa")) command(harness, sender, "test", key);
        assertTrue(harness.player.chat.get(0).endsWith("16:14:18|16:10:08|2024/01/01 16:14:18"));
        assertTrue(harness.player.chat.get(2).endsWith("13:27:40|13:26:28|2024-02-29 13:27:40"));
        assertTrue(harness.player.chat.get(4).endsWith("07:58:27|07:58:10|2024-04-03 07:58:27"));
    }

    @Test
    void eachEewExampleMarksBothScreenLinesAndKeepsTheSourceInChat() {
        for (String key : List.of("alert", "forecast", "sc", "fj", "cwa", "cenc", "cq")) {
            var harness = englishHarness();
            command(harness, MceewCharacterizationSupport.sender(true, new ArrayList<>()), "test", key);
            String marker = key.equals("cwa") ? "【測試】" : List.of("alert", "forecast").contains(key) ? "【テスト】" : "【测试】";
            assertTrue(harness.player.chat.get(0).contains(marker), key);
            assertTrue(harness.player.titles.get(0).title.startsWith("§b" + marker + "§r"), key);
            assertTrue(harness.player.titles.get(0).subtitle.startsWith("§b" + marker + "§r"), key);
        }
    }

    @Test
    void jmaBulletinsUseIndependentGatesAndRetainReadOnlyHistoryAcrossReload() {
        MceewCharacterizationSupport.Harness harness = englishHarness();
        harness.configuration.set("minimum_intensity.jma_eew", "7");
        harness.configuration.set("enable_jp", false);
        harness.configuration.set("Action.Tsunami.alert", false);
        harness.reloadRuntimeConfiguration();
        JsonObject warning = jp.wolfx.mceew.testing.WolfxFixtures.recordedReport("jma_tsunami/warning", "jma_tsunami");
        warning.addProperty("validUntil", java.time.Instant.now().plusSeconds(120).toString());
        harness.route(warning.toString());
        assertTrue(harness.player.chat.get(0).contains("津波警報　発表中"));
        assertTrue(harness.player.chat.get(0).contains("予想される高さ"));
        assertEquals(1, harness.player.titles.size());
        assertTrue(harness.player.sounds.isEmpty());
        harness.clearOutput();
        List<String> replies = new ArrayList<>();
        CommandSender reader = MceewCharacterizationSupport.sender(false, replies);
        CommandSender admin = MceewCharacterizationSupport.sender(true, replies);
        harness.route(jp.wolfx.mceew.testing.WolfxFixtures.recordedReport("jma_special_eq", "jma_special_eq").toString());
        assertTrue(command(harness, reader, "info", "special", "VYSE52"));
        assertTrue(replies.get(0).contains("定例解説"));
        assertTrue(harness.player.chat.isEmpty());
        assertFalse(command(harness, reader, "test", "special"));
        harness.configuration.set("enable_jma_tsunami", false);
        harness.configuration.set("Message.SpecialEarthquake.subtitle", "%product% %label%");
        assertTrue(command(harness, admin, "reload"));
        warning.getAsJsonObject("report").addProperty("status", "corrected");
        harness.route(warning.toString());
        assertTrue(harness.console.isEmpty());
        assertTrue(command(harness, reader, "info", "tsunami"));
        assertTrue(replies.get(replies.size() - 1).contains("津波警報"));
        harness.player.permissions.put("mceew.notify.jma.special", false);
        assertTrue(command(harness, admin, "test", "special"));
        assertTrue(harness.player.chat.isEmpty());
        harness.player.permissions.put("mceew.notify.jma.special", true);
        assertTrue(command(harness, admin, "test", "special"));
        assertTrue(harness.player.chat.get(0).contains("【テスト】"));
        assertTrue(harness.player.titles.get(0).subtitle.contains("VYSE50 巨大地震注意"));
        assertEquals(1, harness.player.sounds.size());
        assertTrue(command(harness, reader, "info", "special"));
        assertFalse(replies.get(replies.size() - 1).contains("巨大地震注意"));
    }

    private static MceewCharacterizationSupport.Harness englishHarness() {
        YamlConfiguration configuration = MceewCharacterizationSupport.defaultConfiguration();
        configuration.set("language", "en");
        return MceewCharacterizationSupport.harness(configuration);
    }

    @Test
    void languageReloadChangesHelpQueriesAndTestWarningButKeepsTemplatesAndSourceMarkers() {
        var harness = englishHarness();
        List<String> replies = new ArrayList<>();
        CommandSender admin = MceewCharacterizationSupport.sender(true, replies);
        harness.configuration.set("Message.Alert.broadcast", "CUSTOM %region%");
        for (Language language : Language.values()) {
            harness.configuration.set("language", language.tag());
            replies.clear();
            harness.clearOutput();
            assertTrue(command(harness, admin, "reload"));
            assertEquals(List.of(language.text("reload.success")), replies);
            assertTrue(command(harness, admin));
            assertTrue(replies.contains("§a[MCEEW] §3/eew§a - " + language.text("help.root")));
            assertTrue(command(harness, admin, "info", "jma"));
            assertTrue(replies.contains(language.text("info.empty")));
            assertTrue(command(harness, admin, "info", "special"));
            assertTrue(replies.contains(language.text("special.empty")));
            assertTrue(command(harness, admin, "test", "alert"));
            assertEquals(List.of("§b【テスト】§rCUSTOM 能登半島沖", language.text("test.warning")),
                    harness.player.chat);
        }
    }

    @Test
    void rootInfoAndUnknownCommandsPreserveReturnValuesAndExactReplies() {
        MceewCharacterizationSupport.Harness harness = englishHarness();
        List<String> messages = new ArrayList<>();
        CommandSender sender = MceewCharacterizationSupport.sender(true, messages);

        assertTrue(command(harness, sender));
        assertEquals(List.of(
                "§a[MCEEW] Plugin version: v" + MceewCharacterizationSupport.projectVersion(),
                "§a[MCEEW] §3/eew§a - Show available commands",
                "§a[MCEEW] §3/eew test§a - Send a test EEW alert",
                "§a[MCEEW] §3/eew info§a - Display latest earthquake information",
                "§a[MCEEW] §3/eew reload§a - Reload plugin configuration"), messages);

        messages.clear();
        assertTrue(command(harness, sender, "info"));
        assertEquals(List.of(
                "§a[MCEEW] §3/eew info jma§a - Show Japan JMA earthquake information.",
                "§a[MCEEW] §3/eew info cenc§a - Show China CENC earthquake information.",
                "§a[MCEEW] §3/eew info tsunami|special§a - Show tsunami status or special reports (special [product])."),
                messages);

        messages.clear();
        assertFalse(command(harness, sender, "info", "unknown"));
        assertTrue(messages.isEmpty());
        assertFalse(command(harness, sender, "unknown"));
        assertTrue(messages.isEmpty());
    }

    @Test
    void infoCommandsReturnUnavailableThenLatestCachedValues() {
        MceewCharacterizationSupport.Harness harness = englishHarness();
        List<String> messages = new ArrayList<>();
        CommandSender sender = MceewCharacterizationSupport.sender(false, messages);

        assertTrue(command(harness, sender, "info", "jma"));
        assertTrue(command(harness, sender, "info", "cenc"));
        assertEquals(List.of(
                "[MCEEW] Earthquake information is not available yet.",
                "[MCEEW] Earthquake information is not available yet."), messages);

        harness.route(MceewCharacterizationSupport.fixture("jma_eqlist").toString());
        harness.route(MceewCharacterizationSupport.fixture("cenc_eqlist").toString());
        messages.clear();
        assertTrue(command(harness, sender, "info", "jma"));
        assertTrue(command(harness, sender, "info", "cenc"));

        assertEquals(2, messages.size());
        assertTrue(messages.get(0).startsWith("§b気象庁 地震情報\n"));
        assertTrue(messages.get(0).contains("能登半島沖"));
        assertTrue(messages.get(0).contains("津波警報等"));
        assertTrue(messages.get(1).startsWith("§b中国地震台网 地震速报（正式测定）\n"));
        assertTrue(messages.get(1).contains("四川测试地区"));
    }

    @Test
    void minimumIntensitySilencesAutomaticDeliveryWhileInfoAndTestCommandsStillWork() {
        YamlConfiguration config = MceewCharacterizationSupport.defaultConfiguration();
        config.set("minimum_intensity.sc_eew", 6);
        config.set("minimum_intensity.cenc_eqlist", 9);
        config.set("Message.Cenc.broadcast", "CUSTOM %region%");
        MceewCharacterizationSupport.Harness harness = MceewCharacterizationSupport.harness(config);
        harness.routeFresh("sc_eew");
        JsonObject list = MceewCharacterizationSupport.fixture("cenc_eqlist");
        harness.route(list.toString());
        list.addProperty("md5", "c".repeat(32));
        list.getAsJsonObject("No1").addProperty("location", "updated");
        harness.route(list.toString());
        assertTrue(harness.console.isEmpty());
        assertTrue(harness.player.chat.isEmpty());
        assertTrue(harness.player.titles.isEmpty());
        assertTrue(harness.player.sounds.isEmpty());

        List<String> replies = new ArrayList<>();
        CommandSender operator = MceewCharacterizationSupport.sender(true, replies);
        assertTrue(command(harness, operator, "info", "cenc"));
        assertEquals(List.of("CUSTOM updated"), replies);
        assertTrue(command(harness, operator, "test", "sc"));
        assertEquals(2, harness.player.chat.size());
        assertEquals(1, harness.player.titles.size());
        assertEquals(1, harness.player.sounds.size());
    }

    @Test
    void testSubcommandsDispatchEveryCurrentSourceAndAppendFixedWarning() {
        Map<String, String> permissionByCommand = new LinkedHashMap<>();
        permissionByCommand.put("alert", "mceew.notify.jma.alert");
        permissionByCommand.put("forecast", "mceew.notify.jma.forecast");
        permissionByCommand.put("sc", "mceew.notify.sc");
        permissionByCommand.put("fj", "mceew.notify.fj");
        permissionByCommand.put("cwa", "mceew.notify.cwa");
        permissionByCommand.put("cenc", "mceew.notify.cenc.eew");
        permissionByCommand.put("cq", "mceew.notify.cq");

        for (Map.Entry<String, String> entry : permissionByCommand.entrySet()) {
            MceewCharacterizationSupport.Harness harness =
                    englishHarness();
            List<String> replies = new ArrayList<>();
            CommandSender operator = MceewCharacterizationSupport.sender(true, replies);

            assertTrue(command(harness, operator, "test", entry.getKey()), entry.getKey());
            assertTrue(replies.isEmpty(), entry.getKey());
            assertEquals(2, harness.console.size(), entry.getKey());
            assertEquals(2, harness.player.chat.size(), entry.getKey());
            assertEquals("§eWarning: This is an Earthquake Early Warning test.",
                    harness.console.get(1), entry.getKey());
            assertEquals("§eWarning: This is an Earthquake Early Warning test.",
                    harness.player.chat.get(1), entry.getKey());
            String marker = entry.getKey().equals("cwa") ? "【測試】"
                    : entry.getKey().equals("alert") || entry.getKey().equals("forecast") ? "【テスト】" : "【测试】";
            assertTrue(harness.player.chat.get(0).contains(marker), entry.getKey());
            assertTrue(harness.player.titles.get(0).title.contains(marker), entry.getKey());
            assertTrue(harness.player.titles.get(0).subtitle.contains(marker), entry.getKey());
            assertEquals(1, harness.player.titles.size(), entry.getKey());
            assertEquals(1, harness.player.sounds.size(), entry.getKey());
            assertTrue(harness.player.queriedPermissions.contains(entry.getValue()),
                    entry.getKey());
        }
    }

    @Test
    void testHelpUnknownAndOperatorGatePreserveCurrentBehavior() {
        MceewCharacterizationSupport.Harness harness = englishHarness();
        List<String> messages = new ArrayList<>();
        CommandSender operator = MceewCharacterizationSupport.sender(true, messages);
        assertTrue(command(harness, operator, "test"));
        assertEquals(List.of(
                "§a[MCEEW] §3/eew test forecast§a - Send JMA forecast EEW test.",
                "§a[MCEEW] §3/eew test alert§a - Send JMA alert EEW test.",
                "§a[MCEEW] §3/eew test sc§a - Send Sichuan EEW test.",
                "§a[MCEEW] §3/eew test fj§a - Send Fujian EEW test.",
                "§a[MCEEW] §3/eew test cwa§a - Send Taiwan CWA EEW test.",
                "§a[MCEEW] §3/eew test cenc§a - Send China CENC EEW test.",
                "§a[MCEEW] §3/eew test cq§a - Send Chongqing EEW test.",
                "§a[MCEEW] §3/eew test tsunami|special§a - Send a JMA bulletin test."), messages);

        messages.clear();
        assertFalse(command(harness, operator, "test", "unknown"));
        assertTrue(messages.isEmpty());

        CommandSender nonOperator = MceewCharacterizationSupport.sender(false, messages);
        assertFalse(command(harness, nonOperator, "test", "alert"));
        assertFalse(command(harness, nonOperator, "reload"));
        assertTrue(messages.isEmpty());
        assertTrue(harness.console.isEmpty());
    }

    @Test
    void successfulReloadPreparesThenLoadsRuntimeAndRestartsWebSocketExactlyOnce()
            throws Exception {
        MceewCharacterizationSupport.Harness harness = englishHarness();
        Path dataDirectory = temporaryDirectory.resolve("success");
        Files.createDirectories(dataDirectory);
        YamlConfiguration reloaded = MceewCharacterizationSupport.defaultConfiguration();
        reloaded.set("language", "en");
        reloaded.set("enable_sc", false);
        Files.writeString(dataDirectory.resolve("config.yml"), reloaded.saveToString(),
                StandardCharsets.UTF_8);
        ConfigManager manager = configManager(dataDirectory, this::defaultConfigStream);
        List<String> reloadOrder = new ArrayList<>();
        AtomicReference<YamlConfiguration> loadedConfiguration =
                new AtomicReference<>(harness.configuration);
        BukkitConfigurationReloader reloader = new BukkitConfigurationReloader(
                () -> {
                    reloadOrder.add("prepare");
                    manager.prepareConfig();
                },
                () -> {
                    reloadOrder.add("reload");
                    loadedConfiguration.set(YamlConfiguration.loadConfiguration(
                            dataDirectory.resolve("config.yml").toFile()));
                },
                () -> {
                    reloadOrder.add("apply");
                    harness.runtime.applyConfiguration(loadedConfiguration.get());
                },
                Logger.getLogger("MceewCommandCharacterizationTest.reload.success"));
        AtomicInteger connects = new AtomicInteger();
        AtomicBoolean observedLoadedValue = new AtomicBoolean();
        BukkitMceewCommand command = new BukkitMceewCommand(
                MceewCharacterizationSupport.projectVersion(), harness.runtime, reloader, () -> {
            reloadOrder.add("restart");
            connects.incrementAndGet();
            harness.clearOutput();
            harness.routeFresh("sc_eew");
            observedLoadedValue.set(harness.console.isEmpty());
            harness.clearOutput();
        });
        List<String> messages = new ArrayList<>();

        assertTrue(command(command,
                MceewCharacterizationSupport.sender(true, messages), "reload"));

        assertEquals(List.of("§a[MCEEW] Configuration reloaded successfully."), messages);
        assertEquals(1, connects.get());
        assertTrue(observedLoadedValue.get(), "runtime config is loaded before restart connects");
        assertEquals(List.of("prepare", "reload", "apply", "restart"), reloadOrder);
        harness.routeFresh("sc_eew");
        assertTrue(harness.console.isEmpty());
    }

    @Test
    void failedPreparationKeepsRuntimeAndLoadedConfigAndSkipsRestart() throws Exception {
        MceewCharacterizationSupport.Harness harness = englishHarness();
        Path dataDirectory = temporaryDirectory.resolve("failure");
        Files.createDirectories(dataDirectory);
        YamlConfiguration onDisk = MceewCharacterizationSupport.defaultConfiguration();
        onDisk.set("enable_sc", false);
        Files.writeString(dataDirectory.resolve("config.yml"), onDisk.saveToString(),
                StandardCharsets.UTF_8);
        ConfigManager manager = configManager(dataDirectory, () -> {
                    throw new IOException("deliberate defaults failure");
                });
        List<String> reloadOrder = new ArrayList<>();
        AtomicReference<YamlConfiguration> loadedConfiguration =
                new AtomicReference<>(harness.configuration);
        Object originalLoadedConfig = loadedConfiguration.get();
        BukkitConfigurationReloader reloader = new BukkitConfigurationReloader(
                () -> {
                    reloadOrder.add("prepare");
                    manager.prepareConfig();
                },
                () -> {
                    reloadOrder.add("reload");
                    loadedConfiguration.set(YamlConfiguration.loadConfiguration(
                            dataDirectory.resolve("config.yml").toFile()));
                },
                () -> {
                    reloadOrder.add("apply");
                    harness.runtime.applyConfiguration(loadedConfiguration.get());
                },
                Logger.getLogger("MceewCommandCharacterizationTest.reload.failure"));
        AtomicInteger connects = new AtomicInteger();
        BukkitMceewCommand command = new BukkitMceewCommand(
                MceewCharacterizationSupport.projectVersion(), harness.runtime, reloader, () -> {
            reloadOrder.add("restart");
            connects.incrementAndGet();
        });
        List<String> messages = new ArrayList<>();

        assertTrue(command(command,
                MceewCharacterizationSupport.sender(true, messages), "reload"));

        assertEquals(List.of(
                "§c[MCEEW] Configuration reload failed. Check the server log for details."),
                messages);
        harness.routeFresh("sc_eew");
        assertFalse(harness.console.isEmpty());
        assertSame(originalLoadedConfig,
                loadedConfiguration.get(),
                "reloadConfig was not called");
        assertEquals(0, connects.get());
        assertEquals(List.of("prepare"), reloadOrder);
    }

    private static boolean command(
            MceewCharacterizationSupport.Harness harness,
            CommandSender sender, String... arguments) {
        return command(harness.command, sender, arguments);
    }

    private static boolean command(
            BukkitMceewCommand command,
            CommandSender sender, String... arguments) {
        return command.execute(sender, arguments);
    }

    private InputStream defaultConfigStream() throws IOException {
        InputStream input = getClass().getClassLoader().getResourceAsStream("config.yml");
        if (input == null) {
            throw new IOException("test config.yml missing");
        }
        return input;
    }

    private static ConfigManager configManager(
            Path dataDirectory, ConfigManager.DefaultsProvider defaults) {
        Logger logger = Logger.getLogger(
                "MceewCommandCharacterizationTest." + System.nanoTime());
        logger.setUseParentHandlers(false);
        return new ConfigManager(dataDirectory, defaults, logger, new TestFileAccess());
    }

    private static final class TestFileAccess implements ConfigManager.FileAccess {
        @Override
        public boolean exists(Path path) {
            return Files.exists(path);
        }

        @Override
        public void createDirectories(Path directory) throws IOException {
            Files.createDirectories(directory);
        }

        @Override
        public byte[] read(Path path) throws IOException {
            return Files.readAllBytes(path);
        }

        @Override
        public void writeAndSync(Path path, byte[] contents) throws IOException {
            Files.write(path, contents, StandardOpenOption.CREATE,
                    StandardOpenOption.TRUNCATE_EXISTING, StandardOpenOption.WRITE);
        }

        @Override
        public void copy(Path source, Path target) throws IOException {
            Files.copy(source, target, StandardCopyOption.REPLACE_EXISTING);
        }

        @Override
        public void replace(Path source, Path target) throws IOException {
            Files.move(source, target, StandardCopyOption.REPLACE_EXISTING);
        }

        @Override
        public void deleteIfExists(Path path) throws IOException {
            Files.deleteIfExists(path);
        }
    }
}
