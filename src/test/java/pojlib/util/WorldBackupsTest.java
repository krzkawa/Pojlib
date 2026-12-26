package pojlib.util;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.apache.commons.io.FileUtils;
import org.junit.Before;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;

public class WorldBackupsTest {
    private static final long HOUR = 60 * 60 * 1000L;

    @Rule
    public TemporaryFolder folder = new TemporaryFolder();
    private File saves;
    private WorldBackups backups;

    @Before
    public void setUp() throws IOException {
        File gameDir = folder.newFolder("instances", "26.2");
        saves = new File(gameDir, "saves");
        backups = new WorldBackups(gameDir, folder.getRoot());
    }

    private File world(String name, String content) throws IOException {
        File world = new File(saves, name);
        FileUtils.write(new File(world, "level.dat"), content, StandardCharsets.UTF_8);
        FileUtils.write(new File(world, "region/r.0.0.mca"), content + " chunks", StandardCharsets.UTF_8);
        FileUtils.write(new File(world, "session.lock"), "lock", StandardCharsets.UTF_8);
        return world;
    }

    private static String read(File file) throws IOException {
        return FileUtils.readFileToString(file, StandardCharsets.UTF_8);
    }

    @Test
    public void backsUpAWorldOnlyAfterItWasPlayed() throws IOException {
        File level = new File(world("New World", "one"), "level.dat");
        FileUtils.forceMkdir(new File(saves, "not a world"));
        assertTrue(level.setLastModified(System.currentTimeMillis() - HOUR));

        backups.backUpChanged();
        backups.backUpChanged();
        assertEquals(1, backups.all().length);
        assertEquals("New World", backups.all()[0].world);

        assertTrue(level.setLastModified(System.currentTimeMillis() + HOUR));
        backups.backUpChanged();
        assertEquals(2, backups.all().length);
    }

    @Test
    public void restoresNextToTheCurrentWorld() throws IOException {
        File world = world("New World", "before");
        backups.backUp(world, 1000);
        world("New World", "after");

        String restored = backups.restore(backups.all()[0]);
        assertTrue(restored, restored.startsWith("New World backup 1970-01-01 "));
        assertEquals("before", read(new File(saves, restored + "/level.dat")));
        assertEquals("before chunks", read(new File(saves, restored + "/region/r.0.0.mca")));
        assertFalse(new File(saves, restored + "/session.lock").exists());
        assertEquals("after", read(new File(world, "level.dat")));

        assertEquals(restored + " (2)", backups.restore(backups.all()[0]));
        assertArrayEquals(new String[] {"saves"}, saves.getParentFile().list());
    }

    @Test
    public void restoresADeletedWorldWithItsName() throws IOException {
        File world = world("New World", "before");
        backups.backUp(world, 1000);
        FileUtils.deleteDirectory(saves);
        assertEquals("New World", backups.restore(backups.all()[0]));
        assertEquals("before", read(new File(world, "level.dat")));
    }

    @Test
    public void keepsAnOlderBackupWhenTheGameIsStartedOften() throws IOException {
        File world = world("New World", "content");
        // One backup, and two days later one per hour
        backups.backUp(world, HOUR);
        for (int hour = 49; hour < 60; hour++) {
            backups.backUp(world, hour * HOUR);
        }
        long[] hours = Arrays.stream(backups.all()).mapToLong(backup -> backup.time / HOUR).toArray();
        assertArrayEquals(new long[] {59, 58, 1}, hours);
    }

    @Test
    public void cleansUpAnInterruptedBackup() throws IOException {
        File world = world("New World", "content");
        File leftover = new File(folder.getRoot(), "backups/26.2/New World/5.zip.part");
        FileUtils.write(leftover, "half", StandardCharsets.UTF_8);
        assertEquals(0, backups.all().length);
        backups.backUp(world, 1000);
        assertFalse(leftover.exists());
        assertEquals(1, backups.all().length);
    }
}
