package jp.wolfx.mceew.i18n;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.FileAlreadyExistsException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Both proxy editions use the same version-one document layout and file update policy. */
public final class ProxyConfigFile {
    private static final Pattern VERSION_LINE = Pattern.compile(
            "platform_config_version:[ \\t]+1[ \\t]*(?:#[^\\r\\n]*)?\\R");

    private ProxyConfigFile() {
    }

    public static String defaults(ClassLoader loader) throws IOException {
        try (InputStream input = loader.getResourceAsStream("config.yml")) {
            if (input == null) throw new IOException("Bundled config.yml is missing");
            return new String(input.readAllBytes(), StandardCharsets.UTF_8);
        }
    }

    public static String readOrCreate(Path path, String defaults) throws IOException {
        Files.createDirectories(path.getParent());
        if (Files.notExists(path)) create(path, defaults);
        if (!Files.isRegularFile(path)) throw new IOException("Not a regular file: " + path);
        return Files.readString(path);
    }

    private static void create(Path path, String defaults) throws IOException {
        Path temporary = Files.createTempFile(path.getParent(), "config.yml.", ".tmp");
        try {
            Files.writeString(temporary, new ConfigComments().localize(defaults, Language.resolve("auto")));
            Files.move(temporary, path);
        } catch (FileAlreadyExistsException ignored) {
            // Another initializer created the file first. Load its complete document.
        } finally {
            Files.deleteIfExists(temporary);
        }
    }

    /** Insert the required key at the root mapping, preserving directives and document markers. */
    public static String addLanguage(String yaml, int firstKeyIndex, int column, boolean flow) {
        int start = yaml.offsetByCodePoints(0, firstKeyIndex);
        if (flow) return yaml.substring(0, start) + "language: auto, " + yaml.substring(start);
        String newline = yaml.contains("\r\n") ? "\r\n" : "\n";
        String indent = " ".repeat(column);
        String setting = "# " + ConfigComments.comment(Language.EN, "language") + newline + indent
                + "# " + ConfigComments.comment(Language.EN, "language.scope") + newline + indent
                + "language: auto" + newline;
        // Keep the version warning next to its key in released files.
        Matcher version = VERSION_LINE.matcher(yaml).region(start, yaml.length());
        if (version.lookingAt()) {
            return yaml.substring(0, version.end()) + newline + indent + setting + yaml.substring(version.end());
        }
        return yaml.substring(0, start) + setting + newline + indent + yaml.substring(start);
    }

    public static void update(Path path, String original, String updated) throws IOException {
        if (updated.equals(original)) return;
        Path target = path.toRealPath();
        Path temporary = Files.createTempFile(target.getParent(), "config.yml.", ".tmp");
        try {
            Files.writeString(temporary, updated);
            if (!original.equals(Files.readString(target))) {
                throw new IOException("config.yml changed while loading");
            }
            try {
                Files.move(temporary, target, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
            } catch (AtomicMoveNotSupportedException ignored) {
                Files.move(temporary, target, StandardCopyOption.REPLACE_EXISTING);
            }
        } finally {
            Files.deleteIfExists(temporary);
        }
    }
}
