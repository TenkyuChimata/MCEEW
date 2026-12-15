package jp.wolfx.mceew.jma;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicReference;
import jp.wolfx.mceew.i18n.Language;
import jp.wolfx.mceew.notification.NotificationSource;
import jp.wolfx.mceew.testing.WolfxFixtures;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class JmaBulletinTrackerTest {
    private static final String FORMAT = "yyyy-MM-dd HH:mm:ss";
    private final TestClock clock = new TestClock();
    private final JmaBulletinTracker tracker = new JmaBulletinTracker(clock);

    @Test
    void officialAlertsAnnounceInForceThenUpgradeDowngradeCorrectCancelAndClear() {
        JsonObject advisory = tsunami("advisory");
        assertEquals("津波注意報 発表中", send(advisory).get(0).render("%headline% %action%"));
        assertTrue(send(advisory).isEmpty());

        JsonObject warning = next("warning", 1);
        JmaBulletin raised = send(warning).get(0);
        assertTrue(raised.prominent());
        assertTrue(raised.render("%areas%").contains("沖縄本島地方"));
        assertTrue(raised.render("%forecast_height%").contains("３ｍ"));

        JsonObject major = next("major_warning", 2);
        JmaBulletin highest = send(major).get(0);
        assertTrue(highest.prominent());
        assertTrue(highest.render("%forecast_height%").contains("巨大"));
        assertFalse(highest.render("%forecast_height%").contains("0m"));
        assertTrue(highest.render("%areas%").contains("ほか"));
        assertEquals("発表 岩手県 ほか", highest.render("%screen_action% %screen_area%"));
        assertTrue(highest.render("%primary_areas%").contains("宮城県"));
        assertEquals("津波警報 5　津波注意報 15　津波予報 20", highest.render("%other_levels%"));
        assertEquals("ただちに避難してください。", raised.render("%comment_summary%"));
        for (var area : major.getAsJsonArray("areas")) {
            assertTrue(info().contains(area.getAsJsonObject().get("name").getAsString()));
        }
        assertTrue(send(warning).isEmpty());
        assertFalse(raised.isCurrent());

        JsonObject correction = major.deepCopy();
        correction.getAsJsonObject("report").addProperty("status", "corrected");
        assertEquals("訂正", send(correction).get(0).render("%action%"));
        assertTrue(info().contains("訂正"));
        assertTrue(send(major).isEmpty());

        JsonObject lower = next("forecast_only", 3);
        lower.getAsJsonObject("report").remove("validUntil");
        JmaBulletin downgrade = send(lower).get(0);
        assertEquals("津波予報", downgrade.render("%headline%"));
        assertFalse(downgrade.prominent());
        JsonObject cancelled = next("cancelled", 4);
        assertTrue(send(cancelled).get(0).render("%headline%").contains("電文取消"));
        assertFalse(info().contains("解除"));
        assertTrue(send(cancelled).isEmpty());
        JsonObject cleared = next("cleared", 5);
        assertTrue(send(cleared).get(0).render("%headline%").contains("解除"));
        assertTrue(send(lower).isEmpty());
        assertTrue(info().contains("解除"));
    }

    @Test
    void verifiedRegionalChangesDistinguishEscalationFromDowngradeAndLeaseRefresh() {
        JsonObject frame = tsunami("warning");
        frame.getAsJsonArray("areas").forEach(area -> {
            if ("warning".equals(JmaReport.text(area.getAsJsonObject(), "level"))) {
                area.getAsJsonObject().addProperty("level", "advisory");
            }
        });
        assertTrue(send(frame).get(0).prominent());
        JsonObject area = frame.getAsJsonArray("areas").get(0).getAsJsonObject();
        area.addProperty("level", "warning");
        JmaBulletin upgrade = send(frame).get(0);
        assertTrue(upgrade.prominent());
        assertEquals("最高区分を引き上げ", upgrade.render("%action%"));
        assertEquals("引き上げ", upgrade.render("%screen_action%"));
        assertTrue(upgrade.render("%changes%").contains("津波注意報→津波警報"));
        area.addProperty("level", "advisory");
        JmaBulletin downgrade = send(frame).get(0);
        assertFalse(downgrade.prominent());
        assertEquals("最高区分を引き下げ", downgrade.render("%action%"));
        area.getAsJsonObject("firstWave").addProperty("time", "2024-04-03T01:00:00Z");
        area.getAsJsonObject("maxWave").addProperty("height", 3.00);
        assertTrue(send(frame).isEmpty());

        JsonObject maximum = area.getAsJsonObject("maxWave");
        maximum.remove("text");
        maximum.addProperty("condition", "高い");
        assertTrue(send(frame).get(0).render("%forecast_height%").endsWith("高い"));
        assertFalse(info().contains("3.0m"));
    }

    @Test
    void leaseRenewalExpiryAndRecoveryUseTheClientClockAndInvalidateQueuedDelivery() {
        List<JmaBulletin> notices = new ArrayList<>();
        AtomicReference<Runnable> timer = new AtomicReference<>();
        tracker.monitorDeadlines((task, delay, unit) -> {
            timer.set(task);
            return () -> timer.compareAndSet(task, null);
        }, notices::add);
        JsonObject frame = tsunami("warning");
        JmaBulletin pending = send(frame).get(0);
        String warning = frame.getAsJsonObject("comments").get("warning").getAsString();
        assertTrue(info().contains(warning));
        Runnable superseded = timer.get();
        frame.addProperty("md5", "heartbeat-digest");
        frame.addProperty("validUntil", clock.now.plusSeconds(300).toString());
        frame.addProperty("reason", "new_verification");
        frame.getAsJsonArray("areas").get(0).getAsJsonObject().addProperty("unused", 1);
        assertTrue(send(frame).isEmpty());
        superseded.run();
        assertTrue(notices.isEmpty());
        clock.now = clock.now.plusSeconds(300);
        assertFalse(pending.isCurrent());
        assertTrue(info().contains("信頼期限切れ"));
        assertFalse(info().contains(warning));
        timer.get().run();
        assertEquals(1, notices.size());
        assertFalse(notices.get(0).prominent());
        assertTrue(send(frame).isEmpty());
        frame.addProperty("validUntil", clock.now.plusSeconds(120).toString());
        JmaBulletin recovery = send(frame).get(0);
        assertEquals("再確認", recovery.render("%action%"));
        assertFalse(recovery.prominent());
        assertFalse(notices.get(0).isCurrent());

        tracker.connectionChanged(false);
        assertFalse(recovery.isCurrent());
        assertTrue(info().contains("通信切断中"));
        clock.now = clock.now.plusSeconds(120);
        assertTrue(info().contains("信頼期限切れ"));
        timer.get().run();
        assertEquals(2, notices.size());
        assertTrue(notices.get(1).isCurrent());
        assertTrue(notices.get(1).render("%headline%").contains("通信切断中"));
        tracker.connectionChanged(true);
        assertTrue(info().contains("受信待ち"));
        frame.addProperty("validUntil", clock.now.plusSeconds(100).toString().replace("Z", "+00:00"));
        JmaBulletin restored = send(frame).get(0);
        assertFalse(restored.prominent());
        assertEquals("再確認", restored.render("%action%"));
        assertFalse(notices.get(1).isCurrent());
        tracker.connectionChanged(false);
        tracker.connectionChanged(true);
        assertTrue(send(frame).isEmpty());
        assertTrue(info().startsWith("津波警報"));
    }

    @Test
    void enablingNotificationsAnnouncesOnlyAVerifiedCurrentWarningAndRetainsTheCache() {
        JsonObject frame = tsunami("warning");
        assertTrue(tracker.tsunami(frame, false, FORMAT).isEmpty());
        assertTrue(info().startsWith("津波警報"));
        JmaBulletin enabled = tracker.configure(true, FORMAT).get(0);
        assertTrue(enabled.prominent());
        assertTrue(tracker.configure(true, FORMAT).isEmpty());
        assertTrue(tracker.configure(false, FORMAT).isEmpty());
        assertFalse(enabled.isCurrent());
        clock.now = clock.now.plusSeconds(100);
        assertTrue(tracker.configure(true, FORMAT).isEmpty());
        assertTrue(info().contains("信頼期限切れ"));
    }

    @Test
    void disconnectBeforeDeliveryDoesNotSwallowTheOnlyLossOfVerificationNotice() {
        JsonObject frame = tsunami("warning");
        send(frame);
        frame.addProperty("trusted", false);
        JmaBulletin pending = send(frame).get(0);
        assertTrue(pending.isCurrent());
        assertFalse(pending.prominent());
        tracker.connectionChanged(false);
        assertTrue(pending.isCurrent());
        tracker.connectionChanged(true);
        assertTrue(pending.isCurrent());
        assertTrue(send(frame).isEmpty());

        frame.addProperty("trusted", true);
        frame.addProperty("validUntil", clock.now.plusSeconds(120).toString());
        assertEquals("再確認", send(frame).get(0).render("%action%"));
        assertFalse(pending.isCurrent());
    }

    @Test
    void queryOnlyShowsAVerificationDeadlineForVerifiedInformation() {
        JsonObject frame = tsunami("warning");
        String deadline = JmaReport.format(JmaReport.instant(frame, "validUntil"), FORMAT);
        send(frame);
        for (Language language : Language.values()) {
            assertTrue(tracker.information(NotificationSource.JMA_TSUNAMI, FORMAT, "", language).contains(deadline));
        }

        frame.addProperty("trusted", false);
        JmaBulletin unavailable = send(frame).get(0);
        assertEquals(deadline, unavailable.render("%valid_until%")); // Custom templates retain the source field.
        for (Language language : Language.values()) {
            String query = tracker.information(NotificationSource.JMA_TSUNAMI, FORMAT, "", language);
            assertTrue(query.contains(language.text("tsunami.state.UNVERIFIED")));
            assertFalse(query.contains(deadline), query);
        }
    }

    @Test
    void untrustedUnknownAndLastKnownCannotSupplyAnAllClearOrACurrentWarning() {
        JsonObject major = tsunami("major_warning");
        JsonObject frame = major.deepCopy();
        frame.add("areas", new JsonArray());
        frame.addProperty("trusted", false);
        frame.add("lastKnown", major);
        assertTrue(send(frame).isEmpty());
        assertFalse(info().contains("岩手県"));
        assertTrue(info().contains("信頼性"));
        frame.addProperty("trusted", true);
        frame.addProperty("validUntil", "invalid");
        assertTrue(send(frame).isEmpty());
        assertTrue(info().contains("信頼性"));
        frame.addProperty("vazlidUntil", clock.now.plusSeconds(500).toString());
        frame.remove("validUntil");
        assertTrue(send(frame).isEmpty());
        frame.addProperty("status", "new_unknown_value");
        assertTrue(send(frame).isEmpty());
        assertTrue(info().contains("状況不明"));
        assertFalse(info().contains("津波なし"));
        assertTrue(send(major).get(0).prominent());

        JsonObject explicit = next("warning", 1);
        explicit.add("areas", new JsonArray());
        send(explicit);
        assertFalse(info().contains("津波なし"));
        explicit.addProperty("status", "none_reported");
        JmaBulletin none = send(explicit).get(0);
        assertTrue(none.render("%headline%").contains("発表区分「津波なし」"));
        assertTrue(none.render("%comment%").startsWith("ただちに避難してください。"));
        assertEquals("", none.render("%comment_summary%"));
        assertFalse(info().contains("避難"));
        explicit.addProperty("status", "cleared");
        assertEquals("", send(explicit).get(0).render("%comment_summary%"));
    }

    @Test
    void officialForecastDeadlineAndRealExpiredSnapshotAreDifferentFromAnExpiredLease() {
        JsonObject forecast = tsunami("forecast_only");
        forecast.getAsJsonObject("report").addProperty("validUntil", clock.now.plusSeconds(10).toString());
        assertTrue(send(forecast).isEmpty());
        assertTrue(info().contains("津波予報"));
        clock.now = clock.now.plusSeconds(10);
        assertTrue(info().contains("公式有効期限満了"));
        JsonObject expired = tsunami("expired");
        assertEquals(forecast.get("report").getAsJsonObject().get("id"), expired.get("report").getAsJsonObject().get("id"));
        assertTrue(send(expired).get(0).render("%headline%").contains("公式有効期限満了"));
        assertFalse(info().contains("解除"));
        JsonObject live = WolfxFixtures.recordedReport("jma_tsunami/live", "jma_tsunami");
        clock.now = JmaReport.instant(live, "validUntil").minusSeconds(1);
        send(live);
        assertTrue(info().contains("公式有効期限満了"));
        clock.now = clock.now.plusSeconds(1);
        assertTrue(info().contains("信頼期限切れ"));
    }

    @Test
    void firstVerifiedSnapshotAfterAnUnknownBaselineDoesNotReplayItsObservations() {
        JsonObject frame = tsunami("with_observations");
        JsonObject unknown = new JsonObject();
        unknown.addProperty("status", "uninitialized");
        assertTrue(send(unknown).isEmpty());
        List<JmaBulletin> notices = send(frame);
        assertEquals(1, notices.size());
        assertTrue(notices.get(0).prominent());
        assertTrue(info().contains("沖合の津波観測"));

        JsonObject future = next("cleared", 1);
        future.getAsJsonObject("report").addProperty("time", "2099-01-01T00:00:00Z");
        assertTrue(send(future).isEmpty());
        assertTrue(info().contains("大津波警報"));
        JsonObject futureObservation = frame.deepCopy();
        JsonObject observation = futureObservation.getAsJsonArray("observations").get(1).getAsJsonObject();
        observation.addProperty("issuedAt", "2099-01-01T00:00:00Z");
        observation.addProperty("status", "cancelled");
        assertTrue(send(futureObservation).isEmpty());

        frame.getAsJsonArray("observations").get(1).getAsJsonObject().addProperty("status", "cancelled");
        assertEquals("VTSE52 取消", send(frame).get(0).render("%product% %action%"));
        assertTrue(send(next("cleared", 2)).get(0).render("%headline%").contains("解除"));
    }

    @Test
    void observationProductsAdvanceIndependentlyAndNeverReplaceTheNationalForecast() {
        JsonObject frame = tsunami("with_observations");
        JsonArray obs = frame.getAsJsonArray("observations").deepCopy();
        frame.add("observations", new JsonArray());
        assertEquals(1, send(frame).size());
        clock.now = clock.now.plusSeconds(100);
        frame.addProperty("validUntil", clock.now.plusSeconds(90).toString());
        frame.add("observations", obs);
        List<JmaBulletin> changes = send(frame);
        assertEquals(2, changes.size());
        assertFalse(changes.get(0).prominent());
        assertEquals("VTSE51", changes.get(0).render("%product%"));
        JmaBulletin offshore = changes.get(1);
        assertEquals("VTSE52", offshore.render("%product%"));
        assertEquals("3|2011-03-11 15:10:00", offshore.render("%num%|%target_time%"));
        assertTrue(offshore.render("%observed%").contains("上昇中"));
        assertTrue(offshore.render("%estimated%").contains("青森県太平洋沿岸"));
        assertTrue(offshore.render("%observed_first_wave%").contains("引き"));
        assertTrue(offshore.render("%estimated_first_wave%").contains("到達と推定"));
        assertTrue(send(frame).isEmpty());

        JsonObject oldNational = tsunami("major_warning");
        JsonObject revision = obs.get(1).getAsJsonObject().deepCopy();
        revision.addProperty("status", "corrected");
        JsonObject wave = revision.getAsJsonArray("estimated").get(0).getAsJsonObject().getAsJsonObject("maxWave");
        wave.addProperty("height", 10);
        wave.addProperty("text", "１０ｍ超");
        oldNational.getAsJsonArray("observations").add(revision);
        JmaBulletin updated = send(oldNational).get(0);
        assertTrue(updated.render("%estimated%").contains("１０ｍ超"));
        assertFalse(offshore.isCurrent());
        assertTrue(send(frame).isEmpty());
        assertTrue(info().contains("2011-03-11 15:12:00"));
        revision.addProperty("status", "cancelled");
        assertEquals("取消||", send(oldNational).get(0).render("%action%|%observed%|%estimated%"));
        assertTrue(info().contains("大津波警報"));

        JsonObject different = next("warning", 1);
        send(different);
        assertFalse(info().contains("沖合の津波観測"));
        assertTrue(send(oldNational).isEmpty());
    }

    @Test
    void queriesLocalizeStatusAndLabelsWithoutTranslatingOrExpandingOfficialFields() {
        for (Language language : Language.values()) {
            String status = tracker.information(NotificationSource.JMA_TSUNAMI, FORMAT, "", language);
            assertTrue(status.contains(language.text("tsunami.awaiting")));
            assertEquals(language.text("special.empty"),
                    tracker.information(NotificationSource.JMA_SPECIAL_EQ, FORMAT, "", language));
        }
        JsonObject warning = tsunami("warning");
        String comment = "気象庁コメント %action%・%s";
        warning.getAsJsonObject("comments").addProperty("warning", comment);
        JmaBulletin alert = send(warning).get(0);
        assertEquals("津波警報 発表中", alert.render("%headline% %action%"));

        JsonObject live = WolfxFixtures.recordedReport("jma_special_eq", "jma_special_eq");
        assertTrue(special(live).isEmpty());
        JsonObject first = live.getAsJsonArray("reports").get(0).getAsJsonObject();
        for (Language language : Language.values()) {
            String details = tracker.information(NotificationSource.JMA_TSUNAMI, FORMAT, "", language);
            assertTrue(details.contains("津波警報"));
            assertTrue(details.contains(comment));
            assertTrue(details.contains(language.text("report.issued")));
            String history = tracker.information(NotificationSource.JMA_SPECIAL_EQ, FORMAT, "", language);
            assertTrue(history.startsWith(language.text("special.history")));
            String report = tracker.information(NotificationSource.JMA_SPECIAL_EQ, FORMAT, "VYSE52", language);
            assertTrue(report.contains(first.get("text").getAsString()));
            assertTrue(report.contains(first.get("id").getAsString()));
            assertTrue(report.contains(live.getAsJsonArray("appendices").get(0).getAsString()));
        }
    }

    @Test
    void specialReportsAreDatedHistoryWithIndependentRevisionAndAppendixTracking() {
        JsonObject live = WolfxFixtures.recordedReport("jma_special_eq", "jma_special_eq");
        tracker.connectionChanged(true);
        assertTrue(special(live).isEmpty());
        assertTrue(specialInfo().contains("定例解説"));
        assertTrue(specialInfo().contains("履歴"));
        String detail = tracker.information(NotificationSource.JMA_SPECIAL_EQ, FORMAT, "vyse52", Language.JA);
        assertTrue(detail.contains(live.getAsJsonArray("appendices").get(0).getAsString()));
        assertTrue(detail.contains(live.getAsJsonArray("reports").get(0).getAsJsonObject().get("text").getAsString()));

        JsonObject backfill = WolfxFixtures.recordedReport("jma_special_eq_backfill", "jma_special_eq");
        assertTrue(special(backfill).isEmpty());
        String history = specialInfo();
        assertTrue(history.contains("巨大地震注意）　発表　2024-08-08 19:15:00 JST"));
        assertTrue(history.contains("第１号）　発表　2024-08-09 15:30:00 JST"));
        assertTrue(history.contains("北海道・三陸沖後発地震注意情報　発表　2025-12-09 02:00:00 JST"));
        JsonObject frame = new JsonObject();
        JsonArray reports = new JsonArray();
        JsonArray appendices = new JsonArray();
        appendices.add("参考解説");
        frame.add("reports", reports);
        frame.add("appendices", appendices);
        clock.now = Instant.parse("2026-12-08T08:00:00Z");
        for (String product : List.of("VYSE50", "VYSE51", "VYSE52", "VYSE60")) {
            JsonObject report = new JsonObject();
            report.addProperty("id", product + "-1");
            report.addProperty("product", product);
            report.addProperty("time", clock.now.toString());
            report.addProperty("status", "issued");
            report.addProperty("code", product.equals("VYSE50") ? "120" : product.equals("VYSE52") ? "200" : "");
            report.addProperty("next", "次回発表の説明");
            report.addProperty("text", "本文です。".repeat(30));
            report.addProperty("notice", "補足です。");
            report.addProperty("appendix", 0);
            reports.add(report);
        }
        List<JmaBulletin> issued = special(frame);
        assertEquals(4, issued.size());
        assertEquals("本文です。".repeat(10), issued.get(0).render("%text_summary%"));
        assertTrue(issued.get(0).prominent());
        assertTrue(issued.get(0).render("%headline%").contains("巨大地震警戒"));
        assertEquals("§c南海トラフ臨時情報|巨大地震警戒",
                issued.get(0).render("%status_color%%screen_title%|%screen_subtitle%"));
        assertFalse(issued.get(1).prominent());
        assertFalse(issued.get(2).prominent());
        assertEquals("§7 定例解説", issued.get(2).render("%status_color% %label%"));
        assertTrue(issued.get(3).prominent());
        assertEquals("§6後発地震注意情報|北海道・三陸沖",
                issued.get(3).render("%status_color%%screen_title%|%screen_subtitle%"));
        assertEquals("次回発表の説明|参考解説", issued.get(3).render("%next%|%appendix%"));
        assertTrue(special(frame).isEmpty());
        JsonObject older = frame.deepCopy();
        JmaBulletin lastCancellation = null;
        for (int i = 0; i < 4; i++) {
            JsonObject report = reports.get(i).getAsJsonObject();
            report.addProperty("status", "corrected");
            assertEquals("訂正", special(frame).get(0).render("%action%"));
            report.addProperty("status", "cancelled");
            report.addProperty("notice", "この情報を取り消します。");
            JmaBulletin cancelled = special(frame).get(0);
            assertEquals("取消 この情報を取り消します。", cancelled.render("%action% %notice%"));
            assertEquals("この情報を取り消します。||", cancelled.render("%notice_summary%|%text_summary%|%next_summary%"));
            assertFalse(cancelled.prominent());
            lastCancellation = cancelled;
        }
        assertTrue(special(older).isEmpty());
        assertTrue(lastCancellation.isCurrent());
        tracker.connectionChanged(false);
        assertFalse(lastCancellation.isCurrent());
        tracker.connectionChanged(true);
        reports.get(0).getAsJsonObject().addProperty("time", clock.now.plusSeconds(20).toString());
        assertTrue(special(frame).isEmpty());
        assertTrue(specialInfo().contains("取消"));
    }

    @Test
    void nankaiCategoryInOfficialTitleAloneStillDistinguishesAttentionAndCorrection() {
        assertTrue(special(WolfxFixtures.recordedReport("jma_special_eq", "jma_special_eq")).isEmpty());
        JsonObject frame = WolfxFixtures.recordedReport("jma_special_eq_backfill", "jma_special_eq");
        JsonObject report = frame.getAsJsonArray("reports").get(0).getAsJsonObject();
        report.remove("label");
        report.addProperty("time", clock.now.toString());
        JmaBulletin notice = special(frame).get(0);
        assertTrue(notice.prominent());
        assertEquals("§6南海トラフ臨時情報|巨大地震注意",
                notice.render("%status_color%%screen_title%|%screen_subtitle%"));
        String headline = "南海トラフ地震臨時情報（巨大地震注意）";
        assertEquals(headline, notice.render("%report_title%"));
        assertEquals(headline + "　発表　2026-12-07 18:00:00", notice.render("%headline%　%action%　%report_time%"));

        report.addProperty("status", "corrected");
        JmaBulletin correction = special(frame).get(0);
        assertTrue(correction.prominent());
        assertEquals("巨大地震注意　訂正", correction.render("%screen_subtitle%"));
        assertTrue(specialInfo().contains(headline + "　訂正　2026-12-07 18:00:00 JST"));
        report.addProperty("status", "cancelled");
        assertFalse(special(frame).get(0).prominent());
        assertTrue(tracker.information(NotificationSource.JMA_SPECIAL_EQ, FORMAT, "VYSE50", Language.JA)
                .contains(headline + "　取消"));
    }

    @Test
    void liveSpecialRevisionsOfTheSeededReportRemainVisibleWithoutANewTimestamp() {
        JsonObject frame = WolfxFixtures.recordedReport("jma_special_eq", "jma_special_eq");
        JsonObject report = frame.getAsJsonArray("reports").get(0).getAsJsonObject();
        assertTrue(special(frame).isEmpty());

        // A future-dated cache entry must not displace the known publication or block its revision.
        JsonObject future = frame.deepCopy();
        future.getAsJsonArray("reports").get(0).getAsJsonObject().addProperty("time", "2099-01-01T00:00:00Z");
        assertTrue(special(future).isEmpty());
        assertFalse(specialInfo().contains("2099"));

        report.addProperty("status", "corrected");
        assertEquals("訂正", special(frame).get(0).render("%action%"));
        report.addProperty("status", "cancelled");
        assertEquals("取消", special(frame).get(0).render("%action%"));
        assertTrue(special(frame).isEmpty());
    }

    @Test
    void reconnectComparesProductRevisionsAndCachesOlderBackfillSilently() {
        JsonObject frame = WolfxFixtures.recordedReport("jma_special_eq_backfill", "jma_special_eq");
        JsonArray reports = frame.getAsJsonArray("reports");
        JsonObject temporary = reports.get(0).getAsJsonObject();
        JsonObject explanation = reports.get(1).getAsJsonObject();
        JsonObject hokkaido = reports.remove(2).getAsJsonObject();
        clock.now = Instant.parse("2026-12-07T07:59:00Z");
        temporary.addProperty("time", clock.now.minusSeconds(600).toString());
        tracker.connectionChanged(false);
        tracker.connectionChanged(true);
        assertTrue(special(frame).isEmpty()); // No snapshot was ever received on the first socket.

        clock.now = clock.now.plusSeconds(120);
        assertTrue(special(frame).isEmpty()); // VYSE52 is absent after the historical monthly report's issue time.
        tracker.connectionChanged(false);
        clock.now = clock.now.plusSeconds(30);
        temporary.addProperty("status", "corrected"); // This revision retains its original issue time.
        explanation.addProperty("status", "cancelled");
        explanation.addProperty("issuedAt", clock.now.toString());
        hokkaido.addProperty("time", clock.now.toString().replace("Z", "+00:00"));
        reports.add(hokkaido); // A product first published during the outage.
        JsonObject monthly = WolfxFixtures.recordedReport("jma_special_eq", "jma_special_eq");
        reports.add(monthly.getAsJsonArray("reports").get(0));
        JsonObject missed = frame.deepCopy();

        clock.now = clock.now.plusSeconds(60);
        tracker.connectionChanged(true);
        assertTrue(special(new JsonObject()).isEmpty());
        JsonObject unusable = new JsonObject();
        JsonArray entries = new JsonArray();
        entries.add(new JsonObject());
        unusable.add("reports", entries);
        assertTrue(special(unusable).isEmpty());
        tracker.connectionChanged(false); // A failed resync must preserve the original comparison point.
        clock.now = clock.now.plusSeconds(60);
        tracker.connectionChanged(true);
        List<JmaBulletin> changes = special(frame);
        assertEquals(3, changes.size());
        assertEquals("VYSE50 訂正", changes.get(0).render("%product% %action%"));
        assertTrue(changes.get(0).prominent());
        assertEquals("VYSE51 取消", changes.get(1).render("%product% %action%"));
        assertFalse(changes.get(1).prominent());
        assertEquals("VYSE60 発表", changes.get(2).render("%product% %action%"));
        assertTrue(changes.get(2).prominent());
        assertTrue(specialInfo().contains("定例解説"));
        assertTrue(special(frame).isEmpty());

        tracker.connectionChanged(false);
        clock.now = clock.now.plusSeconds(60);
        hokkaido.addProperty("id", "older-missed-publication");
        hokkaido.addProperty("time", clock.now.toString());
        temporary.addProperty("status", "cancelled"); // No independently dated revision during a long outage.
        clock.now = clock.now.plusSeconds(3 * 86400);
        explanation.addProperty("id", "recent-explanation");
        explanation.addProperty("status", "issued");
        explanation.addProperty("time", clock.now.minusSeconds(60).toString());
        explanation.remove("issuedAt");
        tracker.connectionChanged(true);
        List<JmaBulletin> afterLongOutage = special(frame);
        assertEquals(1, afterLongOutage.size());
        assertEquals("VYSE51 発表", afterLongOutage.get(0).render("%product% %action%"));
        assertTrue(tracker.information(NotificationSource.JMA_SPECIAL_EQ, FORMAT, "VYSE60", Language.JA)
                .contains("older-missed-publication"));
        assertTrue(special(missed).isEmpty());
        tracker.connectionChanged(false);
        tracker.connectionChanged(true);
        assertTrue(special(frame).isEmpty());
    }

    private JsonObject tsunami(String name) {
        JsonObject frame = WolfxFixtures.recordedReport("jma_tsunami/" + name, "jma_tsunami");
        if (frame.get("trusted").getAsBoolean()) frame.addProperty("validUntil", clock.now.plusSeconds(90).toString());
        return frame;
    }

    private JsonObject next(String name, int minutes) {
        JsonObject frame = tsunami(name);
        JsonObject report = frame.getAsJsonObject("report");
        report.addProperty("time", clock.now.minusSeconds(3600).plusSeconds(60L * minutes).toString());
        report.remove("issuedAt");
        return frame;
    }

    private List<JmaBulletin> send(JsonObject data) { return tracker.tsunami(data, true, FORMAT); }
    private List<JmaBulletin> special(JsonObject data) { return tracker.special(data, true, FORMAT); }
    private String info() { return tracker.information(NotificationSource.JMA_TSUNAMI, FORMAT, "", Language.JA); }
    private String specialInfo() { return tracker.information(NotificationSource.JMA_SPECIAL_EQ, FORMAT, "", Language.JA); }

    private static final class TestClock extends Clock {
        Instant now = Instant.parse("2026-12-07T09:00:00Z");
        @Override public ZoneId getZone() { return ZoneOffset.UTC; }
        @Override public Clock withZone(ZoneId zone) { return Clock.fixed(now, zone); }
        @Override public Instant instant() { return now; }
    }
}
