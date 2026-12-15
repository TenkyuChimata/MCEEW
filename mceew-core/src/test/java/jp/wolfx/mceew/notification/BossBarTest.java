package jp.wolfx.mceew.notification;

import com.google.gson.JsonObject;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import jp.wolfx.mceew.jma.JmaBulletin;
import jp.wolfx.mceew.message.WolfxMessageRouter;
import org.junit.jupiter.api.Test;

import static jp.wolfx.mceew.notification.NotificationSource.*;
import static jp.wolfx.mceew.testing.WolfxFixtures.recordedReport;
import static org.junit.jupiter.api.Assertions.*;

class BossBarTest {
    private static final NotificationProfile PROFILE = new NotificationProfile("", "", "", "", 1, 1);
    private static final String FORMAT = "yyyy-MM-dd HH:mm:ss";
    private final Display display = new Display();
    private final BossBarManager<String, Integer> manager = new BossBarManager<>(30, 3, display);

    @Test
    void orderedClassesOnEachScaleHaveEndpointsAndPreserveTheirOwnLabels() {
        for (String feed : List.of("jma_eew", "cwa_eew")) {
            JsonObject data = recordedReport(feed);
            List<String> classes = List.of("0", "1", "2", "3", "4", "5弱", "5強", "6弱", "6強", "7");
            for (int rank = 0; rank < classes.size(); rank++) {
                String level = classes.get(rank);
                data.addProperty("MaxIntensity", level);
                BossBarNotice notice = realtime(data);
                assertEquals(rank / 9f, notice.progress());
                assertTrue(notice.title().contains(feed.equals("cwa_eew") ? "CWA §f預估最大震度" : "最大予測震度"));
                assertTrue(notice.title().contains(level));
                assertNotNull(notice.color());
            }
            data.addProperty("MaxIntensity", "6+");
            assertEquals(8 / 9f, realtime(data).progress());
            for (String invalid : List.of("5", "6", "不明", "8", "1.2")) {
                data.addProperty("MaxIntensity", invalid);
                assertTrue(realtime(data).withdraws());
            }
        }
    }

    @Test
    void mainlandForecastsUseDisplayedDegreesAndReportsKeepReferenceAndObservedValuesSeparate() {
        for (String feed : List.of("sc_eew", "cq_eew", "cenc_eew")) {
            JsonObject data = recordedReport(feed);
            data.addProperty("MaxIntensity", 6.6);
            BossBarNotice notice = realtime(data);
            assertEquals(7 / 12f, notice.progress());
            assertTrue(notice.title().contains("预估最大烈度 §e7度"));
        }
        BossBarNotice observed = BossBarNotice.earthquakeList(JMA_EARTHQUAKE_LIST, "id", "能登", "5-");
        assertTrue(observed.title().contains("最大観測震度"));
        assertEquals(5 / 9f, observed.progress());
        for (int degree = 1; degree <= 12; degree++) {
            assertEquals(degree / 12f, reference(Integer.toString(degree)).progress());
        }
        assertEquals(5.5f / 12, reference("5.5").progress());
        assertTrue(reference("5.5").title().contains("参考最大烈度 §25.5度"));
        for (String unknown : List.of("不明", "0", "0.5", "13", "5+", "NaN")) {
            assertTrue(reference(unknown).withdraws());
        }
        assertFalse(realtime(recordedReport("plum_warning")).title().contains("富山湾"));
        assertFalse(realtime(recordedReport("level_method")).title().contains("九州地方"));
    }

    @Test
    void magnitudeWaveHeightAndBulletinCategoryNeverBecomeIntensity() {
        assertNull(realtime(recordedReport("fj_eew")));
        assertNull(EewExample.FUJIAN.notice(FORMAT, PROFILE, true, true, true).getBossBar());
        for (NotificationSource source : List.of(JMA_TSUNAMI, JMA_SPECIAL_EQ)) {
            assertNull(NotificationIntentFactory.fromBulletin(JmaBulletin.test(source), PROFILE, true, true, true)
                    .getBossBar());
        }
    }

    @Test
    void forecastEscalationAndFinalRefreshOneBarAndStaleTimersCannotClearIt() {
        JsonObject data = recordedReport("forecast_first");
        manager.accept("A", realtime(data));
        JsonObject update = recordedReport("forecast_update");
        update.addProperty("isWarn", true);
        update.addProperty("MaxIntensity", "6強");
        manager.accept("A", realtime(update));
        assertEquals(BossBarNotice.Color.RED, display.active.get(1).color());
        assertTrue(display.active.get(1).title().contains("警報"));
        manager.accept("A", realtime(data)); // delayed public product
        assertEquals(2, display.timers.size());
        update.addProperty("isFinal", true);
        update.addProperty("MaxIntensity", "4");
        manager.accept("A", realtime(update));
        assertEquals(List.of(0, 1), display.cancelled);
        display.timers.get(0).run();
        display.timers.get(1).run();
        assertEquals(Set.of(1), display.active.keySet());
        assertEquals(BossBarNotice.Color.GREEN, display.active.get(1).color());
        assertTrue(display.active.get(1).title().contains("最終報"));
        display.timers.get(2).run();
        assertTrue(display.active.isEmpty());
    }

    @Test
    void trainingAndTestReportsAreDistinctAndCannotDisplaceLiveWarnings() {
        JsonObject jma = recordedReport("forecast_first");
        manager.accept("A", realtime(jma));
        jma.addProperty("isTraining", true);
        manager.accept("A", realtime(jma));
        assertTrue(display.active.get(2).title().contains("訓練"));
        BossBarNotice test = EewExample.ALERT.notice(FORMAT, PROFILE, false, false, false).getBossBar();
        manager.accept("A", test);
        assertTrue(display.active.get(3).title().contains("テスト"));
        jma.addProperty("isCancel", true);
        manager.accept("A", realtime(jma));
        assertEquals(Set.of(1, 3), display.active.keySet());
        manager.accept("A", reference("6"));
        manager.accept("A", realtime(recordedReport("sc_eew")));
        manager.accept("A", test);
        assertEquals(Set.of(1, 4, 5), display.active.keySet());
        jma.addProperty("isTraining", false);
        manager.accept("A", realtime(jma));
        assertEquals(Set.of(4, 5), display.active.keySet());
    }

    @Test
    void cwaCancellationByIdAndUnknownUpdatesWithdrawOnlyTheMatchingEvent() {
        JsonObject cwa = recordedReport("cwa_eew");
        manager.accept("A", realtime(cwa));
        cwa.addProperty("ID", 42);
        manager.accept("A", realtime(cwa));
        cwa.addProperty("isCancel", true);
        cwa.remove("OriginTime");
        manager.accept("A", realtime(cwa));
        assertEquals(Set.of(1), display.active.keySet());
        manager.accept("A", reference("5"));
        manager.accept("A", reference("不明"));
        assertEquals(Set.of(1), display.active.keySet());
    }

    @Test
    void capIsPerViewerAndEvictsLeastRecentlyUpdatedEvenWithIdenticalSourceIds() {
        JsonObject a = recordedReport("sc_eew");
        JsonObject b = recordedReport("cq_eew");
        a.addProperty("EventID", "id");
        b.addProperty("EventID", "id");
        manager.accept("A", realtime(a));
        manager.accept("A", realtime(b));
        manager.accept("A", reference("4"));
        manager.accept("B", realtime(a));
        manager.accept("A", realtime(a));
        manager.accept("A", realtime(recordedReport("cwa_eew")));
        assertEquals(Set.of(1, 3, 4, 5), display.active.keySet());
        manager.retain(realtime(a), Set.of("B"));
        assertEquals(Set.of(3, 4, 5), display.active.keySet());
        manager.clear("A");
        assertEquals(Set.of(4), display.active.keySet());
        manager.close();
        manager.accept("B", realtime(a));
        assertTrue(display.active.isEmpty());
        display.timers.forEach(Runnable::run);
    }

    private static BossBarNotice reference(String value) {
        return BossBarNotice.earthquakeList(CENC_EARTHQUAKE_LIST, "id", "", value);
    }

    private static BossBarNotice realtime(JsonObject data) {
        WolfxMessageRouter router = new WolfxMessageRouter();
        return NotificationIntentFactory.fromRealtime(router.parseRealtime(router.route(data.toString())),
                FORMAT, false, false, false, PROFILE).getBossBar();
    }

    private static final class Display implements BossBarManager.Platform<String, Integer> {
        final Map<Integer, BossBarNotice> active = new HashMap<>();
        final List<Runnable> timers = new ArrayList<>();
        final List<Integer> cancelled = new ArrayList<>();
        int created;

        public Integer show(String player, BossBarNotice notice) {
            active.put(++created, notice);
            return created;
        }

        public void update(Integer id, BossBarNotice notice) {
            assertNotNull(active.replace(id, notice));
        }

        public void hide(String player, Integer id) {
            assertNotNull(active.remove(id));
        }

        public Runnable schedule(String player, int seconds, Runnable task) {
            assertEquals(30, seconds);
            int index = timers.size();
            timers.add(task);
            return () -> cancelled.add(index);
        }
    }
}
