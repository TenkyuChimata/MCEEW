package jp.wolfx.mceew.velocity;

import static jp.wolfx.mceew.testing.WolfxFixtures.fixture;
import static jp.wolfx.mceew.testing.WolfxFixtures.freshFixture;
import static jp.wolfx.mceew.testing.WolfxFixtures.recordedReport;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.velocitypowered.api.network.ProtocolVersion;
import com.velocitypowered.api.permission.Tristate;
import com.velocitypowered.api.scheduler.TaskStatus;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.TimeUnit;
import jp.wolfx.mceew.i18n.Language;
import jp.wolfx.mceew.VelocityMessageProcessor;
import jp.wolfx.mceew.notification.NotificationSource;
import jp.wolfx.mceew.testing.TestWebSocketSupport;
import net.kyori.adventure.bossbar.BossBar;
import net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class VelocityNotificationOrchestrationTest {
    @TempDir
    Path temporaryDirectory;

    @Test
    void forecastBarUpdatesInPlaceAndWithdrawsWhenRecipientsOrTheReportChange() throws Exception {
        RuntimeFixture fixture = runtimeFixture(true, """
                platform_config_version: 1
                global: {}
                notifications:
                  defaults: {broadcast: false, title: false, alert: false}
                  bossbar: {duration_seconds: 12, max_per_player: 2}
                targets:
                  default: {mode: all}
                  sources: {jma_alert: {mode: selected, servers: [lobby]}}
                groups: {}
                servers: {quiet: {notifications: {bossbar: false}}}
                """);
        var player = fixture.environment.addPlayer("allowed", "lobby", Set.of());
        var quiet = fixture.environment.addPlayer("disabled", "quiet", Set.of());
        var other = fixture.environment.addPlayer("other", "survival", Set.of());
        var denied = fixture.environment.addPlayer("denied", "lobby", Map.of("mceew.notify.jma.alert", Tristate.FALSE));
        var old = fixture.environment.addPlayer("legacy", "lobby", Set.of());
        old.protocolVersion(ProtocolVersion.MINECRAFT_1_8);
        var scheduler = fixture.environment.scheduler();
        fixture.runtime.start();
        String now = ZonedDateTime.now(ZoneId.of("Asia/Tokyo")).format(DateTimeFormatter.ofPattern("yyyy/MM/dd HH:mm:ss"));
        JsonObject first = recordedReport("forecast_first");
        first.addProperty("AnnouncedTime", now);
        fixture.connector.attempt(0).message(first.toString());
        scheduler.runImmediate();
        assertTrue(player.messages().isEmpty());
        assertTrue(player.titles().isEmpty());
        assertTrue(player.sounds().isEmpty());
        assertTrue(fixture.environment.consoleMessages().isEmpty());
        assertTrue(quiet.bars().isEmpty());
        assertTrue(old.bars().isEmpty());
        assertEquals(1, denied.bars().size());
        assertEquals(1, other.bars().size());
        assertEquals(1, player.bars().size());
        BossBar bar = player.bars().get(0);
        assertEquals(BossBar.Overlay.PROGRESS, bar.overlay());
        assertEquals(3f / 9f, bar.progress());
        assertEquals(BossBar.Color.BLUE, bar.color());
        assertEquals(12, scheduler.lastDelay());
        assertEquals(TimeUnit.SECONDS, scheduler.lastDelayUnit());
        var expiry = scheduler.tasks().stream().filter(t -> t.delay() == 12).findFirst().orElseThrow();

        JsonObject next = recordedReport("forecast_update");
        next.addProperty("AnnouncedTime", now);
        next.addProperty("isWarn", true);
        next.addProperty("isFinal", true);
        fixture.connector.attempt(0).message(next.toString());
        scheduler.runImmediate();
        assertEquals(TaskStatus.CANCELLED, expiry.status());
        assertTrue(other.bars().isEmpty());
        assertTrue(denied.bars().isEmpty());
        assertEquals(1, player.bars().size());
        assertSame(bar, player.bars().get(0));
        assertEquals(4f / 9f, bar.progress());
        assertEquals(BossBar.Color.GREEN, bar.color());
        String title = PlainTextComponentSerializer.plainText().serialize(bar.name());
        assertTrue(title.contains("警報") && title.contains("最終報"));

        next.addProperty("isCancel", true);
        fixture.connector.attempt(0).message(next.toString());
        scheduler.runImmediate();
        assertTrue(player.bars().isEmpty());
    }

    @Test
    void backendChangeDuringDeliveryCannotRecreateABarOnAnExcludedServer() throws Exception {
        RuntimeFixture fixture = runtimeFixture(true, """
                platform_config_version: 1
                global: {}
                targets: {default: {mode: selected, servers: [lobby]}, sources: {}}
                groups: {}
                servers: {}
                """);
        var player = fixture.environment.addPlayer("player", "lobby", Set.of());
        fixture.runtime.start();
        player.afterNextMessage(() -> {
            player.backend("survival");
            fixture.runtime.clearBossBars(player.player());
        });
        fixture.connector.attempt(0).message(freshFixture("sc_eew"));
        fixture.environment.scheduler().runImmediate();
        assertEquals(1, player.messages().size());
        assertTrue(player.bars().isEmpty());
    }

    @Test
    void changedListsCanUseOnlyBossBarsAndExpireWithoutFurtherReports() throws Exception {
        RuntimeFixture fixture = runtimeFixture(false, eqlistConfig(false, false));
        var player = fixture.environment.addPlayer("player", "lobby", Set.of());
        fixture.runtime.start();
        sendFirstUnchangedChanged(fixture, "jma_eqlist", 'c');
        sendFirstUnchangedChanged(fixture, "cenc_eqlist", 'd');
        var scheduler = fixture.environment.scheduler();
        scheduler.runImmediate();
        assertTrue(player.messages().isEmpty());
        assertTrue(fixture.environment.consoleMessages().isEmpty());
        assertEquals(2, player.bars().size());
        var plain = PlainTextComponentSerializer.plainText();
        assertTrue(plain.serialize(player.bars().get(0).name()).contains("観測"));
        assertEquals(1f, player.bars().get(0).progress());
        assertTrue(plain.serialize(player.bars().get(1).name()).contains("参考"));
        assertEquals(.5f, player.bars().get(1).progress());
        assertEquals(30, scheduler.lastDelay());
        scheduler.runAll();
        assertTrue(player.bars().isEmpty());
    }

    @Test
    void specialReportsUseTheirOwnTargetPermissionsAndBackendSoundOverride() throws Exception {
        String yaml = "platform_config_version: 1\nglobal: {sources: {enable_jp: false}}\n"
                + "minimum_intensity: {jma_eew: 7}\n"
                + "targets: {default: {mode: none}, sources: {jma_special_eq: {mode: selected, groups: [coast]}}}\n"
                + "groups: {coast: [lobby]}\nservers: {lobby: {sources: {jma_special_eq: {alert: false}}}}\n";
        RuntimeFixture fixture = runtimeFixture(true, yaml);
        var lobby = fixture.environment.addPlayer("lobby-player", "lobby", Set.of());
        var later = fixture.environment.addPlayer("later", "lobby", Set.of());
        var muted = fixture.environment.addPlayer("muted-player", "lobby", Map.of("mceew.notify.jma.special", Tristate.FALSE));
        var other = fixture.environment.addPlayer("other-player", "survival", Set.of());
        fixture.runtime.start();
        JsonObject frame = recordedReport("jma_special_eq", "jma_special_eq");
        fixture.connector.attempt(0).message(frame.toString());
        fixture.environment.scheduler().runAll();
        assertTrue(lobby.messages().isEmpty());
        JsonObject report = frame.getAsJsonArray("reports").get(0).getAsJsonObject();
        report.addProperty("product", "VYSE60");
        report.addProperty("id", "test-vyse60");
        report.addProperty("time", java.time.Instant.now().toString());
        report.remove("issuedAt");
        report.addProperty("title", "北海道・三陸沖後発地震注意情報");
        report.remove("label");
        // Revoking the session invalidates the bulletin before the next recipient.
        lobby.afterNextMessage(() -> fixture.runtime.messageProcessor().connectionChanged(false));
        fixture.connector.attempt(0).message(frame.toString());
        fixture.connector.attempt(0).message(frame.toString());
        fixture.environment.scheduler().runAll();
        assertEquals(1, lobby.messages().size());
        assertEquals(1, lobby.titles().size());
        var plain = PlainTextComponentSerializer.plainText();
        assertEquals("後発地震注意情報", plain.serialize(lobby.titles().get(0).title()));
        assertEquals("北海道・三陸沖", plain.serialize(lobby.titles().get(0).subtitle()));
        assertTrue(plain.serialize(lobby.messages().get(0)).contains("特別地震情報　発表\n北海道・三陸沖後発地震注意情報"));
        assertTrue(lobby.sounds().isEmpty());
        assertTrue(lobby.bars().isEmpty());
        assertTrue(later.messages().isEmpty());
        assertTrue(later.titles().isEmpty());
        assertTrue(muted.messages().isEmpty());
        assertTrue(other.messages().isEmpty());
        assertEquals(1, fixture.environment.consoleMessages().size());
        assertTrue(fixture.runtime.bulletinInformation(NotificationSource.JMA_SPECIAL_EQ, "").contains("定例解説"));
    }

    @Test
    void everyFreshRealtimeFixtureFlowsThroughCoreFactoryAndVelocityDelivery() throws Exception {
        RuntimeFixture fixture = runtimeFixture(true);
        Set<String> permissions = Set.of(
                "mceew.notify.all",
                NotificationSource.JMA_ALERT.getPermissionNode(),
                NotificationSource.JMA_FORECAST.getPermissionNode(),
                NotificationSource.SICHUAN_EEW.getPermissionNode(),
                NotificationSource.FUJIAN_EEW.getPermissionNode(),
                NotificationSource.CWA_EEW.getPermissionNode(),
                NotificationSource.CENC_EEW.getPermissionNode(),
                NotificationSource.CHONGQING_EEW.getPermissionNode());
        NotificationTestSupport.RecordingPlayer player = fixture.environment.addPlayer(
                "player", "lobby", permissions);
        fixture.runtime.start();

        for (String source : new String[]{
                "jma_eew", "sc_eew", "fj_eew", "cwa_eew", "cenc_eew", "cq_eew"}) {
            fixture.connector.attempt(0).message(freshFixture(source));
        }
        fixture.environment.scheduler().runAll();

        assertEquals(6, player.messages().size());
        assertEquals(6, player.titles().size());
        assertEquals(6, player.sounds().size());
        assertEquals(3, player.bars().size());
        assertEquals(6, fixture.environment.consoleMessages().size());
    }

    @Test
    void jmaAlertAndForecastSelectDistinctCoreProfilesAndPermissions() throws Exception {
        RuntimeFixture fixture = runtimeFixture(true);
        NotificationTestSupport.RecordingPlayer player = fixture.environment.addPlayer(
                "player", "lobby", Set.of(
                        "mceew.notify.all",
                        NotificationSource.JMA_ALERT.getPermissionNode(),
                        NotificationSource.JMA_FORECAST.getPermissionNode()));
        fixture.runtime.start();
        JsonObject alert = JsonParser.parseString(freshFixture("jma_eew")).getAsJsonObject();
        JsonObject forecast = JsonParser.parseString(freshFixture("jma_eew")).getAsJsonObject();
        forecast.addProperty("Title", "緊急地震速報（予報）");

        fixture.connector.attempt(0).message(alert.toString());
        fixture.connector.attempt(0).message(forecast.toString());
        fixture.environment.scheduler().runAll();

        String alertText = LegacyComponentSerializer.legacySection().serialize(player.messages().get(0));
        String forecastText = LegacyComponentSerializer.legacySection().serialize(player.messages().get(1));
        assertTrue(alertText.startsWith("§c緊急地震速報（警報）"));
        assertTrue(forecastText.startsWith("§e緊急地震速報（予報）"));
        assertTrue(player.permissionQueries().contains(NotificationSource.JMA_ALERT.getPermissionNode()));
        assertTrue(player.permissionQueries().contains(NotificationSource.JMA_FORECAST.getPermissionNode()));
    }

    @Test
    void officialJmaExamplesReachPlayersWithTheirProductSpecificDetails() throws Exception {
        RuntimeFixture fixture = runtimeFixture(true);
        NotificationTestSupport.RecordingPlayer player = fixture.environment.addPlayer("player", "lobby", Set.of());
        fixture.runtime.start();
        String now = ZonedDateTime.now(ZoneId.of("Asia/Tokyo")).format(DateTimeFormatter.ofPattern("yyyy/MM/dd HH:mm:ss"));
        for (String name : List.of("plum_warning", "forecast_update", "level_method", "cancelled")) {
            JsonObject report = recordedReport(name);
            report.addProperty("AnnouncedTime", now);
            fixture.connector.attempt(0).message(report.toString());
        }
        fixture.environment.scheduler().runAll();
        PlainTextComponentSerializer plain = PlainTextComponentSerializer.plainText();
        assertEquals(4, player.messages().size());
        String warning = plain.serialize(player.messages().get(0));
        assertTrue(warning.contains("警報対象地域 石川県能登"));
        assertFalse(warning.contains("マグニチュード"));
        assertFalse(warning.contains("深さ"));
        String forecast = plain.serialize(player.messages().get(1));
        assertTrue(forecast.contains("予報対象地域 静岡県西部"));
        assertFalse(forecast.contains("警報対象地域"));
        String level = plain.serialize(player.messages().get(2));
        assertTrue(level.contains("検知（JST）"));
        assertFalse(level.contains("発生"));
        assertFalse(level.contains("10km"));
        assertEquals("緊急地震速報（予報） 取消 第2報\n上川地方南部\n発表（JST） " + now.replace('/', '-'),
                plain.serialize(player.messages().get(3)));
        assertEquals("緊急地震速報 取消", plain.serialize(player.titles().get(3).title()));
        assertEquals("予報 上川地方南部", plain.serialize(player.titles().get(3).subtitle()));
    }

    @Test
    void staleAndDisabledRealtimeEventsDoNotScheduleDelivery() throws Exception {
        RuntimeFixture fixture = runtimeFixture(
                new boolean[]{true, false, false, false, false, false});
        NotificationTestSupport.RecordingPlayer player = fixture.environment.addPlayer(
                "player", "lobby", Set.of("mceew.notify.all",
                        NotificationSource.JMA_ALERT.getPermissionNode()));
        fixture.runtime.start();
        int bootstrapTasks = fixture.environment.scheduler().tasks().size();

        fixture.connector.attempt(0).message(fixture("jma_eew"));
        fixture.connector.attempt(0).message("{\"type\":\"sc_eew\"}");

        assertEquals(bootstrapTasks, fixture.environment.scheduler().tasks().size());
        fixture.environment.scheduler().runAll();
        assertTrue(player.messages().isEmpty());
        assertTrue(fixture.environment.consoleMessages().isEmpty());
    }

    @Test
    void eqlistNotifiesOnlyChangedAfterCacheUpdateAndExposesReadOnlyPresentation()
            throws Exception {
        RuntimeFixture fixture = runtimeFixture(false);
        NotificationTestSupport.RecordingPlayer player = fixture.environment.addPlayer(
                "player", "lobby", Set.of());
        fixture.runtime.start();

        sendFirstUnchangedChanged(fixture, "jma_eqlist", 'c');
        sendFirstUnchangedChanged(fixture, "cenc_eqlist", 'd');
        fixture.environment.scheduler().runAll();

        assertEquals(2, player.messages().size());
        assertEquals(2, fixture.environment.consoleMessages().size());
        VelocityMessageProcessor processor = fixture.runtime.messageProcessor();
        assertTrue(processor.latestJmaEarthquakeList().isPresent());
        assertTrue(processor.latestCencEarthquakeList().isPresent());
        String jma = processor.latestJmaEarthquakeList().orElseThrow()
                .render("%region% %shindo%");
        assertEquals("能登半島沖 §d7", jma);
    }

    @Test
    void explicitEqlistPermissionDenialsDoNotSuppressCacheUpdatesOrConsoleDelivery()
            throws Exception {
        RuntimeFixture fixture = runtimeFixture(false);
        NotificationTestSupport.RecordingPlayer player = fixture.environment.addPlayer(
                "player", "lobby", Map.of(
                        NotificationSource.JMA_EARTHQUAKE_LIST.getPermissionNode(),
                        Tristate.FALSE,
                        NotificationSource.CENC_EARTHQUAKE_LIST.getPermissionNode(),
                        Tristate.FALSE));
        fixture.runtime.start();

        fixture.connector.attempt(0).message(fixture("jma_eqlist"));
        fixture.connector.attempt(0).message(fixture("jma_eqlist"));
        fixture.connector.attempt(0).message(
                changedEqlist("jma_eqlist", 'e', "更新震央"));
        fixture.connector.attempt(0).message(fixture("cenc_eqlist"));
        fixture.connector.attempt(0).message(fixture("cenc_eqlist"));
        fixture.connector.attempt(0).message(
                changedEqlist("cenc_eqlist", 'f', "更新地区"));
        fixture.environment.scheduler().runAll();

        assertTrue(player.messages().isEmpty());
        assertEquals(2, fixture.environment.consoleMessages().size());
        assertTrue(player.bars().isEmpty());
        assertEquals("更新震央", fixture.runtime.messageProcessor()
                .latestJmaEarthquakeList().orElseThrow().render("%region%"));
        assertEquals("更新地区", fixture.runtime.messageProcessor()
                .latestCencEarthquakeList().orElseThrow().render("%region%"));
        assertEquals(1, fixture.connector.connectionCount());
    }

    @Test
    void runtimeShutdownPreventsAlreadyScheduledNotificationDelivery() throws Exception {
        RuntimeFixture fixture = runtimeFixture(true);
        NotificationTestSupport.RecordingPlayer player = fixture.environment.addPlayer(
                "player", "lobby", Set.of(
                        "mceew.notify.all", NotificationSource.SICHUAN_EEW.getPermissionNode()));
        fixture.runtime.start();
        fixture.connector.attempt(0).message(freshFixture("sc_eew"));

        fixture.runtime.close();
        fixture.environment.scheduler().runAll();

        assertTrue(player.messages().isEmpty());
        assertTrue(fixture.environment.consoleMessages().isEmpty());
    }

    @Test
    void disabledEqlistBroadcastsStillPublishChangedCachesBeforeDecision() throws Exception {
        RuntimeFixture fixture = runtimeFixture(false, eqlistConfig(false, false));
        NotificationTestSupport.RecordingPlayer player = fixture.environment.addPlayer(
                "player", "lobby", Set.of(
                        "mceew.notify.all",
                        NotificationSource.JMA_EARTHQUAKE_LIST.getPermissionNode(),
                        NotificationSource.CENC_EARTHQUAKE_LIST.getPermissionNode()));
        fixture.runtime.start();

        fixture.connector.attempt(0).message(fixture("jma_eqlist"));
        fixture.connector.attempt(0).message(fixture("jma_eqlist"));
        fixture.connector.attempt(0).message(
                changedEqlist("jma_eqlist", 'e', "更新震央"));
        fixture.connector.attempt(0).message(fixture("cenc_eqlist"));
        fixture.connector.attempt(0).message(fixture("cenc_eqlist"));
        fixture.connector.attempt(0).message(
                changedEqlist("cenc_eqlist", 'f', "更新地区"));
        fixture.environment.scheduler().runAll();

        assertTrue(player.messages().isEmpty());
        assertTrue(fixture.environment.consoleMessages().isEmpty());
        assertEquals("更新震央", fixture.runtime.messageProcessor()
                .latestJmaEarthquakeList().orElseThrow().render("%region%"));
        assertEquals("更新地区", fixture.runtime.messageProcessor()
                .latestCencEarthquakeList().orElseThrow().render("%region%"));
        assertEquals(1, fixture.connector.connectionCount());
    }

    @Test
    void jmaAndCencEqlistBroadcastSwitchesAreIndependent() throws Exception {
        assertIndependentEqlistSwitches(false, true, "中国地震台网");
        assertIndependentEqlistSwitches(true, false, "地震情報");
    }

    @Test
    void realtimeGatesAndEqlistBroadcastSwitchesRemainIndependent() throws Exception {
        RuntimeFixture gatedRealtime = runtimeFixture(
                new boolean[]{false, true, true, true, false, true},
                eqlistConfig(true, true));
        NotificationTestSupport.RecordingPlayer listPlayer = gatedRealtime.environment.addPlayer(
                "list-player", "lobby", Set.of(
                        "mceew.notify.all",
                        NotificationSource.JMA_EARTHQUAKE_LIST.getPermissionNode(),
                        NotificationSource.CENC_EARTHQUAKE_LIST.getPermissionNode()));
        gatedRealtime.runtime.start();

        assertEquals(VelocityMessageProcessor.Outcome.DISABLED_REALTIME,
                gatedRealtime.runtime.processApplicationMessage(
                        "{\"type\":\"jma_eew\"}").outcome());
        assertEquals(VelocityMessageProcessor.Outcome.DISABLED_REALTIME,
                gatedRealtime.runtime.processApplicationMessage(
                        "{\"type\":\"cenc_eew\"}").outcome());
        sendFirstUnchangedChanged(gatedRealtime, "jma_eqlist", 'e');
        sendFirstUnchangedChanged(gatedRealtime, "cenc_eqlist", 'f');
        gatedRealtime.environment.scheduler().runAll();
        assertEquals(2, listPlayer.messages().size());
        assertEquals(2, gatedRealtime.environment.consoleMessages().size());

        RuntimeFixture disabledLists = runtimeFixture(true, eqlistConfig(false, false));
        NotificationTestSupport.RecordingPlayer realtimePlayer = disabledLists.environment.addPlayer(
                "realtime-player", "lobby", Set.of(
                        "mceew.notify.all",
                        NotificationSource.JMA_ALERT.getPermissionNode(),
                        NotificationSource.CENC_EEW.getPermissionNode(),
                        NotificationSource.JMA_EARTHQUAKE_LIST.getPermissionNode(),
                        NotificationSource.CENC_EARTHQUAKE_LIST.getPermissionNode()));
        disabledLists.runtime.start();

        assertEquals(VelocityMessageProcessor.Outcome.FRESH_REALTIME,
                disabledLists.runtime.processApplicationMessage(
                        freshFixture("jma_eew")).outcome());
        assertEquals(VelocityMessageProcessor.Outcome.FRESH_REALTIME,
                disabledLists.runtime.processApplicationMessage(
                        freshFixture("cenc_eew")).outcome());
        sendFirstUnchangedChanged(disabledLists, "jma_eqlist", 'c');
        sendFirstUnchangedChanged(disabledLists, "cenc_eqlist", 'd');
        disabledLists.environment.scheduler().runAll();
        assertEquals(2, realtimePlayer.messages().size());
        assertEquals(2, disabledLists.environment.consoleMessages().size());
        assertTrue(disabledLists.runtime.messageProcessor()
                .latestJmaEarthquakeList().isPresent());
        assertTrue(disabledLists.runtime.messageProcessor()
                .latestCencEarthquakeList().isPresent());
        assertEquals(1, gatedRealtime.connector.connectionCount());
        assertEquals(1, disabledLists.connector.connectionCount());
    }

    private void assertIndependentEqlistSwitches(
            boolean jmaBroadcast,
            boolean cencBroadcast,
            String expectedMessageFragment
    ) throws Exception {
        RuntimeFixture fixture = runtimeFixture(
                false, eqlistConfig(jmaBroadcast, cencBroadcast));
        NotificationTestSupport.RecordingPlayer player = fixture.environment.addPlayer(
                "player-" + jmaBroadcast, "lobby", Set.of(
                        "mceew.notify.all",
                        NotificationSource.JMA_EARTHQUAKE_LIST.getPermissionNode(),
                        NotificationSource.CENC_EARTHQUAKE_LIST.getPermissionNode()));
        fixture.runtime.start();

        sendFirstUnchangedChanged(fixture, "jma_eqlist", jmaBroadcast ? 'c' : 'd');
        sendFirstUnchangedChanged(fixture, "cenc_eqlist", cencBroadcast ? 'e' : 'f');
        fixture.environment.scheduler().runAll();

        assertEquals(1, player.messages().size());
        assertTrue(LegacyComponentSerializer.legacySection()
                .serialize(player.messages().get(0)).contains(expectedMessageFragment));
        assertEquals(1, fixture.environment.consoleMessages().size());
        assertTrue(fixture.runtime.messageProcessor().latestJmaEarthquakeList().isPresent());
        assertTrue(fixture.runtime.messageProcessor().latestCencEarthquakeList().isPresent());
        assertEquals(1, fixture.connector.connectionCount());
    }

    private RuntimeFixture runtimeFixture(boolean sourcesEnabled) throws Exception {
        return runtimeFixture(new boolean[]{
                sourcesEnabled, sourcesEnabled, sourcesEnabled,
                sourcesEnabled, sourcesEnabled, sourcesEnabled}, null);
    }

    private RuntimeFixture runtimeFixture(boolean[] sources) throws Exception {
        return runtimeFixture(sources, null);
    }

    private RuntimeFixture runtimeFixture(boolean sourcesEnabled, String configContent)
            throws Exception {
        return runtimeFixture(new boolean[]{
                sourcesEnabled, sourcesEnabled, sourcesEnabled,
                sourcesEnabled, sourcesEnabled, sourcesEnabled}, configContent);
    }

    private RuntimeFixture runtimeFixture(boolean[] sources, String configContent) throws Exception {
        Path data = temporaryDirectory.resolve("mceew");
        if (configContent != null) {
            Files.createDirectories(data);
            Files.writeString(data.resolve("config.yml"), configContent, StandardCharsets.UTF_8);
        }
        VelocityConfigSnapshot loaded = new VelocityConfigLoader(data).load();
        VelocityConfigSnapshot config = new VelocityConfigSnapshot(
                1, Language.EN, true,
                sources[0], sources[1], sources[2],
                sources[3], sources[4], sources[5],
                loaded.tsunamiEnabled(), loaded.specialEnabled(), loaded.notificationConfig(), loaded.minimumIntensity());
        NotificationTestSupport.Environment environment = new NotificationTestSupport.Environment();
        TestVelocityApi.CapturingLogger logger = TestVelocityApi.logger();
        VelocityDelayScheduler scheduler = new VelocityDelayScheduler(environment.proxy(), this);
        VelocityNotificationDispatcher dispatcher = new VelocityNotificationDispatcher(
                environment.proxy(), logger.proxy(), scheduler, config.notificationConfig());
        VelocityNotificationOrchestrator orchestrator = new VelocityNotificationOrchestrator(
                config.notificationConfig(), dispatcher);
        TestWebSocketSupport.RecordingConnector connector =
                new TestWebSocketSupport.RecordingConnector(true);
        VelocityMceewRuntime runtime = new VelocityMceewRuntime(
                config, scheduler, connector, logger.proxy(), orchestrator);
        return new RuntimeFixture(environment, connector, runtime);
    }

    private static void sendFirstUnchangedChanged(
            RuntimeFixture fixture,
            String name,
            char changedMd5Character
    ) {
        String initial = fixture(name);
        JsonObject changed = JsonParser.parseString(initial).getAsJsonObject();
        changed.addProperty("md5", String.valueOf(changedMd5Character).repeat(32));
        changed.getAsJsonObject("No1").addProperty("magnitude", "5.5");
        fixture.connector.attempt(0).message(initial);
        fixture.connector.attempt(0).message(initial);
        fixture.connector.attempt(0).message(changed.toString());
    }

    private static String changedEqlist(String name, char md5Character, String region) {
        JsonObject changed = JsonParser.parseString(fixture(name)).getAsJsonObject();
        changed.addProperty("md5", String.valueOf(md5Character).repeat(32));
        changed.getAsJsonObject("No1").addProperty("location", region);
        return changed.toString();
    }

    private static String eqlistConfig(boolean jmaBroadcast, boolean cencBroadcast) {
        return "platform_config_version: 1\n"
                + "global: {}\n"
                + "notifications:\n"
                + "  sources:\n"
                + "    jma_eqlist:\n"
                + "      broadcast: " + jmaBroadcast + "\n"
                + "    cenc_eqlist:\n"
                + "      broadcast: " + cencBroadcast + "\n"
                + "targets:\n"
                + "  default:\n"
                + "    mode: all\n"
                + "  sources: {}\n"
                + "groups: {}\n"
                + "servers: {}\n";
    }

    private static final class RuntimeFixture {
        private final NotificationTestSupport.Environment environment;
        private final TestWebSocketSupport.RecordingConnector connector;
        private final VelocityMceewRuntime runtime;

        private RuntimeFixture(
                NotificationTestSupport.Environment environment,
                TestWebSocketSupport.RecordingConnector connector,
                VelocityMceewRuntime runtime
        ) {
            this.environment = environment;
            this.connector = connector;
            this.runtime = runtime;
        }
    }
}
