package jp.wolfx.mceew.testing;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

public final class BytecodeAssertions {
    private BytecodeAssertions() {
    }

    public static void assertCompatibleClasses(Path root, int major, String... forbidden) throws IOException {
        try (Stream<Path> paths = Files.walk(root)) {
            List<Path> classes = paths.filter(p -> p.toString().endsWith(".class")).collect(Collectors.toList());
            assertFalse(classes.isEmpty(), "No compiled classes in " + root);
            for (Path file : classes) {
                byte[] bytes = Files.readAllBytes(file);
                assertEquals(major, (bytes[6] & 0xff) << 8 | (bytes[7] & 0xff), file.toString());
                String symbols = new String(bytes, StandardCharsets.ISO_8859_1);
                for (String reference : forbidden) {
                    assertFalse(symbols.contains(reference), file + " references " + reference);
                }
            }
        }
    }
}
