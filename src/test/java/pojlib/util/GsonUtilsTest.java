package pojlib.util;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertThrows;

import com.google.gson.JsonObject;

import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import java.io.File;
import java.io.IOException;

public class GsonUtilsTest {
    private static class Broken {
        final String name = "new";
        final Class<?> notJson = String.class;
    }

    @Rule
    public TemporaryFolder folder = new TemporaryFolder();

    @Test
    public void replacesAFileAndLeavesNothingBehind() throws IOException {
        File file = new File(folder.getRoot(), "new/instances.json");
        JsonObject json = new JsonObject();
        json.addProperty("name", "a much longer name for the first version");
        GsonUtils.objectToJsonFile(file.getPath(), json);
        json.addProperty("name", "zażółć");
        GsonUtils.objectToJsonFile(file.getPath(), json);

        assertEquals(json, GsonUtils.jsonFileToObject(file.getPath(), JsonObject.class));
        assertArrayEquals(new String[] {"instances.json"}, file.getParentFile().list());
    }

    @Test
    public void keepsTheOldFileWhenWritingFails() throws IOException {
        File file = folder.newFile("instances.json");
        JsonObject json = new JsonObject();
        json.addProperty("name", "old");
        GsonUtils.objectToJsonFile(file.getPath(), json);

        assertThrows(RuntimeException.class, () -> GsonUtils.objectToJsonFile(file.getPath(), new Broken()));
        assertEquals(json, GsonUtils.jsonFileToObject(file.getPath(), JsonObject.class));
        assertArrayEquals(new String[] {"instances.json"}, folder.getRoot().list());
    }

    @Test
    public void aMissingFileIsNull() {
        assertNull(GsonUtils.jsonFileToObject(new File(folder.getRoot(), "none.json").getPath(), JsonObject.class));
    }
}
