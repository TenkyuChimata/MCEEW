package jp.wolfx.mceew;

import jp.wolfx.mceew.scheduler.PlatformScheduler;
import jp.wolfx.mceew.websocket.WebSocketConnectionManager;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.plugin.java.JavaPlugin;
import org.bstats.bukkit.Metrics;

import javax.naming.directory.Attribute;
import javax.naming.directory.Attributes;
import javax.naming.directory.DirContext;
import javax.naming.directory.InitialDirContext;
import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.util.Hashtable;
import java.util.concurrent.TimeUnit;
import java.util.logging.Level;

public final class MCEEW extends JavaPlugin {
    private static final HttpClient client = HttpClient.newHttpClient();

    private String version;
    private PlatformScheduler platformScheduler;
    private WebSocketConnectionManager webSocketManager;
    private Metrics metrics;
    private final EarthquakeInfoCache earthquakeInfoCache = new EarthquakeInfoCache();
    private BukkitMceewRuntime runtime;
    private BukkitNotificationDispatcher notificationDispatcher;
    private BukkitMceewCommand commandHandler;

    @Override
    public void onEnable() {
        version = getDescription().getVersion();
        platformScheduler = PlatformScheduler.create(this);
        notificationDispatcher = new BukkitNotificationDispatcher(platformScheduler, getLogger());
        getServer().getPluginManager().registerEvents(notificationDispatcher, this);
        runtime = new BukkitMceewRuntime(earthquakeInfoCache, notificationDispatcher);
        ConfigManager configManager = ConfigManager.forPlugin(this);
        WebSocketConnectionManager.DelayScheduler delays = (task, delay, unit) ->
                platformScheduler.runAsyncDelayed(task, delay, unit)::cancel;
        runtime.monitorTsunamiDeadlines(delays);
        webSocketManager = new WebSocketConnectionManager(
                listener -> client.newWebSocketBuilder()
                        .buildAsync(URI.create("wss://ws-api.wolfx.jp/all_eew"), listener),
                delays,
                runtime::handleWebSocketMessage,
                runtime::connectionChanged,
                getLogger(),
                5,
                TimeUnit.SECONDS
        );
        BukkitConfigurationReloader configurationReloader = new BukkitConfigurationReloader(
                configManager::prepareConfig,
                this::reloadConfig,
                () -> runtime.applyConfiguration(getConfig()),
                getLogger());
        commandHandler = new BukkitMceewCommand(
                version, runtime, configurationReloader, webSocketManager::restart);
        if (!configurationReloader.prepareAndApply()) {
            throw new IllegalStateException("Unable to prepare MCEEW configuration");
        }
        getLogger().info(platformScheduler.isFolia()
                ? "Using Folia API for scheduler."
                : "Using Bukkit API for scheduler.");
        webSocketManager.start();
        platformScheduler.runAsync(this::updater);
        try {
            metrics = new Metrics(this, 17261);
        } catch (RuntimeException error) {
            getLogger().log(Level.WARNING, "Unable to initialize bStats metrics.", error);
        }
    }

    private String fetchVersionFromDnsTxt() throws Exception {
        Hashtable<String, String> env = new Hashtable<>();
        env.put("java.naming.factory.initial", "com.sun.jndi.dns.DnsContextFactory");
        DirContext ctx = new InitialDirContext(env);

        Attributes attrs;
        try {
            attrs = ctx.getAttributes("mceew.wolfx.jp", new String[]{"TXT"});
        } finally {
            ctx.close();
        }
        Attribute txt = attrs.get("TXT");
        if (txt == null || txt.size() == 0) return null;

        for (int i = 0; i < txt.size(); i++) {
            String record = String.valueOf(txt.get(i));

            record = record.replace("\"", "").trim();

            int idx = record.indexOf("version=");
            if (idx >= 0) {
                String v = record.substring(idx + "version=".length()).trim();

                int cut = v.indexOf(' ');
                if (cut > 0) v = v.substring(0, cut);
                cut = v.indexOf(';');
                if (cut > 0) v = v.substring(0, cut);

                v = v.replaceAll("[^0-9.]", "");
                return v;
            }
        }
        return null;
    }

    private int compareSemver(String a, String b) {
        int[] av = parseSemver(a);
        int[] bv = parseSemver(b);

        int n = Math.max(av.length, bv.length);
        for (int i = 0; i < n; i++) {
            int ai = i < av.length ? av[i] : 0;
            int bi = i < bv.length ? bv[i] : 0;
            if (ai != bi) return Integer.compare(ai, bi);
        }
        return 0;
    }

    private int[] parseSemver(String v) {
        if (v == null) return new int[]{0, 0, 0};
        v = v.trim();

        v = v.replaceAll("[^0-9.]", "");
        if (v.isEmpty()) return new int[]{0, 0, 0};

        String[] parts = v.split("\\.");
        int[] out = new int[parts.length];
        for (int i = 0; i < parts.length; i++) {
            try {
                out[i] = Integer.parseInt(parts[i].isEmpty() ? "0" : parts[i]);
            } catch (NumberFormatException e) {
                out[i] = 0;
            }
        }
        return out;
    }

    private void updater() {
        try {
            String apiVersion = fetchVersionFromDnsTxt();
            if (apiVersion == null || apiVersion.isBlank()) {
                throw new IOException("Empty version from DNS TXT");
            }

            String localVersion = version.replaceAll("-b.*", "");

            int cmp = compareSemver(apiVersion, localVersion);

            if (cmp > 0) {
                getLogger().warning("New plugin version v" + apiVersion
                        + " detected, Please download a new version from https://www.spigotmc.org/resources/mceew-earthquake-early-warning.104549/");
            } else {
                getLogger().info("Plugin is up to date. Current version: v" + version);
            }

        } catch (Exception e) {
            getLogger().warning("Failed to check for plugin updates via DNS TXT.");
            getLogger().warning(String.valueOf(e));
        }
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        return commandHandler.execute(sender, args);
    }

    @Override
    public void onDisable() {
        if (webSocketManager != null) {
            webSocketManager.stop();
            runtime.stopTsunamiDeadlines();
        }
        if (platformScheduler != null) {
            notificationDispatcher.close();
            platformScheduler.cancelTasks();
        }
        if (metrics != null) {
            metrics.shutdown();
            metrics = null;
        }
    }
}
