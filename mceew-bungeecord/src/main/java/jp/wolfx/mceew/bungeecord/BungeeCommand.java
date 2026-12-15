package jp.wolfx.mceew.bungeecord;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.logging.Level;
import java.util.logging.Logger;
import jp.wolfx.mceew.i18n.CommandHelp;
import jp.wolfx.mceew.i18n.Language;
import jp.wolfx.mceew.jma.JmaBulletin;
import net.md_5.bungee.api.CommandSender;
import net.md_5.bungee.api.chat.TextComponent;
import net.md_5.bungee.api.plugin.Command;
import net.md_5.bungee.api.plugin.TabExecutor;

final class BungeeCommand extends Command implements TabExecutor {
    private static final List<String> INFO_SOURCES = List.of("jma", "cenc", "tsunami", "special");
    private static final List<String> TEST_SOURCES =
            List.of("forecast", "alert", "sc", "fj", "cwa", "cenc", "cq", "tsunami", "special");

    private final BungeeCommandService service;
    private final String version;
    private final Logger logger;

    BungeeCommand(BungeeCommandService service, String version, Logger logger) {
        super("eew", null, "mceew");
        this.service = Objects.requireNonNull(service, "service");
        this.version = Objects.requireNonNull(version, "version");
        this.logger = Objects.requireNonNull(logger, "logger");
    }

    @Override
    public void execute(CommandSender sender, String[] arguments) {
        Objects.requireNonNull(sender, "sender");
        Objects.requireNonNull(arguments, "arguments");
        try {
            executeSafely(sender, arguments);
        } catch (RuntimeException error) {
            logger.log(Level.SEVERE, "MCEEW BungeeCord command execution failed.", error);
            send(sender, service.language().text("command.failed"));
        }
    }

    private void executeSafely(CommandSender sender, String[] arguments) {
        if (arguments.length == 0) {
            showRoot(sender);
            return;
        }
        switch (arguments[0].toLowerCase(Locale.ROOT)) {
            case "info":
                executeInfo(sender, arguments);
                break;
            case "test":
                executeTest(sender, arguments);
                break;
            case "reload":
                if (arguments.length == 1) {
                    executeReload(sender);
                } else {
                    send(sender, service.language().text("command.usage", "/eew reload"));
                }
                break;
            default:
                send(sender, service.language().text("command.unknown"));
                break;
        }
    }

    private void showRoot(CommandSender sender) {
        Language language = service.language();
        send(sender, language.text("command.version", version));
        send(sender, language.text("command.platform", "BungeeCord / Waterfall"));
        CommandHelp.PUBLIC.send(language, message -> send(sender, message));
        if (hasAdminPermission(sender)) {
            CommandHelp.ADMIN.send(language, message -> send(sender, message));
        }
    }

    private void executeInfo(CommandSender sender, String[] arguments) {
        if (arguments.length != 2 && !(arguments.length == 3 && "special".equalsIgnoreCase(arguments[1]))) {
            showInfoUsage(sender);
            return;
        }
        String information;
        if ("jma".equalsIgnoreCase(arguments[1])) {
            information = service.latestJmaEarthquakeInformation();
        } else if ("cenc".equalsIgnoreCase(arguments[1])) {
            information = service.latestCencEarthquakeInformation();
        } else if (JmaBulletin.commandSource(arguments[1]) != null) {
            information = service.bulletinInformation(JmaBulletin.commandSource(arguments[1]),
                    arguments.length == 3 ? arguments[2] : "");
        } else {
            showInfoUsage(sender);
            return;
        }
        send(sender, information == null ? service.language().text("bungee.unavailable") : information);
    }

    private void showInfoUsage(CommandSender sender) {
        CommandHelp.INFO.send(service.language(), message -> send(sender, message));
    }

    private void executeTest(CommandSender sender, String[] arguments) {
        if (!hasAdminPermission(sender)) {
            send(sender, service.language().text("command.denied"));
            return;
        }
        if (arguments.length != 2) {
            showTestUsage(sender);
            return;
        }
        String source = arguments[1].toLowerCase(Locale.ROOT);
        if (!TEST_SOURCES.contains(source)) {
            showTestUsage(sender);
            return;
        }
        switch (service.dispatchTest(source)) {
            case DISPATCHED:
                break;
            case IN_PROGRESS:
                send(sender, service.language().text("test.busy"));
                break;
            case UNAVAILABLE:
                send(sender, service.language().text("bungee.unavailable"));
                break;
            case FAILED:
                send(sender, service.language().text("test.failed"));
                break;
            default:
                throw new IllegalStateException("Unhandled test outcome");
        }
    }

    private void showTestUsage(CommandSender sender) {
        CommandHelp.TEST.send(service.language(), message -> send(sender, message));
    }

    private void executeReload(CommandSender sender) {
        if (!hasAdminPermission(sender)) {
            send(sender, service.language().text("command.denied"));
            return;
        }
        service.requestReload(outcome -> {
            switch (outcome) {
                case SUCCESS:
                    send(sender, service.language().text("reload.success"));
                    break;
                case IN_PROGRESS:
                    send(sender, service.language().text("reload.busy"));
                    break;
                case INVALID_CONFIG:
                    send(sender, service.language().text("reload.invalid"));
                    break;
                case RUNTIME_FAILED:
                    send(sender, service.language().text("reload.activationFailed"));
                    break;
                case FAILED:
                    send(sender, service.language().text("reload.failed"));
                    break;
                case UNAVAILABLE:
                    send(sender, service.language().text("bungee.unavailable"));
                    break;
                default:
                    throw new IllegalStateException("Unhandled reload outcome: " + outcome);
            }
        });
    }

    @Override
    public Iterable<String> onTabComplete(CommandSender sender, String[] arguments) {
        Objects.requireNonNull(sender, "sender");
        Objects.requireNonNull(arguments, "arguments");
        try {
            if (arguments.length == 0) {
                return firstLevelSuggestions(sender, "");
            }
            if (arguments.length == 1) {
                return firstLevelSuggestions(sender, arguments[0]);
            }
            if (arguments.length == 3 && "info".equalsIgnoreCase(arguments[0]) && "special".equalsIgnoreCase(arguments[1])) {
            return matching(JmaBulletin.SPECIAL_PRODUCTS, arguments[2]);
        }
        if (arguments.length == 2 && "info".equalsIgnoreCase(arguments[0])) {
                return matching(INFO_SOURCES, arguments[1]);
            }
            if (arguments.length == 2 && "test".equalsIgnoreCase(arguments[0])
                    && hasAdminPermission(sender)) {
                return matching(TEST_SOURCES, arguments[1]);
            }
            return List.of();
        } catch (RuntimeException error) {
            logger.log(Level.WARNING,
                    "MCEEW BungeeCord tab completion failed.", error);
            return List.of();
        }
    }

    private List<String> firstLevelSuggestions(CommandSender sender, String prefix) {
        List<String> candidates = new ArrayList<>();
        candidates.add("info");
        if (hasAdminPermission(sender)) {
            candidates.addAll(Arrays.asList("test", "reload"));
        }
        return matching(candidates, prefix);
    }

    private boolean hasAdminPermission(CommandSender sender) {
        try {
            return sender.hasPermission(BungeePermissions.ADMIN);
        } catch (RuntimeException error) {
            logger.log(Level.WARNING,
                    "MCEEW BungeeCord could not evaluate an administrative permission.", error);
            return false;
        }
    }

    private static List<String> matching(List<String> candidates, String prefix) {
        String normalized = prefix.toLowerCase(Locale.ROOT);
        List<String> matches = new ArrayList<>();
        for (String candidate : candidates) {
            if (candidate.toLowerCase(Locale.ROOT).startsWith(normalized)) {
                matches.add(candidate);
            }
        }
        return List.copyOf(matches);
    }

    private void send(CommandSender sender, String legacy) {
        try {
            sender.sendMessage(TextComponent.fromLegacy(legacy));
        } catch (RuntimeException error) {
            logger.log(Level.WARNING,
                    "MCEEW BungeeCord could not send a command response.", error);
        }
    }
}
