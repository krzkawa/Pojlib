package pojlib.engine;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.io.File;
import java.lang.reflect.Modifier;
import java.net.URL;
import java.net.URLClassLoader;
import java.nio.file.Files;
import java.nio.file.Paths;


public class VivecraftLwjglTest {
    private static final File JAR = new File("build/generated/lwjgl/mojolauncher/lwjgl-3.3.3-vivecraft.jar");

    @Test
    public void hasTheMethodThatVivecraftNeeds() throws Exception {
        try (URLClassLoader loader = new URLClassLoader(new URL[]{JAR.toURI().toURL()}, null)) {
            Class<?> memoryUtil = Class.forName("org.lwjgl.system.MemoryUtil", false, loader);
            assertTrue(Modifier.isStatic(memoryUtil.getMethod("memCopy", long.class, long.class, int.class).getModifiers()));
            memoryUtil.getMethod("memCopy", long.class, long.class, long.class);
        }
    }

    @Test
    public void isMadeFromTheLwjglOfTheEngine() throws Exception {
        String substitutions = new String(Files.readAllBytes(Paths.get("build/generated/engine/assets/mojolauncher/substitutions.json")));
        String lock = new String(Files.readAllBytes(Paths.get("engine.lock")));
        String address = lock.substring(lock.lastIndexOf("https://")).trim();
        assertTrue(address.endsWith("/lwjgl-3.3.3.jar"));
        assertTrue(substitutions.contains(address));
    }

    @Test
    public void replacesOnlyTheOriginalJar() {
        String classpath = "/lib/org/lwjgl/lwjgl-glfw/3.3.3/lwjgl-glfw-3.3.3.jar:/lib/org/lwjgl/lwjgl/3.3.3/lwjgl-3.3.3.jar:/client.jar";
        assertEquals("/lib/org/lwjgl/lwjgl-glfw/3.3.3/lwjgl-glfw-3.3.3.jar:/files/patched.jar:/client.jar",
                VivecraftLwjgl.replace(classpath, new File("/files/patched.jar")));

        String newer = "/lib/org/lwjgl/lwjgl/3.4.1/lwjgl-3.4.1.jar:/client.jar";
        assertEquals(newer, VivecraftLwjgl.replace(newer, new File("/files/patched.jar")));
    }
}
