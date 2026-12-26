package pojlib.install;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import com.google.gson.Gson;

import org.apache.commons.codec.digest.DigestUtils;
import org.apache.commons.io.FileUtils;
import org.junit.Before;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.HashMap;
import java.util.Map;

import pojlib.util.Constants;
import pojlib.util.json.MinecraftInstances;
import pojlib.util.json.ProjectInfo;

public class ModUpdaterTest {
    @Rule
    public TemporaryFolder folder = new TemporaryFolder();

    private final Map<String, String> answers = new HashMap<>();
    private MinecraftInstances.Instance instance;

    @Before
    public void setUp() throws IOException {
        Constants.USER_HOME = folder.getRoot().getPath();
        instance = new MinecraftInstances.Instance();
        instance.versionName = "26.2";
        instance.defaultMods = true;
        instance.gameDir = folder.newFolder("instance").getPath();
        FileUtils.write(new File(folder.getRoot(), "mods.json"), "{'versions': [{'name': '26.2', 'coreMods': [{'slug': 'Fabric-API'}],"
                + "'defaultMods': [{'slug': 'Sodium'}]}]}", StandardCharsets.UTF_8);
    }

    private static ModUpdater.ModVersion version(String id, String type, String date) {
        ModUpdater.ModVersion version = new ModUpdater.ModVersion();
        version.id = id;
        version.version_type = type;
        version.date_published = date + "T00:00:00Z";
        version.files = new ModUpdater.VersionFile[] {new ModUpdater.VersionFile()};
        return version;
    }

    private String json(String id, String date, String fileName, String sha1, String dependencies) {
        String url = "https://cdn.modrinth.com/" + fileName;
        return "{'id': '" + id + "', 'version_number': '" + id + "', 'version_type': 'release', 'date_published': '" + date + "T00:00:00Z',"
                + "'files': [{'url': '" + url + "', 'filename': '" + fileName + "', 'primary': true, 'hashes': {'sha1': '" + sha1 + "'}}],"
                + "'dependencies': [" + dependencies + "]}";
    }

    private ProjectInfo install(String slug, String fileName, String project, String version) throws IOException {
        ProjectInfo info = new ProjectInfo();
        info.slug = slug;
        info.fileName = fileName;
        info.version = version;
        info.download_link = "https://cdn.modrinth.com/data/" + project + "/versions/" + version + "/file.jar";
        FileUtils.write(info.file(instance.gameDir), "old", StandardCharsets.UTF_8);
        ProjectInfo[] projects = Arrays.copyOf(instance.toArray(), instance.toArray().length + 1);
        projects[projects.length - 1] = info;
        instance.extProjects = projects;
        return info;
    }

    private ModUpdater.Result update() {
        return new ModUpdater(instance, new ModUpdater.Source() {
            @Override
            public <T> T get(String endpoint, Class<T> type) throws IOException {
                String answer = answers.get(endpoint.replaceAll("\\?.*", ""));
                if (answer == null) throw new IOException("Not expected: " + endpoint);
                if (endpoint.contains("?")) assertTrue(endpoint, endpoint.contains("26.2"));
                return new Gson().fromJson(answer, type);
            }

            /** Each file has its own path as the content */
            @Override
            public void download(String url, File target) throws IOException {
                FileUtils.write(target, url.replace("https://cdn.modrinth.com", ""), StandardCharsets.UTF_8);
            }
        }).update();
    }

    private static String sha1(String content) {
        return DigestUtils.sha1Hex(content);
    }

    private String[] modFiles() {
        String[] files = new File(instance.gameDir, "mods").list();
        Arrays.sort(files);
        return files;
    }

    @Test
    public void staysAsStableAsTheInstalledVersion() {
        ModUpdater.ModVersion release = version("r1", "release", "2026-01-01");
        ModUpdater.ModVersion beta = version("b1", "beta", "2026-02-01");
        ModUpdater.ModVersion newBeta = version("b2", "beta", "2026-03-01");
        ModUpdater.ModVersion[] versions = {newBeta, beta, release};
        assertNull(ModUpdater.findUpdate(versions, "r1"));
        assertEquals("b2", ModUpdater.findUpdate(versions, "b1").id);
        assertNull(ModUpdater.findUpdate(versions, "b2"));
        // The installed version is for another Minecraft
        assertEquals("r1", ModUpdater.findUpdate(versions, "other").id);
        assertNull(ModUpdater.findUpdate(new ModUpdater.ModVersion[] {beta}, "other"));
    }

    @Test
    public void updatesOnlyWhatThePlayerAdded() throws IOException {
        install("Sodium", "sodium.jar", "AANobbMI", "1");
        install("from-a-pack", null, "PACK", "1");
        ProjectInfo added = install("jade", "jade-1.jar", "JADE", "1");
        answers.put("project/JADE/version", "[" + json("2", "2026-02-01", "jade-2.jar", sha1("/jade-2.jar"), "") + ","
                + json("1", "2026-01-01", "jade-1.jar", "", "") + "]");

        ModUpdater.Result result = update();
        assertEquals("Updated: jade.", result.describe());
        assertEquals(1, result.checked);
        assertEquals("2", added.version);
        assertArrayEquals(new String[] {"from-a-pack.jar", "jade-2.jar.jar", "sodium.jar.jar"}, modFiles());
        assertEquals("/jade-2.jar", FileUtils.readFileToString(added.file(instance.gameDir), StandardCharsets.UTF_8));
    }

    @Test
    public void aModThatIsOffStaysOff() throws IOException {
        ProjectInfo added = install("jade", "jade-1.jar", "JADE", "1");
        assertTrue(added.file(instance.gameDir).delete());
        added.disabled = true;
        FileUtils.write(added.file(instance.gameDir), "old", StandardCharsets.UTF_8);
        answers.put("project/JADE/version", "[" + json("2", "2026-02-01", "jade-2.jar", sha1("/jade-2.jar"), "") + "]");
        update();
        assertArrayEquals(new String[] {"jade-2.jar.jar.disabled"}, modFiles());
    }

    @Test
    public void keepsTheOldFileWhenTheNewOneIsDamaged() throws IOException {
        ProjectInfo added = install("jade", "jade-1.jar", "JADE", "1");
        answers.put("project/JADE/version", "[" + json("2", "2026-02-01", "jade-2.jar", sha1("something else"), "") + "]");
        assertEquals("No mod was updated. Failed: jade.", update().describe());
        assertEquals("1", added.version);
        assertArrayEquals(new String[] {"jade-1.jar.jar"}, modFiles());
    }

    @Test
    public void installsWhatANewVersionNeeds() throws IOException {
        install("Sodium", null, "AANobbMI", "1");
        install("jade", "jade-1.jar", "JADE", "1");
        answers.put("project/JADE/version", "[" + json("2", "2026-02-01", "jade-2.jar", sha1("/jade-2.jar"),
                "{'project_id': 'AANobbMI', 'dependency_type': 'required'}, {'project_id': 'LIB', 'dependency_type': 'required'},"
                        + "{'project_id': 'OTHER', 'dependency_type': 'optional'}") + "]");
        answers.put("project/LIB", "{'slug': 'library'}");
        answers.put("project/LIB/version", "[" + json("l", "2026-02-01", "library.jar", sha1("/library.jar"), "") + "]");
        assertEquals("Updated: jade. Also needed and installed: library.", update().describe());
        assertArrayEquals(new String[] {"Sodium.jar", "jade-2.jar.jar", "library.jar.jar"}, modFiles());
        assertEquals(3, instance.extProjects.length);
    }

    @Test
    public void doesNotUpdateWithoutWhatItNeeds() throws IOException {
        install("jade", "jade-1.jar", "JADE", "1");
        answers.put("project/JADE/version", "[" + json("2", "2026-02-01", "jade-2.jar", sha1("/jade-2.jar"),
                "{'project_id': 'LIB', 'dependency_type': 'required'}") + "]");
        answers.put("project/LIB", "{'slug': 'library'}");
        answers.put("project/LIB/version", "[]");
        assertEquals("No mod was updated. Failed: jade.", update().describe());
        assertArrayEquals(new String[] {"jade-1.jar.jar"}, modFiles());
    }
}
