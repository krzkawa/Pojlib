package pojlib.engine;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertThrows;
import static org.junit.Assert.assertTrue;

import org.apache.commons.compress.archivers.tar.TarArchiveEntry;
import org.apache.commons.compress.archivers.tar.TarArchiveOutputStream;
import org.apache.commons.compress.archivers.tar.TarConstants;
import org.apache.commons.compress.compressors.xz.XZCompressorOutputStream;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;

public class RuntimeInstallerTest {
    @Rule
    public TemporaryFolder folder = new TemporaryFolder();

    private interface Content {
        void write(TarArchiveOutputStream tar) throws IOException;
    }

    private static ByteArrayInputStream archive(Content content) throws IOException {
        ByteArrayOutputStream output = new ByteArrayOutputStream();
        try (TarArchiveOutputStream tar = new TarArchiveOutputStream(new XZCompressorOutputStream(output))) {
            content.write(tar);
        }
        return new ByteArrayInputStream(output.toByteArray());
    }

    private static void addFile(TarArchiveOutputStream tar, String name, String text) throws IOException {
        byte[] bytes = text.getBytes(StandardCharsets.UTF_8);
        TarArchiveEntry entry = new TarArchiveEntry(name, true);
        entry.setSize(bytes.length);
        tar.putArchiveEntry(entry);
        tar.write(bytes);
        tar.closeArchiveEntry();
    }

    private static void addLink(TarArchiveOutputStream tar, String name, String target) throws IOException {
        TarArchiveEntry entry = new TarArchiveEntry(name, TarConstants.LF_SYMLINK);
        entry.setLinkName(target);
        tar.putArchiveEntry(entry);
        tar.closeArchiveEntry();
    }

    @Test
    public void unpacksAndRecognisesARuntime() throws IOException {
        File home = new File(folder.getRoot(), "jre");
        RuntimeInstaller.unpackTarXz(archive(tar -> {
            addFile(tar, "./release", "IMPLEMENTOR=\"x\"\nJAVA_VERSION=\"21.0.1\"\n");
            addFile(tar, "./lib/libjava.so", "java");
            addFile(tar, "./lib/modules", "modules");
            addLink(tar, "./lib/link.so", "libjava.so");
        }), home);

        assertEquals(21, JavaRuntime.readMajorVersion(home));
        assertArrayEquals("java".getBytes(StandardCharsets.UTF_8), Files.readAllBytes(new File(home, "lib/link.so").toPath()));
        // libjvm.so is missing
        assertFalse(JavaRuntime.JAVA_21.isInstalledIn(home));
        assertTrue(new File(home, "lib/server").mkdirs());
        assertTrue(new File(home, "lib/server/libjvm.so").createNewFile());
        assertTrue(JavaRuntime.JAVA_21.isInstalledIn(home));
        assertFalse(JavaRuntime.JAVA_25.isInstalledIn(home));

        assertFalse(JavaRuntime.JAVA_21.isCurrentIn(home));
        JavaRuntime.JAVA_21.markCurrentIn(home);
        assertTrue(JavaRuntime.JAVA_21.isCurrentIn(home));
    }

    @Test
    public void refusesDamagedArchives() throws IOException {
        File archive = folder.newFile();
        Files.write(archive.toPath(), "abc".getBytes(StandardCharsets.UTF_8));
        RuntimeInstaller.checkHash(archive, "ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad");
        assertThrows(IOException.class, () -> RuntimeInstaller.checkHash(archive, JavaRuntime.JAVA_21.archives[0].sha256));
    }

    @Test
    public void staysInsideTheTargetFolder() throws IOException {
        File home = new File(folder.getRoot(), "jre");
        ByteArrayInputStream file = archive(tar -> addFile(tar, "../evil", "x"));
        ByteArrayInputStream link = archive(tar -> addLink(tar, "link", "../evil"));
        assertThrows(IOException.class, () -> RuntimeInstaller.unpackTarXz(file, home));
        assertThrows(IOException.class, () -> RuntimeInstaller.unpackTarXz(link, home));
        assertFalse(new File(folder.getRoot(), "evil").exists());
    }
}
