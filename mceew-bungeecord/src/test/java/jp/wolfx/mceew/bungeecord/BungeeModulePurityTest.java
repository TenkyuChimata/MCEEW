package jp.wolfx.mceew.bungeecord;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;

class BungeeModulePurityTest {
    private static final List<String> PROHIBITED_BYTECODE_REFERENCES = List.of(
            "io/github/waterfallmc/",
            "net/md_5/bungee/protocol/",
            "org/bukkit/",
            "com/velocitypowered/",
            "sun/misc/Unsafe",
            "jdk/internal/misc/Unsafe",
            "sun/reflect/ReflectionFactory",
            "java/lang/reflect/",
            "net/luckperms/",
            "dev/simplix/protocolize/");

    @Test
    void productionBytecodeUsesNoForbiddenPlatformOrInternalApi() throws Exception {
        Path output = Path.of(System.getProperty("mceew.bungeecord.output"));
        try (Stream<Path> files = Files.walk(output.resolve("jp/wolfx/mceew/bungeecord"))) {
            for (Path file : (Iterable<Path>) files.filter(path ->
                    path.toString().endsWith(".class"))::iterator) {
                String bytes = new String(Files.readAllBytes(file), StandardCharsets.ISO_8859_1);
                assertFalse(bytes.replace("org/bstats/bungeecord/Metrics", "").contains("org/bstats/"),
                        file + " references another metrics API or chart");
                assertFalse(bytes.contains("addCustomChart"), file + " registers a custom metrics chart");
                for (String prohibited : PROHIBITED_BYTECODE_REFERENCES) {
                    assertFalse(bytes.contains(prohibited), file + " references " + prohibited);
                }
            }
        }
    }

    @Test
    void existingPlatformAdaptersAreNotCopiedIntoModuleOutput() throws IOException {
        Path output = Path.of(System.getProperty("mceew.bungeecord.output"));
        assertFalse(Files.exists(output.resolve("jp/wolfx/mceew/velocity")));
        assertFalse(Files.exists(output.resolve("org/bukkit")));
        assertFalse(Files.exists(output.resolve("com/velocitypowered")));
        assertTrue(Files.isRegularFile(output.resolve(
                "jp/wolfx/mceew/bungeecord/MCEEWBungeeCord.class")));
    }
}
