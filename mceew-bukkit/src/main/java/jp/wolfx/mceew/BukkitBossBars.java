package jp.wolfx.mceew;

import java.util.function.Supplier;
import jp.wolfx.mceew.notification.BossBarManager;
import jp.wolfx.mceew.notification.BossBarNotice;
import jp.wolfx.mceew.scheduler.PlatformScheduler;
import org.bukkit.boss.BarColor;
import org.bukkit.boss.BossBar;
import org.bukkit.entity.Player;

/** Each native bar has a single owner and follows that player's scheduler on Folia. */
final class BukkitBossBars implements BossBarManager.Platform<Player, BossBar> {
    private final PlatformScheduler scheduler;
    private final Supplier<BossBar> createBar;
    private final BossBarManager<Player, BossBar> manager;
    private boolean reloading;

    BukkitBossBars(PlatformScheduler scheduler, Supplier<BossBar> createBar, int seconds, int maxPerPlayer) {
        this.scheduler = scheduler;
        this.createBar = createBar;
        manager = new BossBarManager<>(seconds, maxPerPlayer, this);
    }

    void deliver(Player player, BossBarNotice notice, boolean allowed) {
        if (allowed) {
            manager.accept(player, notice);
        } else {
            // A forecast and a subsequent warning may require different permissions.
            manager.remove(player, notice);
        }
    }

    void clear(Player player) {
        manager.clear(player);
    }

    void close(boolean reloading) {
        this.reloading = reloading;
        manager.close();
    }

    @Override
    public BossBar show(Player player, BossBarNotice notice) {
        BossBar bar = createBar.get();
        update(bar, notice);
        bar.addPlayer(player);
        return bar;
    }

    @Override
    public void update(BossBar bar, BossBarNotice notice) {
        bar.setTitle(notice.title());
        bar.setColor(BarColor.valueOf(notice.color().name()));
        bar.setProgress(notice.progress());
    }

    @Override
    public void hide(Player player, BossBar bar) {
        // A reload command can originate in any region. Shutdown cannot schedule more work.
        if (reloading && scheduler.isFolia()) {
            scheduler.runPlayerDelayed(player, bar::removeAll, 1L);
        } else {
            bar.removeAll();
        }
    }

    @Override
    public Runnable schedule(Player player, int seconds, Runnable task) {
        return scheduler.runPlayerDelayed(player, task, seconds * 20L)::cancel;
    }
}
