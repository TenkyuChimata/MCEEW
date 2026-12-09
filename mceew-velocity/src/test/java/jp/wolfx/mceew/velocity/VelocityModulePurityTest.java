package jp.wolfx.mceew.velocity;

import java.io.IOException;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;

import static jp.wolfx.mceew.testing.BytecodeAssertions.assertCompatibleClasses;

class VelocityModulePurityTest {
    @Test
    void velocityProductionBytecodeIsJava17AndUsesNoServerApisOrVelocityInternals() throws IOException {
        assertCompatibleClasses(Path.of("target", "classes"), 61, "org/bukkit", "io/papermc", "dev/folia",
                "com/velocitypowered/proxy/", "java/lang/reflect", "MinecraftPacket", "PluginMessageEvent");
    }
}
