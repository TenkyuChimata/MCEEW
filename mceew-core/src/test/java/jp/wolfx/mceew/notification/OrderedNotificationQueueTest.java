package jp.wolfx.mceew.notification;

import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.fail;

class OrderedNotificationQueueTest {
    @Test
    void backlogDrainsInOrderAndAcceptsNewWorkFromAnActiveDelivery() {
        List<Runnable> workers = new ArrayList<>();
        List<String> warnings = new ArrayList<>();
        List<Integer> delivered = new ArrayList<>();
        OrderedNotificationQueue queue = new OrderedNotificationQueue((task, delay, unit) -> {
            workers.add(task);
            return () -> workers.remove(task);
        }, (message, error) -> warnings.add(message));

        queue.submit(() -> {
            delivered.add(0);
            assertTrue(queue.submit(() -> delivered.add(256)));
        });
        for (int serial = 1; serial < 256; serial++) {
            int report = serial;
            assertTrue(queue.submit(() -> delivered.add(report)));
        }
        assertFalse(queue.submit(() -> fail("overloaded")));
        assertFalse(queue.submit(() -> fail("overloaded")));
        assertEquals(1, warnings.size());

        workers.remove(0).run();
        assertTrue(workers.isEmpty());
        assertEquals(257, delivered.size());
        for (int serial = 0; serial < delivered.size(); serial++) {
            assertEquals(serial, delivered.get(serial));
        }

        assertTrue(queue.submit(() -> fail("closed")));
        queue.close();
        assertTrue(workers.isEmpty());
        assertFalse(queue.submit(() -> fail("closed")));
    }
}
