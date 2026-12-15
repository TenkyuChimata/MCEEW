package jp.wolfx.mceew.velocity;

import static jp.wolfx.mceew.testing.WolfxFixtures.fixture;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.net.http.WebSocket;
import java.util.List;
import java.util.concurrent.TimeUnit;
import jp.wolfx.mceew.i18n.Language;
import jp.wolfx.mceew.testing.TestWebSocketSupport;
import org.junit.jupiter.api.Test;

class VelocityMceewRuntimeTest {
    @Test
    void startCreatesOneManagerConnectionAndPreservesBootstrapPacing() {
        TestVelocityApi.RecordingScheduler platform = new TestVelocityApi.RecordingScheduler();
        VelocityDelayScheduler scheduler = new VelocityDelayScheduler(
                TestVelocityApi.proxyServer(platform), this);
        TestWebSocketSupport.RecordingConnector connector =
                new TestWebSocketSupport.RecordingConnector(true);
        VelocityMceewRuntime runtime = runtime(scheduler, connector);
        Object managerIdentity = runtime.webSocketManagerIdentity();
        Object processorIdentity = runtime.messageProcessor();

        runtime.start();
        runtime.start();

        assertTrue(runtime.isActive());
        assertEquals(1, connector.connectionCount());
        assertSame(managerIdentity, runtime.webSocketManagerIdentity());
        assertSame(processorIdentity, runtime.messageProcessor());
        assertEquals(List.of("query_jmaeqlist"),
                connector.attempt(0).socket().textMessages());
        assertTrue(platform.tasks().stream().anyMatch(task ->
                task.delay() == 1200L && task.delayUnit() == TimeUnit.MILLISECONDS));

        platform.runAll();

        assertEquals(List.of("query_jmaeqlist", "query_cenceqlist"),
                connector.attempt(0).socket().textMessages());
    }

    @Test
    void reconnectRemainsInsideTheSameRuntimeAndManager() {
        TestVelocityApi.RecordingScheduler platform = new TestVelocityApi.RecordingScheduler();
        VelocityDelayScheduler scheduler = new VelocityDelayScheduler(
                TestVelocityApi.proxyServer(platform), this);
        TestWebSocketSupport.RecordingConnector connector =
                new TestWebSocketSupport.RecordingConnector(true);
        VelocityMceewRuntime runtime = runtime(scheduler, connector);
        Object managerIdentity = runtime.webSocketManagerIdentity();
        runtime.start();

        connector.attempt(0).closeFromPeer(WebSocket.NORMAL_CLOSURE, "peer restart");
        platform.runAll();

        assertEquals(2, connector.connectionCount());
        assertSame(managerIdentity, runtime.webSocketManagerIdentity());
        assertTrue(runtime.isActive());
    }

    @Test
    void shutdownCancelsReconnectAndCannotCreateAnotherConnection() {
        TestVelocityApi.RecordingScheduler platform = new TestVelocityApi.RecordingScheduler();
        VelocityDelayScheduler scheduler = new VelocityDelayScheduler(
                TestVelocityApi.proxyServer(platform), this);
        TestWebSocketSupport.RecordingConnector connector =
                new TestWebSocketSupport.RecordingConnector(true);
        VelocityMceewRuntime runtime = runtime(scheduler, connector);
        runtime.start();
        connector.attempt(0).closeFromPeer(WebSocket.NORMAL_CLOSURE, "peer restart");

        runtime.close();
        runtime.close();
        platform.runAll();

        assertFalse(runtime.isActive());
        assertEquals(1, connector.connectionCount());
        assertEquals(0, runtime.coreLogHandlerCount());
    }

    @Test
    void staleConnectionCallbackCannotReviveClosedRuntime() {
        TestVelocityApi.RecordingScheduler platform = new TestVelocityApi.RecordingScheduler();
        VelocityDelayScheduler scheduler = new VelocityDelayScheduler(
                TestVelocityApi.proxyServer(platform), this);
        TestWebSocketSupport.RecordingConnector connector =
                new TestWebSocketSupport.RecordingConnector(false);
        VelocityMceewRuntime runtime = runtime(scheduler, connector);
        runtime.start();

        runtime.close();
        connector.attempt(0).open();
        platform.runAll();

        assertFalse(runtime.isActive());
        assertTrue(connector.attempt(0).socket().aborted());
        assertTrue(connector.attempt(0).socket().textMessages().isEmpty());
        assertEquals(1, connector.connectionCount());
    }

    @Test
    void websocketApplicationMessagesReachTheSingleProcessorAndCache() {
        TestVelocityApi.RecordingScheduler platform = new TestVelocityApi.RecordingScheduler();
        VelocityDelayScheduler scheduler = new VelocityDelayScheduler(
                TestVelocityApi.proxyServer(platform), this);
        TestWebSocketSupport.RecordingConnector connector =
                new TestWebSocketSupport.RecordingConnector(true);
        VelocityMceewRuntime runtime = runtime(scheduler, connector);
        runtime.start();

        connector.attempt(0).message(fixture("jma_eqlist"));
        connector.attempt(0).message(fixture("cenc_eqlist"));

        assertTrue(runtime.messageProcessor().hasJmaCacheValue());
        assertTrue(runtime.messageProcessor().hasCencCacheValue());
        assertEquals(3, connector.attempt(0).socket().requestCalls());
        assertEquals(1, connector.connectionCount());
    }

    @Test
    void malformedEnabledApplicationMessageIsIsolatedWithoutReconnect() {
        TestVelocityApi.RecordingScheduler platform = new TestVelocityApi.RecordingScheduler();
        VelocityDelayScheduler scheduler = new VelocityDelayScheduler(
                TestVelocityApi.proxyServer(platform), this);
        TestWebSocketSupport.RecordingConnector connector =
                new TestWebSocketSupport.RecordingConnector(true);
        VelocityMceewRuntime runtime = runtime(scheduler, connector);
        runtime.start();

        connector.attempt(0).message("{\"type\":\"jma_eew\"}");

        assertEquals(1, connector.connectionCount());
        assertEquals(2, connector.attempt(0).socket().requestCalls());
        assertTrue(runtime.isActive());
    }

    private VelocityMceewRuntime runtime(
            VelocityDelayScheduler scheduler,
            TestWebSocketSupport.RecordingConnector connector
    ) {
        return new VelocityMceewRuntime(
                enabledConfig(), scheduler, connector, TestVelocityApi.logger().proxy());
    }

    private static VelocityConfigSnapshot enabledConfig() {
        return new VelocityConfigSnapshot(1, Language.EN, true, true, true, true, true, true, true);
    }
}
