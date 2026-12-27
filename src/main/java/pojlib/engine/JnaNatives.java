package pojlib.engine;

import org.apache.commons.io.FileUtils;

import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

import pojlib.APIHandler;
import pojlib.util.Logger;
import pojlib.util.download.DownloadUtils;

/**
 * JNA only works with natives of its own version, and that differs between Minecraft versions.
 * The project publishes Android natives for each release, so get the ones that match.
 */
public final class JnaNatives {
    // Since 26.4 Mojang builds JNA itself, as 5.19.1-mojang. It needs the same natives as the release it's from.
    private static final Pattern JNA_JAR = Pattern.compile("/jna-(\\d+(?:\\.\\d+)+)(?:-mojang)?\\.jar(?::|$)");
    private static final String LIBRARY = "libjnidispatch.so";

    private JnaNatives() {}

    /** @return the released version of JNA on a classpath, or null */
    static String findVersion(String classpath) {
        Matcher matcher = JNA_JAR.matcher(classpath);
        return matcher.find() ? matcher.group(1) : null;
    }

    /** @return the folder with the natives for a classpath, or null if it doesn't have JNA on it */
    public static File directory(String classpath, File privateRoot) {
        String version = findVersion(classpath);
        return version == null ? null : new File(privateRoot, "engine/jna-" + version);
    }

    /** Only text to speech and the system info in crash reports need JNA, so the game can start without it */
    public static void install(String classpath, File privateRoot) {
        try {
            download(classpath, privateRoot);
        } catch (IOException e) {
            Logger.getInstance().appendToLog("WARN! Couldn't install the natives of JNA: " + e);
        }
    }

    private static void download(String classpath, File privateRoot) throws IOException {
        File directory = directory(classpath, privateRoot);
        if (directory == null) return;
        File library = new File(directory, LIBRARY);
        if (library.isFile()) return;

        String version = findVersion(classpath);
        Logger.getInstance().appendToLog("Installing the natives of JNA " + version);
        String url = "https://repo1.maven.org/maven2/" + MavenCoordinate.parse("net.java.dev.jna:jna:" + version + "@aar").path();
        File archive = new File(directory, "jna.aar");
        try {
            DownloadUtils.downloadFile(url, archive);
            String sha1 = APIHandler.getRaw(url + ".sha1");
            if (sha1 == null || !DownloadUtils.compareSHA1(archive, sha1.trim())) {
                throw new IOException("The natives of JNA " + version + " are damaged");
            }
            extractLibrary(archive, library);
        } finally {
            archive.delete();
        }
    }

    static void extractLibrary(File archive, File library) throws IOException {
        try (ZipFile zip = new ZipFile(archive)) {
            ZipEntry entry = zip.getEntry("jni/arm64-v8a/" + LIBRARY);
            if (entry == null) throw new IOException("There are no arm64 natives in " + archive);
            File partial = new File(library.getPath() + ".part");
            try (InputStream input = zip.getInputStream(entry)) {
                FileUtils.copyInputStreamToFile(input, partial);
            }
            if (!partial.renameTo(library)) throw new IOException("Couldn't create " + library);
        }
    }
}
