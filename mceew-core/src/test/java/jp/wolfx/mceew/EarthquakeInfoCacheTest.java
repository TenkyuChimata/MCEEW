package jp.wolfx.mceew;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import org.junit.jupiter.api.Test;

import java.util.concurrent.CountDownLatch;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;

class EarthquakeInfoCacheTest {
    private static final String MD5_A = "aaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaa";
    private static final String MD5_B = "bbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbb";

    @Test
    void firstJmaSnapshotIsStoredWithoutNotification() {
        EarthquakeInfoCache cache = new EarthquakeInfoCache();
        EarthquakeInfoCache.JmaSnapshot snapshot = jma(MD5_A, "first");

        EarthquakeInfoCache.UpdateResult result = cache.updateJma(snapshot);

        assertEquals(EarthquakeInfoCache.UpdateResult.FIRST_VALUE, result);
        assertFalse(result.shouldNotify(true));
        assertSame(snapshot, cache.getJma());
    }

    @Test
    void firstCencSnapshotIsStoredWithoutNotification() {
        EarthquakeInfoCache cache = new EarthquakeInfoCache();
        EarthquakeInfoCache.CencSnapshot snapshot = cenc(MD5_A, "first");

        EarthquakeInfoCache.UpdateResult result = cache.updateCenc(snapshot);

        assertEquals(EarthquakeInfoCache.UpdateResult.FIRST_VALUE, result);
        assertFalse(result.shouldNotify(true));
        assertSame(snapshot, cache.getCenc());
    }

    @Test
    void emptyJmaMd5IsRejectedWithoutReplacingTheCurrentSnapshot() {
        EarthquakeInfoCache cache = new EarthquakeInfoCache();
        EarthquakeInfoCache.JmaSnapshot current = jma(MD5_A, "current");
        cache.updateJma(current);

        assertThrows(IllegalArgumentException.class,
                () -> cache.updateJma(jma(" ", "invalid")));
        assertSame(current, cache.getJma());
    }

    @Test
    void nullCencMd5IsRejectedWithoutReplacingTheCurrentSnapshot() {
        EarthquakeInfoCache cache = new EarthquakeInfoCache();
        EarthquakeInfoCache.CencSnapshot current = cenc(MD5_A, "current");
        cache.updateCenc(current);

        assertThrows(IllegalArgumentException.class,
                () -> cache.updateCenc(cenc(null, "invalid")));
        assertSame(current, cache.getCenc());
    }

    @Test
    void sameJmaMd5ReplayIsUnchangedAndSilent() {
        EarthquakeInfoCache cache = new EarthquakeInfoCache();
        cache.updateJma(jma(MD5_A, "initial"));

        EarthquakeInfoCache.UpdateResult result = cache.updateJma(jma(MD5_A, "replayed"));

        assertEquals(EarthquakeInfoCache.UpdateResult.UNCHANGED, result);
        assertFalse(result.shouldNotify(true));
        assertEquals("replayed", cache.formatJma("%region%"));
    }

    @Test
    void sameCencMd5ReplayIsUnchangedAndSilent() {
        EarthquakeInfoCache cache = new EarthquakeInfoCache();
        cache.updateCenc(cenc(MD5_A, "initial"));

        EarthquakeInfoCache.UpdateResult result = cache.updateCenc(cenc(MD5_A, "replayed"));

        assertEquals(EarthquakeInfoCache.UpdateResult.UNCHANGED, result);
        assertFalse(result.shouldNotify(true));
        assertEquals("replayed", cache.formatCenc("%region%"));
    }

    @Test
    void changedJmaMd5NotifiesExactlyOnce() {
        EarthquakeInfoCache cache = new EarthquakeInfoCache();
        cache.updateJma(jma(MD5_A, "old"));
        AtomicInteger notifications = new AtomicInteger();

        notifyIfChanged(cache.updateJma(jma(MD5_B, "new")), true, notifications);
        notifyIfChanged(cache.updateJma(jma(MD5_B, "duplicate")), true, notifications);

        assertEquals(1, notifications.get());
        assertEquals(MD5_B, cache.getJma().md5);
    }

    @Test
    void changedCencMd5NotifiesExactlyOnce() {
        EarthquakeInfoCache cache = new EarthquakeInfoCache();
        cache.updateCenc(cenc(MD5_A, "old"));
        AtomicInteger notifications = new AtomicInteger();

        notifyIfChanged(cache.updateCenc(cenc(MD5_B, "new")), true, notifications);
        notifyIfChanged(cache.updateCenc(cenc(MD5_B, "duplicate")), true, notifications);

        assertEquals(1, notifications.get());
        assertEquals(MD5_B, cache.getCenc().md5);
    }

    @Test
    void concurrentIdenticalUpdatesProduceAtMostOneChangedResult() throws Exception {
        EarthquakeInfoCache cache = new EarthquakeInfoCache();
        cache.updateJma(jma(MD5_A, "old"));
        cache.updateCenc(cenc(MD5_A, "old"));
        CountDownLatch start = new CountDownLatch(1);
        AtomicInteger jmaChanges = new AtomicInteger();
        AtomicInteger cencChanges = new AtomicInteger();
        AtomicReference<Throwable> failure = new AtomicReference<>();

        Runnable update = () -> {
            await(start, failure);
            if (cache.updateJma(jma(MD5_B, "new")) == EarthquakeInfoCache.UpdateResult.CHANGED) {
                jmaChanges.incrementAndGet();
            }
            if (cache.updateCenc(cenc(MD5_B, "new")) == EarthquakeInfoCache.UpdateResult.CHANGED) {
                cencChanges.incrementAndGet();
            }
        };
        Thread first = new Thread(update);
        Thread second = new Thread(update);
        first.start();
        second.start();
        start.countDown();
        first.join();
        second.join();

        assertEquals(1, jmaChanges.get());
        assertEquals(1, cencChanges.get());
        assertNull(failure.get(), () -> String.valueOf(failure.get()));
    }

    @Test
    void infoReadsCurrentSnapshotsRegardlessOfNotificationSuppression() {
        EarthquakeInfoCache cache = new EarthquakeInfoCache();
        assertEquals(EarthquakeInfoCache.NOT_AVAILABLE, cache.formatJma("unused"));
        assertEquals(EarthquakeInfoCache.NOT_AVAILABLE, cache.formatCenc("unused"));

        cache.updateJma(jma(MD5_A, "jma info"));
        cache.updateCenc(cenc(MD5_A, "cenc info"));
        EarthquakeInfoCache.UpdateResult jma = cache.updateJma(jma(MD5_B, "new jma info"));
        EarthquakeInfoCache.UpdateResult cenc = cache.updateCenc(cenc(MD5_B, "new cenc info"));

        assertEquals(EarthquakeInfoCache.UpdateResult.CHANGED, jma);
        assertEquals(EarthquakeInfoCache.UpdateResult.CHANGED, cenc);
        assertFalse(jma.shouldNotify(false));
        assertFalse(cenc.shouldNotify(false));
        assertEquals("new jma info", cache.formatJma("%region%"));
        assertEquals("new cenc info", cache.formatCenc("%region%"));
    }

    @Test
    void cencEqlistResponseCreatesAnImmediatelyReadableImmutableSnapshot() {
        EarthquakeInfoCache cache = new EarthquakeInfoCache();
        JsonObject response = JsonParser.parseString("{"
                + "\"type\":\"cenc_eqlist\","
                + "\"md5\":\"cccccccccccccccccccccccccccccccc\","
                + "\"No1\":{"
                + "\"type\":\"reviewed\","
                + "\"time\":\"2026-08-09 12:34:56\","
                + "\"location\":\"test region\","
                + "\"magnitude\":\"5.2\","
                + "\"depth\":\"10\","
                + "\"latitude\":\"30.1\","
                + "\"longitude\":\"120.2\","
                + "\"intensity\":\"6\"}}")
                .getAsJsonObject();

        EarthquakeInfoCache.UpdateResult result = cache.updateCenc(
                new EarthquakeInfoCache.CencSnapshot(
                        response, response.getAsJsonObject("No1"), "HH:mm:ss"));

        assertEquals(EarthquakeInfoCache.UpdateResult.FIRST_VALUE, result);
        assertFalse(result.shouldNotify(true));
        assertEquals("正式测定|12:34:56|test region|5.2|10km|30.1|120.2|§26",
                cache.formatCenc(
                        "%flag%|%origin_time%|%region%|%mag%|%depth%|%lat%|%lon%|%shindo%"));
        assertEquals("cccccccccccccccccccccccccccccccc", cache.getCenc().md5);
    }

    @Test
    void immutableJmaAndCencSnapshotsAreSafelyPublishedAcrossThreads() throws Exception {
        EarthquakeInfoCache cache = new EarthquakeInfoCache();
        cache.updateJma(jma(MD5_A, MD5_A));
        cache.updateCenc(cenc(MD5_A, MD5_A));
        CyclicBarrier round = new CyclicBarrier(2);
        ExecutorService writer = Executors.newSingleThreadExecutor();
        try {
            Future<?> updates = writer.submit(() -> {
                for (int i = 0; i < 64; i++) {
                    String value = String.format("%032x", i);
                    round.await(5, TimeUnit.SECONDS);
                    cache.updateJma(jma(value, value));
                    cache.updateCenc(cenc(value, value));
                    round.await(5, TimeUnit.SECONDS);
                }
                return null;
            });
            for (int i = 0; i < 64; i++) {
                round.await(5, TimeUnit.SECONDS);
                // During publication each read may see either complete snapshot.
                assertSnapshot(cache.getJma());
                assertSnapshot(cache.getCenc());
                round.await(5, TimeUnit.SECONDS);
                String expected = String.format("%032x", i);
                assertEquals(expected, cache.getJma().md5);
                assertEquals(expected, cache.getCenc().md5);
            }
            updates.get(5, TimeUnit.SECONDS);
        } finally {
            writer.shutdownNow();
        }
    }

    private static EarthquakeInfoCache.JmaSnapshot jma(String md5, String value) {
        JsonObject data = list(md5, value);
        return new EarthquakeInfoCache.JmaSnapshot(data, data.getAsJsonObject("No1"), "HH:mm:ss");
    }

    private static EarthquakeInfoCache.CencSnapshot cenc(String md5, String value) {
        JsonObject data = list(md5, value);
        return new EarthquakeInfoCache.CencSnapshot(data, data.getAsJsonObject("No1"), "HH:mm:ss");
    }

    private static JsonObject list(String md5, String value) {
        JsonObject data = new JsonObject();
        data.addProperty("md5", md5);
        JsonObject row = new JsonObject();
        for (String key : new String[]{"location", "magnitude", "depth", "latitude", "longitude", "info"}) {
            row.addProperty(key, value);
        }
        row.addProperty("EventID", md5 == null || md5.isBlank() ? "event" : md5);
        data.add("No1", row);
        return data;
    }

    private static void notifyIfChanged(EarthquakeInfoCache.UpdateResult result, boolean enabled,
                                        AtomicInteger notifications) {
        if (result.shouldNotify(enabled)) {
            notifications.incrementAndGet();
        }
    }

    private static void assertSnapshot(EarthquakeInfoCache.Snapshot value) {
        assertEquals(value.md5, value.eventId);
        assertEquals(value.md5, value.region);
        assertEquals(value.md5, value.magnitude);
        assertEquals(value.md5, value.latitude);
        assertEquals(value.md5, value.longitude);
    }

    private static void await(CountDownLatch latch, AtomicReference<Throwable> failure) {
        try {
            latch.await();
        } catch (InterruptedException error) {
            Thread.currentThread().interrupt();
            failure.compareAndSet(null, error);
        }
    }
}
