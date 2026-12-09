package jp.wolfx.mceew;

import java.io.IOException;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;

import static jp.wolfx.mceew.testing.BytecodeAssertions.assertCompatibleClasses;

class CoreCompatibilityTest {
    @Test
    void coreBytecodeRemainsJava11AndFreeOfPlatformReferences() throws IOException {
        assertCompatibleClasses(Path.of("target", "classes"), 55, "org/bukkit", "io/papermc",
                "dev/folia", "com/velocitypowered", "net/md_5", "net/kyori/adventure", "org/bstats", "org/slf4j");
    }
}
