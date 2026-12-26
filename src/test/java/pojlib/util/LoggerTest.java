package pojlib.util;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;

import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;

public class LoggerTest {
    @Rule
    public TemporaryFolder folder = new TemporaryFolder();

    @Test
    public void keepsTheLastThreeLogs() throws IOException {
        File log = new File(folder.getRoot(), "latestlog.txt");
        for (int start = 1; start <= 5; start++) {
            Logger.keepOldLogs(log);
            assertFalse(log.exists());
            Files.write(log.toPath(), ("start " + start).getBytes());
        }
        assertEquals("start 4", read("latestlog-1.txt"));
        assertEquals("start 3", read("latestlog-2.txt"));
        assertEquals("start 2", read("latestlog-3.txt"));
        assertEquals(4, folder.getRoot().list().length);
    }

    private String read(String name) throws IOException {
        return new String(Files.readAllBytes(new File(folder.getRoot(), name).toPath()));
    }
}
