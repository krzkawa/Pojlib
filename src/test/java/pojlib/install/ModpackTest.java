package pojlib.install;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;

import com.google.gson.Gson;

import org.apache.commons.io.FileUtils;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.Collections;

import pojlib.util.json.ModrinthIndexJson;
import pojlib.util.json.ProjectInfo;

public class ModpackTest {
    @Rule
    public TemporaryFolder folder = new TemporaryFolder();

    private static String file(String path, String project, String client) {
        return "{'path': '" + path + "', 'env': {'client': '" + client + "', 'server': 'required'},"
                + "'downloads': ['https://cdn.modrinth.com/data/" + project + "/versions/1/file']}";
    }

    @Test
    public void takesTheModsForTheClientWithoutCoreMods() {
        ModrinthIndexJson index = new Gson().fromJson("{'files': [" + String.join(",",
                file("mods/jade-1.2.jar", "JADE", "required"),
                file("mods/server-only.jar", "SERVER", "unsupported"),
                file("mods/fabric-api-0.1.jar", "P7dR8mSH", "required"),
                file("mods/vivecraft-1.jar", "wGoQDPN5", "required"),
                file("resourcepacks/mods.zip", "PACK", "required"),
                "{'path': 'mods/no-env.jar', 'downloads': ['https://example.com/a.jar']}") + "]}", ModrinthIndexJson.class);
        ProjectInfo fabricApi = new ProjectInfo();
        fabricApi.slug = "Fabric-API";
        fabricApi.download_link = "https://cdn.modrinth.com/data/P7dR8mSH/versions/2/fabric-api.jar";

        assertArrayEquals(new String[] {"jade-1", "no-env"},
                Modpack.mods(index, Collections.singletonList(fabricApi)).stream().map(mod -> mod.slug).toArray());
    }

    @Test
    public void settingsForTheClientReplaceTheOthers() throws IOException {
        File pack = folder.newFolder("setup");
        File gameDir = folder.newFolder("game");
        FileUtils.write(new File(pack, "overrides/config/a.json"), "both", StandardCharsets.UTF_8);
        FileUtils.write(new File(pack, "overrides/options.txt"), "both", StandardCharsets.UTF_8);
        FileUtils.write(new File(pack, "client-overrides/options.txt"), "client", StandardCharsets.UTF_8);
        FileUtils.write(new File(pack, "server-overrides/server.txt"), "server", StandardCharsets.UTF_8);
        Modpack.copyOverrides(pack, gameDir);
        assertEquals("both", FileUtils.readFileToString(new File(gameDir, "config/a.json"), StandardCharsets.UTF_8));
        assertEquals("client", FileUtils.readFileToString(new File(gameDir, "options.txt"), StandardCharsets.UTF_8));
        assertFalse(new File(gameDir, "server.txt").exists());
    }

    @Test
    public void neverWritesOutsideOfTheInstance() throws IOException {
        File gameDir = folder.newFolder("game");
        ModrinthIndexJson index = new Gson().fromJson("{'files': [" + file("../outside.zip", "A", "required") + "]}", ModrinthIndexJson.class);
        Modpack.downloadOtherFiles(index, gameDir);
        assertArrayEquals(new String[] {"game"}, folder.getRoot().list());
    }
}
