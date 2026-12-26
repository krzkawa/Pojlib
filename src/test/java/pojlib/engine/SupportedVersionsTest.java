package pojlib.engine;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import com.google.gson.JsonElement;
import com.google.gson.JsonParser;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.junit.runners.Parameterized;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import pojlib.install.VersionInfo;

/** Checks that the engine has all the parts for each version in supportedVersions.json */
@RunWith(Parameterized.class)
public class SupportedVersionsTest {
    @Parameterized.Parameters(name = "{0}")
    public static List<String> versions() throws IOException {
        String json = new String(Files.readAllBytes(Paths.get("supportedVersions.json")), StandardCharsets.UTF_8);
        List<String> versions = new ArrayList<>();
        for (JsonElement version : JsonParser.parseString(json).getAsJsonObject().getAsJsonArray("supportedVersions")) {
            versions.add(version.getAsString());
        }
        return versions;
    }

    private final VersionInfo version;

    /** Whether the version is named after its year, like 26.2 */
    private boolean isYearly() {
        return !version.id.startsWith("1.");
    }

    /** Minecraft replaced GLFW with SDL in 26.3 */
    private boolean usesSdl() {
        return isYearly() && MavenCoordinate.compareVersions(version.id, "26.3") >= 0;
    }

    public SupportedVersionsTest(String id) throws IOException {
        version = TestVersions.read(id);
    }

    @Test
    public void hasAJavaRuntime() {
        assertEquals(isYearly() ? JavaRuntime.JAVA_25 : JavaRuntime.JAVA_21, JavaRuntime.select(version.javaVersion.majorVersion));
    }

    @Test
    public void usesLwjglForAndroid() throws IOException {
        Set<String> lwjgl = new HashSet<>();
        for (ResolvedLibrary library : LibraryResolver.resolve(TestVersions.substitutions(), version)) {
            if (!library.name.startsWith("org.lwjgl:")) continue;
            assertTrue(library.url, library.url.startsWith("https://github.com/MojoLauncher/unilwjgl3-builder/"));
            lwjgl.add(library.name);
        }
        // Vivecraft's OpenXR module is of this version or an older one
        String lwjglVersion = usesSdl() ? "3.4.3" : isYearly() ? "3.4.1" : "3.3.3";
        for (String name : new String[]{"lwjgl", "lwjgl-opengl", "lwjgl-stb", usesSdl() ? "lwjgl-vma" : "lwjgl-tinyfd"}) {
            assertTrue(name + " " + lwjgl, lwjgl.contains("org.lwjgl:" + name + ":" + lwjglVersion));
            assertTrue(name + " " + lwjgl, lwjgl.contains("org.lwjgl:" + name + ":" + lwjglVersion + ":natives-linux-arm64"));
        }
        assertTrue(lwjgl.contains("org.lwjgl:" + (usesSdl() ? "lwjgl-sdl:" : "lwjgl-glfw:") + lwjglVersion));
        assertTrue(lwjgl.contains("org.lwjgl:lwjgl-openal:" + lwjglVersion));
    }

    @Test
    public void librariesWorkOnAndroid() throws IOException {
        Set<String> paths = new HashSet<>();
        String jna = null;
        for (ResolvedLibrary library : LibraryResolver.resolve(TestVersions.substitutions(), version)) {
            assertFalse(library.name, library.name.contains("windows") || library.name.contains("macos") || library.name.contains("osx"));
            assertTrue(library.url, library.url.startsWith("https://"));
            assertNotNull(library.name, library.sha1);
            assertTrue("Twice: " + library.path, paths.add(library.path));
            if (library.name.startsWith("net.java.dev.jna:jna:")) jna = library.name.substring("net.java.dev.jna:jna:".length());
        }
        assertNotNull(jna);
        assertTrue(jna, MavenCoordinate.compareVersions(jna, "5.13.0") >= 0);
    }

    @Test
    public void hasTheRest() {
        assertNotNull(version.assetIndex.id);
        assertNotNull(version.downloads.client.url);
        for (String argument : VersionArguments.jvmArguments(version)) {
            assertFalse(argument, VersionArguments.fillPlaceholders(argument, "/natives").contains("${"));
            assertFalse(argument, argument.contains("XstartOnFirstThread") || argument.contains("HeapDumpPath=MojangTricks"));
        }
    }
}
