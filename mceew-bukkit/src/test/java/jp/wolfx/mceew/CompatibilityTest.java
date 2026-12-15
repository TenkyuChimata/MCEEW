package jp.wolfx.mceew;

import org.bukkit.plugin.Plugin;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.concurrent.TimeUnit;
import java.util.function.Consumer;

import static jp.wolfx.mceew.testing.BytecodeAssertions.assertCompatibleClasses;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class CompatibilityTest {
    private static final Path MAIN_CLASSES = Path.of("target", "classes", "jp", "wolfx", "mceew");

    @Test
    void pluginClassesInitializeOnTheSpigotOnlyTestClasspath() throws Exception {
        ClassLoader classLoader = getClass().getClassLoader();
        assertEquals("jp.wolfx.mceew.MCEEW",
                Class.forName("jp.wolfx.mceew.MCEEW", true, classLoader).getName());
        assertEquals("jp.wolfx.mceew.scheduler.FoliaPlatformScheduler",
                Class.forName(
                        "jp.wolfx.mceew.scheduler.FoliaPlatformScheduler", true, classLoader
                ).getName());
    }

    @Test
    void productionBytecodeTargetsJava11WithoutDirectPaperOrFoliaLinkage() throws IOException {
        assertCompatibleClasses(MAIN_CLASSES, 55, "net/kyori/adventure/", "io/papermc/paper/");
    }

    @Test
    void pluginDescriptorKeepsCompatibilityAndCommandDeclarations() throws IOException {
        String descriptor = Files.readString(Path.of("target", "classes", "plugin.yml"));
        assertTrue(descriptor.lines().anyMatch(line -> line.equals(
                "version: " + MceewCharacterizationSupport.projectVersion())));
        assertTrue(descriptor.contains("api-version: 1.13"));
        assertTrue(descriptor.contains("folia-supported: true"));
        assertTrue(descriptor.contains("  eew:"));
        assertTrue(descriptor.contains("  mceew:"));
        assertTrue(descriptor.contains("mceew.notify.all:"));
    }

    @Test
    @EnabledIfSystemProperty(named = "mceew.test.folia", matches = "true")
    void foliaProfileExposesAllReflectedSchedulerSignatures() throws Exception {
        String pkg = "io.papermc.paper.threadedregions.scheduler.";
        Class<?> async = Class.forName(pkg + "AsyncScheduler");
        Class<?> global = Class.forName(pkg + "GlobalRegionScheduler");
        Class<?> entity = Class.forName(pkg + "EntityScheduler");
        Class<?> task = Class.forName(pkg + "ScheduledTask");

        assertEquals(task, async.getMethod("runNow", Plugin.class, Consumer.class).getReturnType());
        assertEquals(task, async.getMethod("runDelayed", Plugin.class, Consumer.class, long.class,
                TimeUnit.class).getReturnType());
        async.getMethod("cancelTasks", Plugin.class);
        task.getMethod("cancel");
        global.getMethod("execute", Plugin.class, Runnable.class);
        global.getMethod("cancelTasks", Plugin.class);
        assertEquals(task, entity.getMethod("run", Plugin.class, Consumer.class, Runnable.class).getReturnType());
        assertEquals(task, entity.getMethod("runDelayed", Plugin.class, Consumer.class,
                Runnable.class, long.class).getReturnType());
    }
}
