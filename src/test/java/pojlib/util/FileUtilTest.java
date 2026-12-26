package pojlib.util;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertThrows;

import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import java.io.File;
import java.io.IOException;
import java.io.OutputStream;
import java.nio.file.Files;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

public class FileUtilTest {
    @Rule
    public TemporaryFolder folder = new TemporaryFolder();

    private File zip(String name, byte[] content) throws IOException {
        File zip = folder.newFile();
        try (OutputStream file = Files.newOutputStream(zip.toPath()); ZipOutputStream out = new ZipOutputStream(file)) {
            out.putNextEntry(new ZipEntry("world/"));
            out.closeEntry();
            out.putNextEntry(new ZipEntry(name));
            out.write(content);
            out.closeEntry();
        }
        return zip;
    }

    @Test
    public void extractsAWorld() throws IOException {
        byte[] level = {31, 0, 0, -1, 7};
        File saves = new File(folder.getRoot(), "saves");
        FileUtil.extractArchive(zip("world/level.dat", level), saves);
        assertArrayEquals(level, Files.readAllBytes(new File(saves, "world/level.dat").toPath()));
    }

    @Test
    public void saysThatAnArchiveIsBroken() throws IOException {
        File broken = folder.newFile("world.zip");
        Files.write(broken.toPath(), new byte[] {1, 2, 3});
        assertThrows(IOException.class, () -> FileUtil.extractArchive(broken, folder.getRoot()));
    }

    @Test
    public void staysInsideTheFolder() throws IOException {
        File zip = zip("../outside.txt", new byte[] {1});
        assertThrows(IOException.class, () -> FileUtil.extractArchive(zip, new File(folder.getRoot(), "saves")));
        assertFalse(new File(folder.getRoot(), "outside.txt").exists());
    }
}
