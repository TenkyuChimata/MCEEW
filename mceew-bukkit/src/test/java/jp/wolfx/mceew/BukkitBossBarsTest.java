package jp.wolfx.mceew;

import com.google.gson.JsonObject;
import java.util.ArrayList;
import jp.wolfx.mceew.MceewCharacterizationSupport.Harness;
import jp.wolfx.mceew.MceewCharacterizationSupport.RecordedBar;
import jp.wolfx.mceew.testing.WolfxFixtures;
import org.bukkit.boss.BarColor;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.event.player.PlayerQuitEvent;
import org.junit.jupiter.api.Test;

import static jp.wolfx.mceew.MceewCharacterizationSupport.defaultConfiguration;
import static jp.wolfx.mceew.MceewCharacterizationSupport.harness;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class BukkitBossBarsTest {
    @Test
    void warningUpdatesTheForecastInPlaceAndCancellationRemovesIt() {
        Harness h = harness();
        JsonObject report = WolfxFixtures.currentReport("jma_eew");
        report.addProperty("isWarn", false);
        report.addProperty("isFinal", false);
        report.addProperty("Serial", 1);
        report.addProperty("MaxIntensity", "3");
        h.route(report.toString());
        RecordedBar bar = h.bars.get(0);
        assertSame(h.player.proxy, bar.owner);
        assertTrue(bar.title.contains("予報"));
        assertEquals(BarColor.BLUE, bar.color);
        assertEquals(1 / 3d, bar.progress, 0.0001);
        assertEquals(600L, h.scheduler.timers.get(0).ticks);

        report.addProperty("isWarn", true);
        report.addProperty("isFinal", true);
        report.addProperty("Serial", 2);
        report.addProperty("MaxIntensity", "7");
        h.route(report.toString());
        assertEquals(1, h.bars.size());
        assertTrue(bar.title.contains("警報"));
        assertTrue(bar.title.contains("最終報"));
        assertEquals(BarColor.PURPLE, bar.color);
        assertEquals(1d, bar.progress);
        assertTrue(h.scheduler.timers.get(0).cancelled);
        h.scheduler.timers.get(0).task.run();
        assertSame(h.player.proxy, bar.owner);

        report.addProperty("isCancel", true);
        report.addProperty("Serial", 3);
        h.route(report.toString());
        assertNull(bar.owner);
        assertTrue(h.scheduler.timers.get(1).cancelled);
        assertEquals(1, h.bars.size());
    }

    @Test
    void onlyEligibleRealReportsCreateBarsAndNewPermissionDenialRetractsPreviousForecast() {
        YamlConfiguration config = defaultConfiguration();
        config.set("enable_cq", false);
        config.set("minimum_intensity.sc_eew", 6);
        config.set("Action.cenc", false);
        Harness h = harness(config);
        h.routeFresh("sc_eew");
        h.routeFresh("cq_eew");
        h.routeFresh("fj_eew");
        JsonObject list = MceewCharacterizationSupport.fixture("cenc_eqlist");
        h.route(list.toString());
        list.getAsJsonObject("No1").addProperty("intensity", 7);
        h.route(list.toString());
        assertTrue(h.bars.isEmpty());

        JsonObject report = WolfxFixtures.currentReport("jma_eew");
        report.addProperty("isWarn", false);
        report.addProperty("isFinal", false);
        h.route(report.toString());
        assertSame(h.player.proxy, h.bars.get(0).owner);
        h.player.permissions.put("mceew.notify.jma.alert", false);
        report.addProperty("isWarn", true);
        h.route(report.toString());
        assertEquals(1, h.bars.size());
        assertNull(h.bars.get(0).owner);
    }

    @Test
    void playerTimerAndLimitsAreConfigurableIndependentlyOfOtherChannels() {
        YamlConfiguration config = defaultConfiguration();
        config.set("Action.broadcast", false);
        config.set("Action.title", false);
        config.set("Action.alert", false);
        config.set("BossBar.duration_seconds", 9);
        config.set("BossBar.max_per_player", 1);
        Harness h = harness(config);
        h.routeFresh("sc_eew");
        assertEquals(5 / 12d, h.bars.get(0).progress, 0.0001);
        h.routeFresh("cwa_eew");
        assertNull(h.bars.get(0).owner);
        assertSame(h.player.proxy, h.bars.get(1).owner);
        assertTrue(h.bars.get(1).title.contains("CWA"));
        assertEquals(180L, h.scheduler.timers.get(1).ticks);
        h.scheduler.timers.get(1).task.run();
        assertNull(h.bars.get(1).owner);
        assertTrue(h.player.chat.isEmpty());
        assertTrue(h.player.titles.isEmpty());
        assertTrue(h.player.sounds.isEmpty());
    }

    @Test
    void commandUsesTestMarkerAndReloadClearsBarsOnTheFoliaPlayerScheduler() {
        Harness h = harness();
        h.scheduler.folia = true;
        h.command.execute(MceewCharacterizationSupport.sender(true, new ArrayList<>()),
                new String[]{"test", "sc"});
        RecordedBar bar = h.bars.get(0);
        assertTrue(bar.title.contains("测试"));
        h.configuration.set("Action.bossbar", false);
        h.reloadRuntimeConfiguration();
        assertTrue(h.scheduler.timers.get(0).cancelled);
        assertEquals(1L, h.scheduler.timers.get(1).ticks);
        h.scheduler.timers.get(1).task.run();
        assertNull(bar.owner);
        h.routeFresh("cwa_eew");
        assertEquals(1, h.bars.size());
        assertFalse(h.player.titles.isEmpty());
    }

    @Test
    void invalidReloadLeavesLiveBarsUntouchedAndQuitOrShutdownReleasesThem() {
        Harness h = harness();
        h.routeFresh("sc_eew");
        h.configuration.set("BossBar.max_per_player", 0);
        assertThrows(IllegalArgumentException.class, h::reloadRuntimeConfiguration);
        h.configuration.set("BossBar.max_per_player", 3);
        h.configuration.set("BossBar.duration_seconds", 1.5);
        assertThrows(IllegalArgumentException.class, h::reloadRuntimeConfiguration);
        assertSame(h.player.proxy, h.bars.get(0).owner);
        h.dispatcher.onQuit(new PlayerQuitEvent(h.player.proxy, ""));
        assertNull(h.bars.get(0).owner);
        assertTrue(h.scheduler.timers.get(0).cancelled);
        h.routeFresh("cq_eew");
        assertSame(h.player.proxy, h.bars.get(1).owner);
        h.dispatcher.close();
        assertNull(h.bars.get(1).owner);
        assertTrue(h.scheduler.timers.get(1).cancelled);
    }
}
