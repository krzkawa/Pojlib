package pojlib.util.download;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertTrue;

import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import java.io.File;
import java.io.IOException;
import java.util.Arrays;

public class DownloadUtilsTest {
    @Rule
    public TemporaryFolder folder = new TemporaryFolder();

    @Test
    public void deletesOnlyOldPartsOfTheSameFile() throws IOException {
        for (String name : new String[]{"client.jar", "client.jar123.part", "client.jar456.part", "client.jar.part", "other.jar123.part"}) {
            File file = folder.newFile(name);
            assertTrue(file.setLastModified(name.contains("456") ? 9000 : 1000));
        }
        DownloadUtils.deleteLeftovers(new File(folder.getRoot(), "client.jar"), 5000);
        String[] left = folder.getRoot().list();
        Arrays.sort(left);
        assertArrayEquals(new String[]{"client.jar", "client.jar.part", "client.jar456.part", "other.jar123.part"}, left);
    }
}
