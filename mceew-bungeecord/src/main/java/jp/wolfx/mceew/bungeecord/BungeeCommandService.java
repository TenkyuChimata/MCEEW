package jp.wolfx.mceew.bungeecord;

import java.util.function.Consumer;
import jp.wolfx.mceew.notification.NotificationSource;

interface BungeeCommandService {
    enum TestOutcome {
        DISPATCHED,
        IN_PROGRESS,
        UNAVAILABLE,
        FAILED
    }

    String latestJmaEarthquakeInformation();

    String latestCencEarthquakeInformation();

    String bulletinInformation(NotificationSource source, String product);

    TestOutcome dispatchTest(String sourceKey);

    void requestReload(Consumer<BungeePluginShell.ReloadOutcome> completion);
}
