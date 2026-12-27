package pojlib.engine;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertThrows;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.io.File;
import java.io.IOException;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

import pojlib.install.VersionInfo;

public class EngineTest {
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
        List<ResolvedLibrary> libraries = LibraryResolver.resolve(TestVersions.substitutions(), version);
        // This version lists the core as "lwjgl:3.4.1:unsafe"
        assertTrue(libraries.stream().anyMatch(library -> library.path.equals("org/lwjgl/lwjgl/3.4.1/lwjgl-3.4.1.jar")));
        assertTrue(libraries.stream().anyMatch(library -> library.name.equals("org.lwjgl:lwjgl-vma:3.4.1:natives-linux-arm64")));
        assertTrue(VersionArguments.jvmArguments(version).contains("--sun-misc-unsafe-memory-access=allow"));
    }

    @Test
    public void minecraft263UsesSdl() throws IOException {
        VersionInfo version = TestVersions.read("26.3");
        assertEquals(JavaRuntime.JAVA_25, JavaRuntime.select(version.javaVersion.majorVersion));
        List<ResolvedLibrary> libraries = LibraryResolver.resolve(TestVersions.substitutions(), version);
        assertTrue(libraries.stream().anyMatch(library -> library.path.equals("org/lwjgl/lwjgl-sdl/3.4.3/lwjgl-sdl-3.4.3.jar")));
        // LWJGL finds the library itself through the option in LaunchCommand
        assertTrue(libraries.stream().noneMatch(library -> library.path.contains("lwjgl-glfw")));
    }

    @Test
    public void refusesLwjglThatWouldNotWork() throws IOException {
        Substitutions substitutions = TestVersions.substitutions();
        assertThrows(IllegalArgumentException.class, () -> substitutions.replace(MavenCoordinate.parse("org.lwjgl:lwjgl:9.9.9")));
        assertTrue(substitutions.replace(MavenCoordinate.parse("org.lwjgl:lwjgl:3.3.3:natives-windows")).isEmpty());
    }

    @Test
    public void joinsOptionsWithTheirValues() {
        assertEquals(Arrays.asList("--add-opens=java.base/java.util=ALL-UNNAMED", "-Dx=y", "--enable-preview", "--module-path=/m"),
                VersionArguments.joinValues(Arrays.asList("--add-opens", "java.base/java.util=ALL-UNNAMED", "-Dx=y", "--enable-preview", "-p", "/m")));
    }

    @Test
    public void loaderLibrariesReplaceTheOnesOfMinecraft() throws IOException {
        VersionInfo minecraft = TestVersions.read("1.21.11");
        VersionInfo fabric = TestVersions.read("fabric-1.21.11");
        List<ResolvedLibrary> libraries = LibraryResolver.resolve(TestVersions.substitutions(), fabric, minecraft);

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
        assertEquals("5.19.1", JnaNatives.findVersion("/l/jna-platform-5.19.1-mojang.jar:/l/jna-5.19.1-mojang.jar:/l/x.jar"));
        assertNull(JnaNatives.findVersion("/l/x.jar"));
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
        command.versionArguments = Collections.singletonList("-Dio.netty.native.workdir=${natives_directory}");
        command.runtime = JavaRuntime.JAVA_25;
        command.dnsConfig = new File("/resolv.conf");
        command.androidVersion = "14";
        command.language = "en";
        command.processorCount = 6;
        command.initialMemoryMB = 1024;
        command.maximumMemoryMB = 512;

        List<String> arguments = command.jvmOptions();
        // The initial heap can't be larger than the maximum, or the JVM refuses to start
        assertTrue(arguments.contains("-Xms512M"));
        assertTrue(arguments.contains("-Djava.home=/data/files/runtimes/jre-25"));
        assertTrue(arguments.contains("-Djna.boot.library.path=/data/files/engine/jna-5.17.0:/app/lib"));
        assertTrue(arguments.contains("-Dos.version=Android-14"));
        assertTrue(arguments.contains("-Dio.netty.native.workdir=/data/cache/natives"));
        assertFalse(arguments.contains("-XX:+ZGenerational"));
        assertTrue(arguments.contains("-Djava.class.path=" + command.classpath));
        // The JVM ignores options that aren't a single string
        assertTrue(arguments.stream().allMatch(argument -> argument.startsWith("-")));
    }

    @Test
    public void javaDoesNotAskForNuma() {
        // Android kills the app for the system call that ZGC's NUMA support makes
        for (JavaRuntime runtime : JavaRuntime.values()) {
            assertTrue(runtime.gcArguments().contains("-XX:-UseNUMA"));
        }
    }

    @Test
    public void replacedLibrariesHaveTheFolderThatTheModUnpacksThemTo() {
        // From the log of Simple Voice Chat 2.6.17 on a Quest, with the MD5 of natives/linux-aarch64/libopus4j.so
        String[] paths = NativeReplacements.asPathList().split(":");
        assertEquals(4, paths.length);
        assertEquals("libopus4j-0c14ef959ab7d20b13b3d22401544f72/libopus4j.so", paths[0]);
        for (String path : paths) assertTrue(path, path.matches("(lib\\w+4j)-[0-9a-f]{32}/\\1\\.so"));
    }
}
