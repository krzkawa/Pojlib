package pojlib.engine;

import java.io.BufferedReader;
import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * The Java runtimes that AngelAuraMC builds for Android.
 * There are also builds of Java 8 and 17, but every version of Minecraft that QuestCraft supports
 * runs on Java 21, which unlike 17 has the generational ZGC that keeps frame times even in VR.
 */
public enum JavaRuntime {
    JAVA_21(21),
    JAVA_25(25);

    private static final String DOWNLOAD_URL =
            "https://github.com/AngelAuraMC/angelauramc-openjdk-build/releases/download/download_jre%1$d/jre%1$d-android-arm64.tar.xz";

    public final int majorVersion;

    JavaRuntime(int majorVersion) {
        this.majorVersion = majorVersion;
    }

    /** @return the oldest runtime that can run code built for the given Java version */
    public static JavaRuntime select(int requiredMajorVersion) {
        for (JavaRuntime runtime : values()) {
            if (runtime.majorVersion >= requiredMajorVersion) return runtime;
        }
        throw new IllegalArgumentException("There is no Android build of Java " + requiredMajorVersion + " to run this version with");
    }

    public String downloadUrl() {
        return String.format(DOWNLOAD_URL, majorVersion);
    }

    public File home(File privateRoot) {
        return new File(privateRoot, "runtimes/jre-" + majorVersion);
    }

    /** Check the parts of an unpacked runtime that the launcher can't do without */
    public boolean isInstalledIn(File home) {
        return new File(home, "lib/server/libjvm.so").isFile()
                && new File(home, "lib/libjli.so").isFile()
                && new File(home, "lib/modules").isFile()
                && readMajorVersion(home) == majorVersion;
    }

    /** @return the major version named in the runtime's release file, or -1 */
    static int readMajorVersion(File home) {
        try (BufferedReader reader = Files.newBufferedReader(new File(home, "release").toPath(), StandardCharsets.UTF_8)) {
            String line;
            while ((line = reader.readLine()) != null) {
                if (!line.startsWith("JAVA_VERSION=")) continue;
                String version = line.substring(line.indexOf('=') + 1).replace("\"", "");
                return Integer.parseInt(version.split("[.\\-+]")[0]);
            }
        } catch (IOException | NumberFormatException e) {
            return -1;
        }
        return -1;
    }

    /** Garbage collector settings. ZGC is used for its short pauses, a dropped frame is felt in VR. */
    public List<String> gcArguments() {
        List<String> arguments = new ArrayList<>(Arrays.asList(
                "-XX:+UnlockExperimentalVMOptions",
                "-XX:+UnlockDiagnosticVMOptions",
                "-XX:+UseZGC",
                "-XX:-ZProactive",
                "-XX:+DisableExplicitGC"
        ));
        if (majorVersion >= 25) {
            // ZGC is always generational since Java 24, and the option to turn it on is obsolete
            arguments.add("-XX:+UseCompactObjectHeaders");
        } else {
            arguments.add("-XX:+ZGenerational");
        }
        return arguments;
    }
}
