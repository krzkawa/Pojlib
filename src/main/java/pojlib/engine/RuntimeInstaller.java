package pojlib.engine;

import org.apache.commons.compress.archivers.tar.TarArchiveEntry;
import org.apache.commons.compress.archivers.tar.TarArchiveInputStream;
import org.apache.commons.compress.compressors.xz.XZCompressorInputStream;
import org.apache.commons.io.FileUtils;

import java.io.BufferedInputStream;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.StandardCopyOption;

import pojlib.util.Logger;
import pojlib.util.download.DownloadManager;
import pojlib.util.download.DownloadUtils;

/** Downloads and unpacks the Java runtimes */
public final class RuntimeInstaller {
    private RuntimeInstaller() {}

    /**
     * Install a runtime if it's missing or broken
     *
     * @param privateRoot      The app's private files folder
     * @param nativeLibraryDir The folder of the app's native libraries
     * @param force            Install it again even if it looks complete
     */
    public static void install(JavaRuntime runtime, File privateRoot, File nativeLibraryDir, boolean force) throws IOException {
        File home = runtime.home(privateRoot);
        if (!force && runtime.isInstalledIn(home)) return;

        Logger.getInstance().appendToLog("Installing Java " + runtime.majorVersion);
        File archive = new File(home.getParentFile(), home.getName() + ".tar.xz");
        // Unpack next to the final folder, so that an interrupted install is never taken for a complete one
        File unpacked = new File(home.getParentFile(), home.getName() + ".new");
        try {
            DownloadUtils.downloadFile(runtime.downloadUrl(), archive);
            DownloadManager.reset();
            FileUtils.deleteDirectory(unpacked);
            try (InputStream input = Files.newInputStream(archive.toPath())) {
                unpackTarXz(input, unpacked);
            }
            // The runtimes are built without this one. It stands in for the X11 library that AWT looks for.
            Files.copy(new File(nativeLibraryDir, "libawt_xawt.so").toPath(),
                    new File(unpacked, "lib/libawt_xawt.so").toPath(), StandardCopyOption.REPLACE_EXISTING);
            if (!runtime.isInstalledIn(unpacked)) {
                throw new IOException("The downloaded Java " + runtime.majorVersion + " runtime is incomplete");
            }

            FileUtils.deleteDirectory(home);
            if (!unpacked.renameTo(home)) throw new IOException("Couldn't move the runtime to " + home);
        } finally {
            archive.delete();
            FileUtils.deleteQuietly(unpacked);
        }
        Logger.getInstance().appendToLog("Java " + runtime.majorVersion + " installed");
    }

    static void unpackTarXz(InputStream input, File destination) throws IOException {
        Path root = destination.toPath().toAbsolutePath().normalize();
        try (TarArchiveInputStream tar = new TarArchiveInputStream(new XZCompressorInputStream(new BufferedInputStream(input)))) {
            TarArchiveEntry entry;
            while ((entry = tar.getNextTarEntry()) != null) {
                Path target = root.resolve(entry.getName()).normalize();
                if (!target.startsWith(root)) throw new IOException("Entry is outside of the target dir: " + entry.getName());

                if (entry.isDirectory()) {
                    Files.createDirectories(target);
                    continue;
                }

                Files.createDirectories(target.getParent());
                if (entry.isSymbolicLink()) {
                    if (!target.getParent().resolve(entry.getLinkName()).normalize().startsWith(root)) {
                        throw new IOException("Link points outside of the target dir: " + entry.getName());
                    }
                    Files.createSymbolicLink(target, Paths.get(entry.getLinkName()));
                } else {
                    Files.copy(tar, target, StandardCopyOption.REPLACE_EXISTING);
                }
            }
        }
    }
}
