package pojlib.engine;

import java.io.File;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import pojlib.install.VersionInfo;

/**
 * The LWJGL builds that Amethyst patches for Android. Minecraft's own LWJGL libraries are never
 * used, because their natives are built for desktop systems.
 */
public enum LwjglComponent {
    V3_3_3("3.3.3"),
    V3_4_1("3.4.1");

    private static final String CORE_JAR = "lwjgl.jar";
    // Emulates LWJGL 2 on top of LWJGL 3, which only versions before 1.13 need
    private static final String LWJGL2_JAR = "lwjgl-lwjglx.jar";

    public final String version;

    LwjglComponent(String version) {
        this.version = version;
    }

    /** @return the component for the LWJGL version that a Minecraft version asks for */
    public static LwjglComponent select(String requestedVersion) {
        return MavenCoordinate.compareVersions(requestedVersion, V3_4_1.version) >= 0 ? V3_4_1 : V3_3_3;
    }

    public static LwjglComponent select(VersionInfo info) {
        for (VersionInfo.Library library : info.libraries) {
            if (!library.name.startsWith("org.lwjgl:lwjgl:")) continue;
            return select(MavenCoordinate.parse(library.name).version);
        }
        throw new IllegalArgumentException("Minecraft " + info.id + " doesn't use LWJGL 3, which QuestCraft needs");
    }

    public static LwjglComponent byVersion(String version) {
        for (LwjglComponent component : values()) {
            if (component.version.equals(version)) return component;
        }
        return null;
    }

    public String jarsAsset() {
        return "components/lwjgl3/" + version;
    }

    public String nativesAsset() {
        return "components/lwjgl-" + version + "-natives/arm64-v8a";
    }

    public File jarsDir(File gameRoot) {
        return new File(gameRoot, "lwjgl3/" + version);
    }

    /** The natives have to be in private storage, code can't be loaded from the shared one */
    public File nativesDir(File privateRoot) {
        return new File(privateRoot, "engine/lwjgl-" + version + "-natives");
    }

    private String mergedJar() {
        return "lwjgl-" + version + "-merged-modules.jar";
    }

    /** @return the jars in the order they have to be on the classpath */
    public List<String> classpath(File gameRoot) {
        File dir = jarsDir(gameRoot);
        File core = new File(dir, CORE_JAR);
        File merged = new File(dir, mergedJar());
        if (!core.isFile() || !merged.isFile()) {
            throw new IllegalStateException("LWJGL " + version + " is not installed in " + dir);
        }

        List<String> classpath = new ArrayList<>();
        classpath.add(core.getAbsolutePath());
        classpath.add(merged.getAbsolutePath());

        String[] modules = dir.list((ignored, name) -> name.endsWith(".jar")
                && !name.equals(CORE_JAR) && !name.equals(mergedJar()) && !name.equals(LWJGL2_JAR));
        if (modules != null) {
            Arrays.sort(modules);
            for (String module : modules) classpath.add(new File(dir, module).getAbsolutePath());
        }
        return classpath;
    }
}
