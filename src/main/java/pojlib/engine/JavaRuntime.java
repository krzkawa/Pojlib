package pojlib.engine;

import java.io.BufferedReader;
import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;

/**
 * The Java runtimes that MojoLauncher builds for Android.
 * There are also builds of Java 8 and 17, but every version of Minecraft that QuestCraft supports
 * runs on Java 21, which unlike 17 has the generational ZGC that keeps frame times even in VR.
 */
public enum JavaRuntime {
    JAVA_21(21,
            "d7f40c5baaca5c10e3554c18086e4fe5050f26076218e64fa622bca3aa00351a",
            "9f69d81b9aad0eb954351207a57c87c6f2634d235935cb44ae0434692035c658"),
    JAVA_25(25,
            "b499d888d76a9c5d8fa16dad6515db3b3a706446c79d3bad5981f84cf09f3fab",
            "d72f8a4a6d48b170ee26638aa3c31970518cbc2af809df1eed024c5882fb7e09");

    /** The commit of https://github.com/MojoLauncher/jre-download that the runtimes come from */
    private static final String REVISION = "faac2844d29d8d1419bf8bd9e291317641dbca47";
    private static final String DOWNLOAD_URL = "https://raw.githubusercontent.com/MojoLauncher/jre-download/"
            + REVISION + "/components/jre-%d/%s.tar.xz";
    private static final String REVISION_FILE = "questcraft_revision";

    public final int majorVersion;
    /** The parts that make up the runtime. The first is the same for all processors. */
    final Archive[] archives;

    static final class Archive {
        final String url;
        final String sha256;

        Archive(String url, String sha256) {
            this.url = url;
            this.sha256 = sha256;
        }
    }

    JavaRuntime(int majorVersion, String universalSha256, String arm64Sha256) {
        this.majorVersion = majorVersion;
        this.archives = new Archive[]{
                new Archive(String.format(Locale.ROOT, DOWNLOAD_URL, majorVersion, "universal"), universalSha256),
                new Archive(String.format(Locale.ROOT, DOWNLOAD_URL, majorVersion, "bin-arm64"), arm64Sha256)
        };
    }

    /** @return the oldest runtime that can run code built for the given Java version */
    public static JavaRuntime select(int requiredMajorVersion) {
        for (JavaRuntime runtime : values()) {
            if (runtime.majorVersion >= requiredMajorVersion) return runtime;
        }
        throw new IllegalArgumentException("There is no Android build of Java " + requiredMajorVersion + " to run this version with");
    }

    public File home(File privateRoot) {
        return new File(privateRoot, "runtimes/jre-" + majorVersion);
    }

    /** Check the parts of an unpacked runtime that the launcher can't do without */
    public boolean isInstalledIn(File home) {
        return new File(home, "lib/server/libjvm.so").isFile()
                && new File(home, "lib/libjava.so").isFile()
                && new File(home, "lib/modules").isFile()
                && readMajorVersion(home) == majorVersion;
    }

    /** @return false for a runtime that works, but that a newer build has replaced */
    boolean isCurrentIn(File home) {
        try {
            byte[] revision = Files.readAllBytes(new File(home, REVISION_FILE).toPath());
            return new String(revision, StandardCharsets.UTF_8).equals(REVISION);
        } catch (IOException e) {
            return false;
        }
    }

    void markCurrentIn(File home) throws IOException {
        Files.write(new File(home, REVISION_FILE).toPath(), REVISION.getBytes(StandardCharsets.UTF_8));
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
                // On by default with ZGC. It calls get_mempolicy, for which Android kills the app (SIGSYS).
                "-XX:-UseNUMA",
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
