package jp.wolfx.mceew.bungeecord;

import static jp.wolfx.mceew.testing.WolfxFixtures.fixture;
import static jp.wolfx.mceew.testing.WolfxFixtures.freshFixture;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.util.List;
import java.util.Set;
import jp.wolfx.mceew.i18n.Language;
import jp.wolfx.mceew.BungeeMessageProcessor;
import jp.wolfx.mceew.notification.NotificationSource;
import jp.wolfx.mceew.testing.TestWebSocketSupport;
import org.junit.jupiter.api.Test;

class BungeeNotificationOrchestrationTest {
    @Test
    void tsunamiUsesSelectedGroupServerChannelOverridesAndBungeeSuppression() {
        NotificationSource source = NotificationSource.JMA_TSUNAMI;
        RuntimeFixture fixture = runtimeFixture(BungeeNotificationTestSupport.config()
                .group("coast", "lobby")
                .sourceTarget(source, BungeeConfigSnapshot.TargetMode.SELECTED, Set.of(), Set.of("coast"))
                .server("lobby", true, true, source, false, true).build());
        var lobby = fixture.platform.addPlayer("lobby-player", "lobby");
        var denied = fixture.platform.addPlayer("muted-player", "lobby");
        var other = fixture.platform.addPlayer("other-player", "survival");
        denied.permission("mceew.suppress.jma.tsunami", true);
        fixture.runtime.start();
        JsonObject warning = jp.wolfx.mceew.testing.WolfxFixtures.recordedReport("jma_tsunami/advisory", "jma_tsunami");
        warning.addProperty("validUntil", java.time.Instant.now().plusSeconds(120).toString());
        fixture.connector.attempt(0).message(warning.toString());
        fixture.connector.attempt(0).message(warning.toString());
        runAll(fixture);
        assertTrue(lobby.chats().isEmpty());
        assertEquals(1, lobby.titles().size());
        assertTrue(denied.titles().isEmpty());
        assertTrue(other.titles().isEmpty());
        assertEquals(1, fixture.platform.consoleMessages().size());
        assertTrue(fixture.runtime.bulletinInformation(source, "").contains("津波注意報"));
        assertTrue(fixture.runtime.dispatchTest("special"));
        runAll(fixture);
        assertTrue(other.chats().get(0).contains("【テスト】"));
        assertEquals(1, other.titles().size());
        assertFalse(fixture.runtime.bulletinInformation(NotificationSource.JMA_SPECIAL_EQ, "").contains("巨大地震注意"));
    }

    @Test
    void everyFreshRealtimeFixtureFlowsThroughCoreRouterAndBungeeDelivery() {
        RuntimeFixture fixture = runtimeFixture(
                BungeeNotificationTestSupport.config().build());
        BungeeNotificationTestSupport.FakePlayer player =
                fixture.platform.addPlayer("player", "lobby");
        fixture.runtime.start();

        for (String source : List.of(
                "jma_eew", "sc_eew", "fj_eew", "cwa_eew", "cenc_eew", "cq_eew")) {
            assertEquals(BungeeMessageProcessor.Outcome.FRESH_REALTIME,
                    fixture.runtime.processApplicationMessage(freshFixture(source)).outcome(),
                    source);
        }
        runAll(fixture);

        assertEquals(6, player.chats().size());
        assertEquals(6, player.titles().size());
        assertEquals(6, fixture.platform.consoleMessages().size());
        assertEquals(1, fixture.connector.connectionCount());
    }

    @Test
    void sharedRealtimeRenderingRespectsChannelOverridesAndSuppression() {
        RuntimeFixture fixture = runtimeFixture(BungeeNotificationTestSupport.config()
                .server("chat", true, false, null, null, null)
                .server("title", false, true, null, null, null)
                .server("quiet", false, false, null, null, null)
                .build());
        var lobby = fixture.platform.addPlayer("lobby", "lobby");
        var chat = fixture.platform.addPlayer("chat", "chat");
        var title = fixture.platform.addPlayer("title", "title");
        var quiet = fixture.platform.addPlayer("quiet", "quiet");
        var muted = fixture.platform.addPlayer("muted", "lobby");
        muted.permission("mceew.suppress.jma.alert", true);
        var second = fixture.platform.addPlayer("second", "lobby");

        fixture.runtime.processApplicationMessage(freshFixture("jma_eew"));
        runAll(fixture);
        assertEquals(1, lobby.chats().size());
        assertEquals(1, lobby.titles().size());
        assertSame(lobby.chats().get(0), second.chats().get(0));
        assertEquals(lobby.chats(), chat.chats());
        assertTrue(chat.titles().isEmpty());
        assertTrue(title.chats().isEmpty());
        assertEquals(1, title.titles().size());
        assertTrue(quiet.chats().isEmpty() && quiet.titles().isEmpty());
        assertTrue(muted.chats().isEmpty() && muted.titles().isEmpty());
    }

    @Test
    void jmaAlertAndForecastUseDistinctProfilesAndSuppressionNodes() {
        RuntimeFixture fixture = runtimeFixture(
                BungeeNotificationTestSupport.config().build());
        BungeeNotificationTestSupport.FakePlayer player =
                fixture.platform.addPlayer("player", "lobby");
        fixture.runtime.start();
        JsonObject alert = JsonParser.parseString(freshFixture("jma_eew")).getAsJsonObject();
        JsonObject forecast = JsonParser.parseString(freshFixture("jma_eew")).getAsJsonObject();
        forecast.addProperty("Title", "緊急地震速報（予報）");

        fixture.runtime.processApplicationMessage(alert.toString());
        fixture.runtime.processApplicationMessage(forecast.toString());
        runAll(fixture);

        assertTrue(player.chats().get(0).contains("JMA_ALERT"));
        assertTrue(player.chats().get(1).contains("JMA_FORECAST"));
        assertTrue(player.permissionQueries().contains("mceew.suppress.jma.alert"));
        assertTrue(player.permissionQueries().contains("mceew.suppress.jma.forecast"));
    }

    @Test
    void staleAndDisabledRealtimeNeverReachNotificationDelivery() {
        BungeeConfigSnapshot disabledSichuan = BungeeNotificationTestSupport.config().build();
        disabledSichuan = new BungeeConfigSnapshot(
                1,
                Language.EN,
                true,
                new BungeeConfigSnapshot.SourceGates(true, false, true, true, true, true),
                disabledSichuan.minimumIntensity(),
                disabledSichuan.timeFormat(),
                disabledSichuan.notificationDefaults(),
                disabledSichuan.notificationSources(),
                disabledSichuan.defaultTarget(),
                disabledSichuan.sourceTargets(),
                disabledSichuan.groups(),
                disabledSichuan.servers());
        RuntimeFixture fixture = runtimeFixture(disabledSichuan);
        BungeeNotificationTestSupport.FakePlayer player =
                fixture.platform.addPlayer("player", "lobby");

        assertEquals(BungeeMessageProcessor.Outcome.STALE_REALTIME,
                fixture.runtime.processApplicationMessage(fixture("jma_eew")).outcome());
        assertEquals(BungeeMessageProcessor.Outcome.DISABLED_REALTIME,
                fixture.runtime.processApplicationMessage("{\"type\":\"sc_eew\"}").outcome());
        runAll(fixture);

        assertTrue(player.chats().isEmpty());
        assertTrue(fixture.platform.consoleMessages().isEmpty());
    }

    @Test
    void eqlistsNotifyOnlyChangedAndCacheIsNewBeforeQueuedDelivery() {
        RuntimeFixture fixture = runtimeFixture(
                BungeeNotificationTestSupport.config().build());
        BungeeNotificationTestSupport.FakePlayer player =
                fixture.platform.addPlayer("player", "lobby");

        assertEqlistTransition(fixture, "jma_eqlist", 'c', "更新震央");
        assertEqlistTransition(fixture, "cenc_eqlist", 'd', "更新地区");
        assertTrue(player.chats().isEmpty(), "delivery remains queued on the Bungee scheduler");
        assertTrue(fixture.runtime.latestJmaEarthquakeInformation().contains("更新震央"));
        assertTrue(fixture.runtime.latestCencEarthquakeInformation().contains("更新地区"));

        runAll(fixture);

        assertEquals(2, player.chats().size());
        assertTrue(player.chats().get(0).contains("更新震央"));
        assertTrue(player.chats().get(1).contains("更新地区"));
        assertEquals(2, fixture.platform.consoleMessages().size());
    }

    @Test
    void disabledEqlistBroadcastStillUpdatesCacheWithoutConsoleOrPlayerDelivery() {
        RuntimeFixture fixture = runtimeFixture(BungeeNotificationTestSupport.config()
                .sourceChannels(NotificationSource.JMA_EARTHQUAKE_LIST, false, null)
                .sourceChannels(NotificationSource.CENC_EARTHQUAKE_LIST, false, null)
                .build());
        BungeeNotificationTestSupport.FakePlayer player =
                fixture.platform.addPlayer("player", "lobby");

        assertEqlistTransition(fixture, "jma_eqlist", 'e', "更新震央");
        assertEqlistTransition(fixture, "cenc_eqlist", 'f', "更新地区");
        runAll(fixture);

        assertTrue(player.chats().isEmpty());
        assertTrue(fixture.platform.consoleMessages().isEmpty());
        assertTrue(fixture.runtime.latestJmaEarthquakeInformation().contains("更新震央"));
        assertTrue(fixture.runtime.latestCencEarthquakeInformation().contains("更新地区"));
    }

    @Test
    void eqlistSuppressionAffectsPlayersOnlyAndNeverCacheOrConsole() {
        RuntimeFixture fixture = runtimeFixture(
                BungeeNotificationTestSupport.config().build());
        BungeeNotificationTestSupport.FakePlayer player =
                fixture.platform.addPlayer("player", "lobby");
        player.permission("mceew.suppress.jma.eqlist", true);
        player.permission("mceew.suppress.cenc.eqlist", true);

        assertEqlistTransition(fixture, "jma_eqlist", 'e', "更新震央");
        assertEqlistTransition(fixture, "cenc_eqlist", 'f', "更新地区");
        runAll(fixture);

        assertTrue(player.chats().isEmpty());
        assertEquals(2, fixture.platform.consoleMessages().size());
        assertTrue(fixture.runtime.latestJmaEarthquakeInformation().contains("更新震央"));
        assertTrue(fixture.runtime.latestCencEarthquakeInformation().contains("更新地区"));
    }

    @Test
    void allSevenTestSourcesUseRealPolicyPipelineAndSeparateWarning() {
        RuntimeFixture fixture = runtimeFixture(
                BungeeNotificationTestSupport.config().build());
        BungeeNotificationTestSupport.FakePlayer player =
                fixture.platform.addPlayer("player", "lobby");
        fixture.runtime.start();

        for (String source : List.of(
                "forecast", "alert", "sc", "fj", "cwa", "cenc", "cq")) {
            assertTrue(fixture.runtime.dispatchTest(source), source);
        }
        runAll(fixture);

        assertEquals(14, player.chats().size(), "seven earthquakes plus seven warnings");
        assertEquals(7, player.titles().size());
        assertEquals(14, fixture.platform.consoleMessages().size());
        assertEquals(7, player.chats().stream()
                .filter(message -> message.contains("Earthquake Early Warning test"))
                .count());
        assertEquals(1, fixture.connector.connectionCount());
        assertFalse(fixture.runtime.messageProcessor().hasJmaCacheValue());
        assertFalse(fixture.runtime.messageProcessor().hasCencCacheValue());
    }

    @Test
    void testCommandPipelineHonorsSuppressionAndTargetNoneButWarningRemainsFeedback() {
        RuntimeFixture suppressed = runtimeFixture(
                BungeeNotificationTestSupport.config().build());
        BungeeNotificationTestSupport.FakePlayer player =
                suppressed.platform.addPlayer("player", "lobby");
        player.permission("mceew.suppress.jma.forecast", true);
        suppressed.runtime.start();

        assertTrue(suppressed.runtime.dispatchTest("forecast"));
        runAll(suppressed);
        assertEquals(1, player.chats().size());
        assertTrue(player.chats().get(0).contains("Earthquake Early Warning test"));
        assertTrue(player.titles().isEmpty());

        RuntimeFixture none = runtimeFixture(BungeeNotificationTestSupport.config()
                .defaultTarget(BungeeConfigSnapshot.TargetMode.NONE, Set.of(), Set.of())
                .build());
        BungeeNotificationTestSupport.FakePlayer untargeted =
                none.platform.addPlayer("untargeted", "lobby");
        none.runtime.start();
        assertTrue(none.runtime.dispatchTest("forecast"));
        runAll(none);
        assertEquals(1, untargeted.chats().size());
        assertTrue(untargeted.titles().isEmpty());
    }

    @Test
    void enabledReloadKeepsRuntimeManagerProcessorCacheAndConnectionButSwapsPolicy() {
        RuntimeFixture fixture = runtimeFixture(
                BungeeNotificationTestSupport.config().build(), true);
        BungeeNotificationTestSupport.FakePlayer player =
                fixture.platform.addPlayer("player", "lobby");
        fixture.runtime.start();
        fixture.runtime.processApplicationMessage(fixture("jma_eqlist"));
        Object manager = fixture.runtime.webSocketManagerIdentity();
        Object processor = fixture.runtime.messageProcessor();
        Object oldPolicy = fixture.runtime.notificationOrchestratorIdentity();
        int connections = fixture.connector.connectionCount();

        BungeeConfigSnapshot none = BungeeNotificationTestSupport.config()
                .defaultTarget(BungeeConfigSnapshot.TargetMode.NONE, Set.of(), Set.of())
                .build();
        BungeeMceewRuntime.PreparedConfiguration prepared =
                fixture.runtime.prepareConfiguration(none);
        fixture.runtime.commitConfiguration(prepared);
        Object newPolicy = fixture.runtime.notificationOrchestratorIdentity();
        fixture.runtime.dispatchTest("forecast");
        runAll(fixture);

        assertSame(manager, fixture.runtime.webSocketManagerIdentity());
        assertSame(processor, fixture.runtime.messageProcessor());
        assertNotSame(oldPolicy, newPolicy);
        assertTrue(fixture.runtime.latestJmaEarthquakeInformation().contains("能登半島沖"));
        assertEquals(connections, fixture.connector.connectionCount());
        assertEquals(1, player.chats().size(), "target-none leaves only test warning");
        assertTrue(player.titles().isEmpty());
    }

    @Test
    void runtimeCloseCancelsQueuedDeliveryAndDeliveryFailuresNeverReconnect() {
        RuntimeFixture closed = runtimeFixture(
                BungeeNotificationTestSupport.config().build());
        BungeeNotificationTestSupport.FakePlayer stale =
                closed.platform.addPlayer("stale", "lobby");
        closed.runtime.start();
        closed.runtime.processApplicationMessage(freshFixture("sc_eew"));
        closed.runtime.close();
        runAll(closed);
        assertTrue(stale.chats().isEmpty());
        assertTrue(closed.platform.consoleMessages().isEmpty());

        RuntimeFixture failing = runtimeFixture(
                BungeeNotificationTestSupport.config().build());
        BungeeNotificationTestSupport.FakePlayer broken =
                failing.platform.addPlayer("broken", "lobby");
        broken.failChat(true);
        broken.failTitle(true);
        failing.runtime.start();
        Object manager = failing.runtime.webSocketManagerIdentity();
        failing.runtime.processApplicationMessage(freshFixture("cenc_eew"));
        runAll(failing);
        assertSame(manager, failing.runtime.webSocketManagerIdentity());
        assertEquals(1, failing.connector.connectionCount());
        assertTrue(failing.runtime.isActive());
    }

    private static RuntimeFixture runtimeFixture(BungeeConfigSnapshot config) {
        return runtimeFixture(config, false);
    }

    private static RuntimeFixture runtimeFixture(
            BungeeConfigSnapshot config,
            boolean reloadablePolicy
    ) {
        BungeeNotificationTestSupport.FakePlatform platform =
                new BungeeNotificationTestSupport.FakePlatform();
        BungeeDelaySchedulerTest.FakeBackend backend =
                new BungeeDelaySchedulerTest.FakeBackend();
        BungeeDelayScheduler scheduler = new BungeeDelayScheduler(backend);
        TestWebSocketSupport.RecordingConnector connector =
                new TestWebSocketSupport.RecordingConnector(true);
        java.util.logging.Logger logger = BungeeNotificationTestSupport.logger("orchestration");
        BungeeMceewRuntime.NotificationOrchestratorFactory factory = current ->
                new BungeeNotificationOrchestrator(
                        current,
                        new BungeeNotificationDispatcher(
                                platform, scheduler, current, logger));
        BungeeMceewRuntime runtime = reloadablePolicy
                ? new BungeeMceewRuntime(config, scheduler, connector, logger, factory)
                : new BungeeMceewRuntime(
                        config, scheduler, connector, logger, factory.create(config));
        return new RuntimeFixture(platform, backend, connector, runtime);
    }

    private static void assertEqlistTransition(
            RuntimeFixture fixture,
            String name,
            char changedMd5Character,
            String region
    ) {
        String initial = fixture(name);
        JsonObject changed = JsonParser.parseString(initial).getAsJsonObject();
        changed.addProperty("md5", String.valueOf(changedMd5Character).repeat(32));
        changed.getAsJsonObject("No1").addProperty("location", region);

        assertEquals(BungeeMessageProcessor.Outcome.CACHE_FIRST_VALUE,
                fixture.runtime.processApplicationMessage(initial).outcome());
        assertEquals(BungeeMessageProcessor.Outcome.CACHE_UNCHANGED,
                fixture.runtime.processApplicationMessage(initial).outcome());
        assertEquals(BungeeMessageProcessor.Outcome.CACHE_CHANGED,
                fixture.runtime.processApplicationMessage(changed.toString()).outcome());
    }

    private static void runAll(RuntimeFixture fixture) {
        BungeeNotificationTestSupport.runAll(fixture.backend);
    }

    private static final class RuntimeFixture {
        private final BungeeNotificationTestSupport.FakePlatform platform;
        private final BungeeDelaySchedulerTest.FakeBackend backend;
        private final TestWebSocketSupport.RecordingConnector connector;
        private final BungeeMceewRuntime runtime;

        private RuntimeFixture(
                BungeeNotificationTestSupport.FakePlatform platform,
                BungeeDelaySchedulerTest.FakeBackend backend,
                TestWebSocketSupport.RecordingConnector connector,
                BungeeMceewRuntime runtime
        ) {
            this.platform = platform;
            this.backend = backend;
            this.connector = connector;
            this.runtime = runtime;
        }
    }
}
