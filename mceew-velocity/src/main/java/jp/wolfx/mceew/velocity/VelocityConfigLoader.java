package jp.wolfx.mceew.velocity;

import java.io.IOException;
import java.io.StringReader;
import java.nio.file.Path;
import java.time.format.DateTimeFormatter;
import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import jp.wolfx.mceew.format.LegacyTextFormatter;
import jp.wolfx.mceew.format.PreviousMessageDefaults;
import jp.wolfx.mceew.i18n.ConfigComments;
import jp.wolfx.mceew.i18n.Language;
import jp.wolfx.mceew.i18n.ProxyConfigFile;
import jp.wolfx.mceew.message.MinimumIntensity;
import jp.wolfx.mceew.notification.NotificationProfile;
import jp.wolfx.mceew.notification.NotificationSource;
import org.yaml.snakeyaml.DumperOptions.FlowStyle;
import org.yaml.snakeyaml.LoaderOptions;
import org.yaml.snakeyaml.Yaml;
import org.yaml.snakeyaml.constructor.SafeConstructor;
import org.yaml.snakeyaml.events.Event;
import org.yaml.snakeyaml.events.ScalarEvent;
import org.yaml.snakeyaml.nodes.MappingNode;

final class VelocityConfigLoader {
    static final int CURRENT_PLATFORM_CONFIG_VERSION = 1;
    static final String CONFIG_FILE_NAME = "config.yml";

    private final Path dataDirectory;
    private final ClassLoader resourceLoader;

    VelocityConfigLoader(Path dataDirectory) {
        this(dataDirectory, MCEEWVelocity.class.getClassLoader());
    }

    VelocityConfigLoader(Path dataDirectory, ClassLoader resourceLoader) {
        this.dataDirectory = Objects.requireNonNull(dataDirectory, "dataDirectory");
        this.resourceLoader = Objects.requireNonNull(resourceLoader, "resourceLoader");
    }

    VelocityConfigSnapshot load() throws VelocityConfigException {
        return loadSnapshot();
    }

    /** Reads, parses, and validates a complete immutable snapshot without applying it. */
    VelocityConfigSnapshot loadSnapshot() throws VelocityConfigException {
        Path configPath = dataDirectory.resolve(CONFIG_FILE_NAME);
        try {
            String defaults = ProxyConfigFile.defaults(resourceLoader);
            Map<?, ?> bundled = loadMapping(defaults, "Bundled Velocity config");
            if (!"auto".equals(bundled.get("language"))) {
                throw new VelocityConfigException("Bundled language must be auto");
            }
            String original = ProxyConfigFile.readOrCreate(configPath, defaults);
            String description = "Velocity config: " + configPath;
            Map<?, ?> root = loadMapping(original, description);
            String yaml = original;
            // Version 1 also shipped in 2.10.0. Migrate before validating the required key.
            if (!root.containsKey("language") && Integer.valueOf(1).equals(root.get("platform_config_version"))) {
                MappingNode mapping = (MappingNode) new Yaml().compose(new StringReader(original));
                var key = mapping.getValue().get(0).getKeyNode().getStartMark();
                yaml = ProxyConfigFile.addLanguage(original, key.getIndex(), key.getColumn(),
                        mapping.getFlowStyle() == FlowStyle.FLOW);
                root = loadMapping(yaml, description);
            }
            VelocityConfigSnapshot snapshot = parse(root, bundled);
            ConfigComments comments = new ConfigComments();
            for (Event event : new Yaml().parse(new StringReader(yaml))) {
                if (event instanceof ScalarEvent) {
                    comments.protectScalar(event.getStartMark().getLine(), event.getEndMark().getLine(),
                            event.getEndMark().getColumn());
                }
            }
            // 2.10.0 listed only the three original channels. Boss bars also apply on upgrade.
            ProxyConfigFile.update(configPath, original, comments.localize(yaml, snapshot.language(),
                    Map.of("velocity.sound", "velocity.keys", "minimum.channels", "minimum.velocity")));
            return snapshot;
        } catch (VelocityConfigException error) {
            throw error;
        } catch (IOException error) {
            throw new VelocityConfigException("Unable to prepare Velocity config: " + configPath, error);
        }
    }

    private static VelocityConfigSnapshot parse(Map<?, ?> root, Map<?, ?> bundled)
            throws VelocityConfigException {
        rejectLegacyKey(root, "platform-config-version", "platform_config_version");
        Object versionValue = root.get("platform_config_version");
        if (!(versionValue instanceof Integer)) {
            throw new VelocityConfigException("platform_config_version must be an integer");
        }
        int version = (Integer) versionValue;
        if (version != CURRENT_PLATFORM_CONFIG_VERSION) {
            throw new VelocityConfigException("Unsupported platform_config_version " + version
                    + "; expected " + CURRENT_PLATFORM_CONFIG_VERSION);
        }

        Map<?, ?> global = requireMapping(root, "global", "global");
        boolean runtimeEnabled = optionalBoolean(global, "enabled", true, "global.enabled");
        Map<?, ?> sources = optionalMapping(global, "sources", "global.sources");
        rejectLegacyOperationalSourceKeys(sources);
        boolean jmaEnabled = optionalBoolean(
                sources, "enable_jp", true, "global.sources.enable_jp");
        boolean sichuanEnabled = optionalBoolean(
                sources, "enable_sc", true, "global.sources.enable_sc");
        boolean fujianEnabled = optionalBoolean(
                sources, "enable_fj", true, "global.sources.enable_fj");
        boolean cwaEnabled = optionalBoolean(
                sources, "enable_cwa", true, "global.sources.enable_cwa");
        boolean cencEnabled = optionalBoolean(
                sources, "enable_cenceew", true, "global.sources.enable_cenceew");
        boolean chongqingEnabled = optionalBoolean(
                sources, "enable_cq", true, "global.sources.enable_cq");

        VelocityTargetConfig targetConfig = parseTargets(root);
        VelocityNotificationConfig notificationConfig = parseNotifications(
                root, bundled, targetConfig);
        MinimumIntensity minimumIntensity;
        Language language;
        try {
            language = Language.resolve(root.get("language"));
            minimumIntensity = MinimumIntensity.fromConfig(root.get(MinimumIntensity.CONFIG_KEY));
        } catch (IllegalArgumentException error) {
            throw new VelocityConfigException(error.getMessage(), error);
        }
        return new VelocityConfigSnapshot(
                version,
                language,
                runtimeEnabled,
                jmaEnabled,
                sichuanEnabled,
                fujianEnabled,
                cwaEnabled,
                cencEnabled,
                chongqingEnabled,
                optionalBoolean(sources, "enable_jma_tsunami", true, "global.sources.enable_jma_tsunami"),
                optionalBoolean(sources, "enable_jma_special_eq", true, "global.sources.enable_jma_special_eq"),
                notificationConfig, minimumIntensity);
    }

    private static Map<?, ?> loadMapping(String yaml, String description)
            throws VelocityConfigException {
        LoaderOptions options = new LoaderOptions();
        options.setAllowDuplicateKeys(false);
        Object document;
        try {
            document = new Yaml(new SafeConstructor(options)).load(yaml);
        } catch (RuntimeException error) {
            // Invalid YAML tags can also throw NumberFormatException or ClassCastException.
            throw new VelocityConfigException("Malformed " + description, error);
        }
        if (!(document instanceof Map)) {
            throw new VelocityConfigException(description + " root must be a mapping");
        }
        return (Map<?, ?>) document;
    }

    private static VelocityNotificationConfig parseNotifications(
            Map<?, ?> root,
            Map<?, ?> bundled,
            VelocityTargetConfig targets
    ) throws VelocityConfigException {
        Map<?, ?> userNotifications = optionalMapping(root, "notifications", "notifications");
        Map<?, ?> defaultNotifications = requireMapping(
                bundled, "notifications", "bundled notifications");

        rejectLegacyKey(userNotifications, "time-format", "notifications.time_format");
        String timeFormat = optionalStringWithFallback(
                userNotifications,
                defaultNotifications,
                "time_format",
                "notifications.time_format");
        try {
            DateTimeFormatter.ofPattern(timeFormat);
        } catch (IllegalArgumentException error) {
            throw new VelocityConfigException("notifications.time_format is invalid", error);
        }

        Map<?, ?> userDefaults = optionalMapping(
                userNotifications, "defaults", "notifications.defaults");
        Map<?, ?> bundledDefaults = requireMapping(
                defaultNotifications, "defaults", "bundled notifications.defaults");
        rejectLegacyChannelKeys(userDefaults, "notifications.defaults");
        VelocityChannelPolicy channelDefaults = new VelocityChannelPolicy(
                optionalBooleanWithFallback(userDefaults, bundledDefaults, "broadcast",
                        "notifications.defaults.broadcast"),
                optionalBooleanWithFallback(userDefaults, bundledDefaults, "title",
                        "notifications.defaults.title"),
                optionalBooleanWithFallback(userDefaults, bundledDefaults, "alert",
                        "notifications.defaults.alert"),
                optionalBooleanWithFallback(userDefaults, bundledDefaults, "bossbar",
                        "notifications.defaults.bossbar"));
        Map<?, ?> bars = optionalMapping(userNotifications, "bossbar", "notifications.bossbar");
        Map<?, ?> bundledBars = requireMapping(defaultNotifications, "bossbar", "bundled notifications.bossbar");

        Map<?, ?> userSources = optionalMapping(
                userNotifications, "sources", "notifications.sources");
        Map<?, ?> bundledSources = requireMapping(
                defaultNotifications, "sources", "bundled notifications.sources");
        validateSourceKeys(userSources, "notifications.sources");
        Map<NotificationSource, VelocityNotificationConfig.SourceSettings> sourceSettings =
                new EnumMap<>(NotificationSource.class);
        for (Map.Entry<String, NotificationSource> entry
                : VelocityNotificationSources.entries().entrySet()) {
            String key = entry.getKey();
            NotificationSource source = entry.getValue();
            Map<?, ?> userSource = optionalMapping(userSources, key,
                    "notifications.sources." + key);
            Map<?, ?> bundledSource = requireMapping(
                    bundledSources, key, "bundled notifications.sources." + key);
            sourceSettings.put(source, parseSourceSettings(
                    source, key, userSource, bundledSource));
        }

        Map<String, VelocityNotificationConfig.ServerSettings> serverSettings =
                parseServers(root);
        return new VelocityNotificationConfig(
                timeFormat, channelDefaults,
                positiveBarSetting(bars, bundledBars, "duration_seconds"),
                positiveBarSetting(bars, bundledBars, "max_per_player"),
                sourceSettings, serverSettings, targets);
    }

    private static int positiveBarSetting(Map<?, ?> user, Map<?, ?> bundled, String key)
            throws VelocityConfigException {
        Object value = user.containsKey(key) ? user.get(key) : bundled.get(key);
        if (!(value instanceof Integer number) || number < 1) {
            throw new VelocityConfigException("notifications.bossbar." + key + " must be a positive integer");
        }
        return number;
    }

    private static VelocityNotificationConfig.SourceSettings parseSourceSettings(
            NotificationSource source,
            String key,
            Map<?, ?> user,
            Map<?, ?> bundled
    ) throws VelocityConfigException {
        String path = "notifications.sources." + key;
        VelocityChannelOverrides channels = parseSourceOverrides(source, user, path);
        String message = legacy(optionalStringWithFallback(
                user, bundled, "message", path + ".message"));
        if (VelocityNotificationSources.isEarthquakeList(source)) {
            return new VelocityNotificationConfig.SourceSettings(null, message, channels);
        }

        String title = legacy(optionalStringWithFallback(
                user, bundled, "title", path + ".title"));
        String subtitle = legacy(optionalStringWithFallback(
                user, bundled, "subtitle", path + ".subtitle"));
        Map<?, ?> userSound = optionalMapping(
                user, "sound", path + ".sound");
        Map<?, ?> bundledSound = requireMapping(
                bundled, "sound", "bundled notifications.sources." + key + ".sound");
        String soundKey = optionalStringWithFallback(
                userSound, bundledSound, "key", path + ".sound.key");
        double volume = optionalNumberWithFallback(
                userSound, bundledSound, "volume", path + ".sound.volume");
        double pitch = optionalNumberWithFallback(
                userSound, bundledSound, "pitch", path + ".sound.pitch");
        return new VelocityNotificationConfig.SourceSettings(
                new NotificationProfile(message, title, subtitle, soundKey, volume, pitch),
                null,
                channels);
    }

    private static VelocityChannelOverrides parseSourceOverrides(
            NotificationSource source,
            Map<?, ?> user,
            String path
    ) throws VelocityConfigException {
        if (!VelocityNotificationSources.isEarthquakeList(source)) {
            return parseOverrides(optionalMapping(user, "channels", path + ".channels"),
                    path + ".channels");
        }
        if (user.containsKey("channels")) {
            throw new VelocityConfigException(
                    path + ".channels is not supported; use " + path + ".broadcast or " + path + ".bossbar");
        }
        rejectLegacyChannelKeys(user, path);
        return new VelocityChannelOverrides(
                nullableBoolean(user, "broadcast", path + ".broadcast"), null, null,
                nullableBoolean(user, "bossbar", path + ".bossbar"));
    }

    private static VelocityTargetConfig parseTargets(Map<?, ?> root)
            throws VelocityConfigException {
        Map<?, ?> groupsRaw = requireMapping(root, "groups", "groups");
        Map<String, Set<String>> groups = new LinkedHashMap<>();
        for (Map.Entry<?, ?> entry : groupsRaw.entrySet()) {
            String originalName = stringKey(entry.getKey(), "groups");
            String name = normalizeName(originalName);
            if (groups.containsKey(name)) {
                throw new VelocityConfigException(
                        "Duplicate group name after case normalization: " + originalName);
            }
            groups.put(name, parseNameSet(entry.getValue(), "groups." + originalName));
        }

        Map<?, ?> targets = requireMapping(root, "targets", "targets");
        VelocityTargetConfig.TargetSpec defaultTarget = parseTargetSpec(
                requireMapping(targets, "default", "targets.default"), "targets.default");
        Map<?, ?> sourceTargetsRaw = requireMapping(targets, "sources", "targets.sources");
        validateSourceKeys(sourceTargetsRaw, "targets.sources");
        Map<NotificationSource, VelocityTargetConfig.TargetSpec> sourceTargets =
                new EnumMap<>(NotificationSource.class);
        for (Map.Entry<?, ?> entry : sourceTargetsRaw.entrySet()) {
            String key = stringKey(entry.getKey(), "targets.sources");
            NotificationSource source = VelocityNotificationSources.fromKey(key);
            sourceTargets.put(source, parseTargetSpec(
                    mappingValue(entry.getValue(), "targets.sources." + key),
                    "targets.sources." + key));
        }

        validateTargetGroups(defaultTarget, groups, "targets.default");
        for (Map.Entry<NotificationSource, VelocityTargetConfig.TargetSpec> entry
                : sourceTargets.entrySet()) {
            validateTargetGroups(entry.getValue(), groups,
                    "targets.sources." + VelocityNotificationSources.key(entry.getKey()));
        }
        return new VelocityTargetConfig(defaultTarget, sourceTargets, groups);
    }

    private static VelocityTargetConfig.TargetSpec parseTargetSpec(
            Map<?, ?> raw,
            String path
    ) throws VelocityConfigException {
        Object modeValue = raw.get("mode");
        if (!(modeValue instanceof String)) {
            throw new VelocityConfigException(path + ".mode must be 'all', 'selected', or 'none'");
        }
        VelocityTargetConfig.Mode mode;
        switch (((String) modeValue).toLowerCase(Locale.ROOT)) {
            case "all":
                mode = VelocityTargetConfig.Mode.ALL;
                break;
            case "selected":
                mode = VelocityTargetConfig.Mode.SELECTED;
                break;
            case "none":
                mode = VelocityTargetConfig.Mode.NONE;
                break;
            default:
                throw new VelocityConfigException(
                        path + ".mode must be 'all', 'selected', or 'none'");
        }
        Set<String> servers = optionalNameSet(raw, "servers", path + ".servers");
        Set<String> groups = optionalNameSet(raw, "groups", path + ".groups");
        return new VelocityTargetConfig.TargetSpec(mode, servers, groups);
    }

    private static Map<String, VelocityNotificationConfig.ServerSettings> parseServers(
            Map<?, ?> root
    ) throws VelocityConfigException {
        Map<?, ?> serversRaw = requireMapping(root, "servers", "servers");
        Map<String, VelocityNotificationConfig.ServerSettings> servers = new LinkedHashMap<>();
        for (Map.Entry<?, ?> entry : serversRaw.entrySet()) {
            String originalName = stringKey(entry.getKey(), "servers");
            String name = normalizeName(originalName);
            if (servers.containsKey(name)) {
                throw new VelocityConfigException(
                        "Duplicate server name after case normalization: " + originalName);
            }
            String path = "servers." + originalName;
            Map<?, ?> raw = mappingValue(entry.getValue(), path);
            VelocityChannelOverrides channels = parseOverrides(
                    optionalMapping(raw, "notifications", path + ".notifications"),
                    path + ".notifications");
            Map<?, ?> sources = optionalMapping(raw, "sources", path + ".sources");
            validateSourceKeys(sources, path + ".sources");
            Map<NotificationSource, VelocityChannelOverrides> sourceChannels =
                    new EnumMap<>(NotificationSource.class);
            for (Map.Entry<?, ?> sourceEntry : sources.entrySet()) {
                String sourceKey = stringKey(sourceEntry.getKey(), path + ".sources");
                sourceChannels.put(
                        VelocityNotificationSources.fromKey(sourceKey),
                        parseOverrides(
                                mappingValue(sourceEntry.getValue(), path + ".sources." + sourceKey),
                                path + ".sources." + sourceKey));
            }
            servers.put(name, new VelocityNotificationConfig.ServerSettings(
                    channels, sourceChannels));
        }
        return servers;
    }

    private static VelocityChannelOverrides parseOverrides(Map<?, ?> raw, String path)
            throws VelocityConfigException {
        rejectLegacyChannelKeys(raw, path);
        return new VelocityChannelOverrides(
                nullableBoolean(raw, "broadcast", path + ".broadcast"),
                nullableBoolean(raw, "title", path + ".title"),
                nullableBoolean(raw, "alert", path + ".alert"),
                nullableBoolean(raw, "bossbar", path + ".bossbar"));
    }

    private static void validateSourceKeys(Map<?, ?> raw, String path)
            throws VelocityConfigException {
        for (Object rawKey : raw.keySet()) {
            String key = stringKey(rawKey, path);
            if (VelocityNotificationSources.fromKey(key) == null) {
                if (key.indexOf('-') >= 0) {
                    throw new VelocityConfigException(
                            "Notification source keys under " + path
                                    + " must use lower_snake_case; expected one of "
                                    + VelocityNotificationSources.entries().keySet());
                }
                throw new VelocityConfigException(
                        "Unknown notification source key under " + path + "; expected one of "
                                + VelocityNotificationSources.entries().keySet());
            }
        }
    }

    private static void rejectLegacyOperationalSourceKeys(Map<?, ?> sources)
            throws VelocityConfigException {
        rejectLegacyKey(sources, "jma", "global.sources.enable_jp");
        rejectLegacyKey(sources, "sichuan", "global.sources.enable_sc");
        rejectLegacyKey(sources, "fujian", "global.sources.enable_fj");
        rejectLegacyKey(sources, "cwa", "global.sources.enable_cwa");
        rejectLegacyKey(sources, "cenc", "global.sources.enable_cenceew");
        rejectLegacyKey(sources, "chongqing", "global.sources.enable_cq");
    }

    private static void rejectLegacyChannelKeys(Map<?, ?> raw, String path)
            throws VelocityConfigException {
        rejectLegacyKey(raw, "chat", path + ".broadcast");
        rejectLegacyKey(raw, "sound", path + ".alert");
    }

    private static void rejectLegacyKey(Map<?, ?> raw, String legacyKey, String canonicalPath)
            throws VelocityConfigException {
        if (raw.containsKey(legacyKey)) {
            throw new VelocityConfigException(
                    "Retired Velocity config key is not supported; use " + canonicalPath);
        }
    }

    private static void validateTargetGroups(
            VelocityTargetConfig.TargetSpec target,
            Map<String, Set<String>> groups,
            String path
    ) throws VelocityConfigException {
        for (String group : target.groups()) {
            if (!groups.containsKey(group)) {
                throw new VelocityConfigException(path + " references unknown group: " + group);
            }
        }
    }

    private static Map<?, ?> requireMapping(Map<?, ?> parent, String key, String path)
            throws VelocityConfigException {
        Object value = parent.get(key);
        if (!(value instanceof Map)) {
            throw new VelocityConfigException(path + " must be a mapping");
        }
        return (Map<?, ?>) value;
    }

    private static Map<?, ?> optionalMapping(Map<?, ?> parent, String key, String path)
            throws VelocityConfigException {
        if (!parent.containsKey(key)) {
            return Map.of();
        }
        return mappingValue(parent.get(key), path);
    }

    private static Map<?, ?> mappingValue(Object value, String path)
            throws VelocityConfigException {
        if (!(value instanceof Map)) {
            throw new VelocityConfigException(path + " must be a mapping");
        }
        return (Map<?, ?>) value;
    }

    private static boolean optionalBoolean(
            Map<?, ?> parent, String key, boolean defaultValue, String path)
            throws VelocityConfigException {
        if (!parent.containsKey(key)) {
            return defaultValue;
        }
        Object value = parent.get(key);
        if (!(value instanceof Boolean)) {
            throw new VelocityConfigException(path + " must be a boolean");
        }
        return (Boolean) value;
    }

    private static boolean optionalBooleanWithFallback(
            Map<?, ?> user,
            Map<?, ?> fallback,
            String key,
            String path
    ) throws VelocityConfigException {
        if (user.containsKey(key)) {
            return optionalBoolean(user, key, false, path);
        }
        return optionalBoolean(fallback, key, false, "bundled " + path);
    }

    private static Boolean nullableBoolean(Map<?, ?> parent, String key, String path)
            throws VelocityConfigException {
        if (!parent.containsKey(key)) {
            return null;
        }
        Object value = parent.get(key);
        if (!(value instanceof Boolean)) {
            throw new VelocityConfigException(path + " must be a boolean");
        }
        return (Boolean) value;
    }

    private static String optionalStringWithFallback(
            Map<?, ?> user,
            Map<?, ?> fallback,
            String key,
            String path
    ) throws VelocityConfigException {
        Object value = user.containsKey(key) ? user.get(key) : fallback.get(key);
        if (PreviousMessageDefaults.matches("velocity." + path, value)) value = fallback.get(key);
        if (!(value instanceof String)) {
            throw new VelocityConfigException(path + " must be a string");
        }
        return (String) value;
    }

    private static double optionalNumberWithFallback(
            Map<?, ?> user,
            Map<?, ?> fallback,
            String key,
            String path
    ) throws VelocityConfigException {
        Object value = user.containsKey(key) ? user.get(key) : fallback.get(key);
        if (!(value instanceof Number)) {
            throw new VelocityConfigException(path + " must be a number");
        }
        double number = ((Number) value).doubleValue();
        if (!Double.isFinite(number)) {
            throw new VelocityConfigException(path + " must be finite");
        }
        return number;
    }

    private static Set<String> optionalNameSet(Map<?, ?> parent, String key, String path)
            throws VelocityConfigException {
        if (!parent.containsKey(key)) {
            return Set.of();
        }
        return parseNameSet(parent.get(key), path);
    }

    private static Set<String> parseNameSet(Object value, String path)
            throws VelocityConfigException {
        if (!(value instanceof List)) {
            throw new VelocityConfigException(path + " must be a list of names");
        }
        Set<String> names = new LinkedHashSet<>();
        for (Object item : (List<?>) value) {
            if (!(item instanceof String) || ((String) item).isBlank()) {
                throw new VelocityConfigException(path + " must contain non-empty strings");
            }
            names.add(normalizeName((String) item));
        }
        return names;
    }

    private static String stringKey(Object value, String path) throws VelocityConfigException {
        if (!(value instanceof String) || ((String) value).isBlank()) {
            throw new VelocityConfigException(path + " keys must be non-empty strings");
        }
        return (String) value;
    }

    static String normalizeName(String value) {
        return value.toLowerCase(Locale.ROOT);
    }

    private static String legacy(String value) {
        return LegacyTextFormatter.legacyColors(value);
    }
}
