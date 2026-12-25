package pojlib.engine;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertThrows;
import static org.junit.Assert.assertTrue;

import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import java.io.File;
import java.io.IOException;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

import pojlib.install.VersionInfo;

public class EngineTest {
    @Rule
    public TemporaryFolder folder = new TemporaryFolder();

    @Test
    public void selectsTheOldestRuntimeThatIsNewEnough() {
        assertEquals(JavaRuntime.JAVA_21, JavaRuntime.select(8));
        assertEquals(JavaRuntime.JAVA_21, JavaRuntime.select(21));
        assertEquals(JavaRuntime.JAVA_25, JavaRuntime.select(25));
        assertThrows(IllegalArgumentException.class, () -> JavaRuntime.select(26));
    }

    @Test
    public void minecraft26NeedsTheNewerParts() throws IOException {
        VersionInfo version = TestVersions.read("26.2");
        assertEquals(JavaRuntime.JAVA_25, JavaRuntime.select(version.javaVersion.majorVersion));
        assertEquals(LwjglComponent.V3_4_1, LwjglComponent.select(version));
        assertTrue(VersionArguments.jvmArguments(version).contains("--sun-misc-unsafe-memory-access=allow"));
    }

    @Test
    public void loaderLibrariesReplaceTheOnesOfMinecraft() throws IOException {
        VersionInfo minecraft = TestVersions.read("1.21.11");
        VersionInfo fabric = TestVersions.read("fabric-1.21.11");
        List<ResolvedLibrary> libraries = LibraryResolver.resolve(fabric, minecraft);

        long asm = libraries.stream().filter(library -> library.name.matches("org\\.ow2\\.asm:asm:.*")).count();
        assertEquals(1, asm);
        ResolvedLibrary loader = libraries.stream().filter(library -> library.name.startsWith("net.fabricmc:fabric-loader:")).findFirst().get();
        assertEquals("https://maven.fabricmc.net/" + loader.path, loader.url);
        assertEquals("net.fabricmc.loader.impl.launch.knot.KnotClient", fabric.mainClass);
        assertTrue(VersionArguments.jvmArguments(minecraft, fabric).stream().anyMatch(argument -> argument.startsWith("-DFabricMcEmu=")));
    }

    @Test
    public void migrationSwapsOnlyLwjgl() {
        String old = "/q/versions/1.21.1/client.jar:/q/libraries/a.jar:/q/lwjgl3/lwjgl-glfw-classes.jar";
        String migrated = GameInstaller.replaceLwjgl(old, Arrays.asList("/q/lwjgl3/3.3.3/lwjgl.jar"));
        assertEquals("/q/lwjgl3/3.3.3/lwjgl.jar:/q/versions/1.21.1/client.jar:/q/libraries/a.jar", migrated);
        assertEquals(migrated, GameInstaller.replaceLwjgl(migrated, Arrays.asList("/q/lwjgl3/3.3.3/lwjgl.jar")));
    }

    @Test
    public void findsTheJnaVersion() {
        assertEquals("5.17.0", JnaNatives.findVersion("/l/jna-platform/5.17.0/jna-platform-5.17.0.jar:/l/jna/5.17.0/jna-5.17.0.jar:/l/x.jar"));
        assertNull(JnaNatives.findVersion("/l/x.jar"));
    }

    @Test
    public void lwjglCoreIsFirstOnTheClasspath() throws IOException {
        File dir = LwjglComponent.V3_3_3.jarsDir(folder.getRoot());
        assertTrue(dir.mkdirs());
        assertThrows(IllegalStateException.class, () -> LwjglComponent.V3_3_3.classpath(folder.getRoot()));
        for (String jar : new String[]{"jsr305.jar", "lwjgl.jar", "lwjgl-lwjglx.jar", "lwjgl-3.3.3-merged-modules.jar", "version"}) {
            assertTrue(new File(dir, jar).createNewFile());
        }
        assertEquals(Arrays.asList(new File(dir, "lwjgl.jar").getAbsolutePath(),
                new File(dir, "lwjgl-3.3.3-merged-modules.jar").getAbsolutePath(),
                new File(dir, "jsr305.jar").getAbsolutePath()), LwjglComponent.V3_3_3.classpath(folder.getRoot()));
    }

    @Test
    public void buildsTheCommandLine() {
        LaunchCommand command = new LaunchCommand();
        command.privateRoot = new File("/data/files");
        command.cacheDir = new File("/data/cache");
        command.nativeLibraryDir = new File("/app/lib");
        command.gameDir = new File("/sdcard/game");
        command.classpath = "/l/jna-5.17.0.jar:/client.jar";
        command.mainClass = "Main";
        command.gameArguments = Collections.singletonList("--demo");
        command.versionArguments = Collections.singletonList("-Dio.netty.native.workdir=${natives_directory}");
        command.runtime = JavaRuntime.JAVA_25;
        command.lwjgl = LwjglComponent.V3_4_1;
        command.graphicsLibrary = "libmobileglues.so";
        command.dnsConfig = new File("/resolv.conf");
        command.androidVersion = "14";
        command.language = "en";
        command.processorCount = 6;
        command.initialMemoryMB = 1024;
        command.maximumMemoryMB = 512;

        List<String> arguments = command.build();
        // The initial heap can't be larger than the maximum, or the JVM refuses to start
        assertTrue(arguments.contains("-Xms512M"));
        assertTrue(arguments.contains("-Djava.home=/data/files/runtimes/jre-25"));
        assertTrue(arguments.contains("-Djna.boot.library.path=/data/files/engine/jna-5.17.0:/app/lib"));
        assertTrue(arguments.contains("-Dos.version=Android-14"));
        assertTrue(arguments.contains("-Dio.netty.native.workdir=/data/cache/natives"));
        assertFalse(arguments.contains("-XX:+ZGenerational"));
        assertEquals(Arrays.asList("-cp", command.classpath, "Main", "--demo"), arguments.subList(arguments.size() - 4, arguments.size()));
    }
}
