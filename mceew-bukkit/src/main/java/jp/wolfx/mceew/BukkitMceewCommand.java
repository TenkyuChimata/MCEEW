package jp.wolfx.mceew;

import jp.wolfx.mceew.i18n.CommandHelp;
import jp.wolfx.mceew.i18n.Language;
import jp.wolfx.mceew.jma.JmaBulletin;
import jp.wolfx.mceew.notification.EewExample;
import jp.wolfx.mceew.notification.NotificationSource;
import org.bukkit.command.CommandSender;

import java.util.Objects;

/** Implements the existing Bukkit command behavior without requiring a JavaPlugin instance. */
final class BukkitMceewCommand {
    private final String version;
    private final BukkitMceewRuntime runtime;
    private final BukkitConfigurationReloader configurationReloader;
    private final Runnable restartWebSocket;

    BukkitMceewCommand(
            String version,
            BukkitMceewRuntime runtime,
            BukkitConfigurationReloader configurationReloader,
            Runnable restartWebSocket
    ) {
        this.version = Objects.requireNonNull(version, "version");
        this.runtime = Objects.requireNonNull(runtime, "runtime");
        this.configurationReloader = Objects.requireNonNull(
                configurationReloader, "configurationReloader");
        this.restartWebSocket = Objects.requireNonNull(restartWebSocket, "restartWebSocket");
    }

    boolean execute(CommandSender sender, String[] args) {
        if (args.length == 0) {
            Language language = runtime.language();
            sender.sendMessage(language.text("command.version", version));
            CommandHelp.ROOT.send(language, sender::sendMessage);
            return true;
        } else if (args[0].equalsIgnoreCase("reload") && sender.isOp()) {
            if (!configurationReloader.prepareAndApply()) {
                sender.sendMessage(runtime.language().text("reload.bukkitFailed"));
                return true;
            }
            restartWebSocket.run();
            sender.sendMessage(runtime.language().text("reload.success"));
            return true;
        } else if (args[0].equalsIgnoreCase("info")) {
            if (args.length == 2 || (args.length == 3 && args[1].equalsIgnoreCase("special"))) {
                NotificationSource source = JmaBulletin.commandSource(args[1]);
                if (source != null) {
                    sender.sendMessage(runtime.bulletinInformation(source, args.length == 3 ? args[2] : ""));
                    return true;
                }
                if (args[1].equalsIgnoreCase("jma")) {
                    sender.sendMessage(runtime.earthquakeInfo(false));
                    return true;
                } else if (args[1].equalsIgnoreCase("cenc")) {
                    sender.sendMessage(runtime.earthquakeInfo(true));
                    return true;
                }
            } else {
                CommandHelp.INFO.send(runtime.language(), sender::sendMessage);
                return true;
            }
        } else if (args[0].equalsIgnoreCase("test") && sender.isOp()) {
            if (args.length == 2) {
                NotificationSource source = JmaBulletin.commandSource(args[1]);
                if (source != null) {
                    runtime.deliverBulletin(JmaBulletin.test(source));
                    return true;
                }
                EewExample example = EewExample.forCommand(args[1]);
                if (example != null) {
                    runtime.eewTest(example);
                    return true;
                }
            } else {
                CommandHelp.TEST.send(runtime.language(), sender::sendMessage);
                return true;
            }
        }
        return false;
    }
}
