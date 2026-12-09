package jp.wolfx.mceew.notification;

import java.util.ArrayDeque;
import java.util.concurrent.TimeUnit;
import java.util.function.BiConsumer;
import jp.wolfx.mceew.websocket.WebSocketConnectionManager.DelayScheduler;
import jp.wolfx.mceew.websocket.WebSocketConnectionManager.ScheduledAction;

/** A proxy scheduler may run zero-delay tasks concurrently. Deliver reports in submission order. */
public final class OrderedNotificationQueue implements AutoCloseable {
    private static final int CAPACITY = 256;
    private final ArrayDeque<Runnable> pending = new ArrayDeque<>();
    private final DelayScheduler scheduler;
    private final BiConsumer<String, RuntimeException> logWarning;
    private ScheduledAction scheduled;
    private boolean draining;
    private boolean warnedFull;
    private volatile boolean closed;

    public OrderedNotificationQueue(DelayScheduler scheduler, BiConsumer<String, RuntimeException> logWarning) {
        this.scheduler = scheduler;
        this.logWarning = logWarning;
    }

    public synchronized boolean submit(Runnable delivery) {
        if (closed) return false;
        if (pending.size() >= CAPACITY) {
            if (!warnedFull) {
                warnedFull = true;
                logWarning.accept("MCEEW notification delivery is overloaded. New notifications are being dropped.", null);
            }
            return false;
        }
        pending.addLast(delivery);
        if (draining) return true;
        draining = true;
        try {
            ScheduledAction handle = scheduler.schedule(this::drain, 0, TimeUnit.NANOSECONDS);
            if (draining) scheduled = handle;
            return true;
        } catch (RuntimeException error) {
            pending.clear();
            draining = false;
            logWarning.accept("MCEEW could not schedule notification delivery.", error);
            return false;
        }
    }

    private void drain() {
        while (true) {
            Runnable next;
            synchronized (this) {
                scheduled = null;
                next = pending.pollFirst();
                if (next == null) {
                    draining = false;
                    warnedFull = false;
                    return;
                }
            }
            try {
                next.run();
            } catch (RuntimeException error) {
                logWarning.accept("MCEEW notification delivery failed.", error);
            }
        }
    }

    public boolean isClosed() {
        return closed;
    }

    @Override
    public synchronized void close() {
        closed = true;
        pending.clear();
        if (scheduled != null) {
            scheduled.cancel();
            scheduled = null;
        }
    }
}
