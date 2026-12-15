package jp.wolfx.mceew.notification;

import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;

/** Owns the bars for each connected player, ordered by the last accepted update. */
public final class BossBarManager<P, B> implements AutoCloseable {
    public interface Platform<P, B> {
        B show(P player, BossBarNotice notice);
        void update(B bar, BossBarNotice notice);
        void hide(P player, B bar);
        /** Execute on the player's scheduler and return a cancellation handle. */
        Runnable schedule(P player, int seconds, Runnable task);
    }

    private static final class Entry<B> {
        final B bar;
        final BossBarNotice notice;
        Runnable cancel;

        Entry(B bar, BossBarNotice notice) {
            this.bar = bar;
            this.notice = notice;
        }
    }

    private final int durationSeconds;
    private final int maxPerPlayer;
    private final Platform<P, B> platform;
    // A reconnect must never inherit timers or bars from the previous session.
    private final Map<P, Map<String, Entry<B>>> players = new IdentityHashMap<>();
    private boolean closed;

    public BossBarManager(int durationSeconds, int maxPerPlayer, Platform<P, B> platform) {
        this.durationSeconds = durationSeconds;
        this.maxPerPlayer = maxPerPlayer;
        this.platform = platform;
    }

    public synchronized void accept(P player, BossBarNotice notice) {
        if (closed || notice == null) return;
        Map<String, Entry<B>> bars = players.get(player);
        Entry<B> previous = bars == null ? null : bars.get(notice.key());
        if (previous != null && notice.earlierThan(previous.notice)) return;
        if (notice.withdraws()) {
            remove(player, notice);
            return;
        }

        if (bars == null) bars = new LinkedHashMap<>();
        B bar;
        if (previous != null) {
            bar = previous.bar;
            platform.update(bar, notice);
            previous.cancel.run();
            bars.remove(notice.key());
        } else {
            if (bars.size() >= maxPerPlayer) {
                // Test commands and drills must not evict a real earthquake.
                Entry<B> victim = bars.values().stream().filter(e -> e.notice.simulated()).findFirst().orElse(null);
                if (victim == null && notice.simulated()) return;
                if (victim == null) victim = bars.values().iterator().next();
                remove(player, victim.notice);
            }
            bar = platform.show(player, notice);
        }

        Entry<B> current = new Entry<>(bar, notice);
        try {
            current.cancel = platform.schedule(player, durationSeconds, () -> expire(player, current));
        } catch (RuntimeException error) {
            if (bars.isEmpty()) players.remove(player);
            platform.hide(player, bar);
            throw error;
        }
        bars.put(notice.key(), current);
        players.put(player, bars);
    }

    private synchronized void expire(P player, Entry<B> entry) {
        Map<String, Entry<B>> bars = players.get(player);
        // Cancellation may race with an already queued expiry, even on the player thread.
        if (bars != null && bars.remove(entry.notice.key(), entry)) {
            if (bars.isEmpty()) players.remove(player);
            platform.hide(player, entry.bar);
        }
    }

    public synchronized void remove(P player, BossBarNotice notice) {
        Map<String, Entry<B>> bars = players.get(player);
        if (bars == null || notice == null) return;
        Entry<B> entry = bars.get(notice.key());
        if (entry != null && !notice.earlierThan(entry.notice)) {
            entry.cancel.run();
            expire(player, entry);
        }
    }

    /** An update may change the eligible audience, e.g. JMA forecast to warning. */
    public synchronized void retain(BossBarNotice notice, Set<P> allowed) {
        if (notice == null) return;
        for (P player : new ArrayList<>(players.keySet())) {
            if (!allowed.contains(player)) remove(player, notice);
        }
    }

    public synchronized void clear(P player) {
        Map<String, Entry<B>> bars = players.remove(player);
        if (bars == null) return;
        for (Entry<B> entry : bars.values()) {
            entry.cancel.run();
            platform.hide(player, entry.bar);
        }
    }

    @Override
    public synchronized void close() {
        closed = true;
        new ArrayList<>(players.keySet()).forEach(this::clear);
    }
}
