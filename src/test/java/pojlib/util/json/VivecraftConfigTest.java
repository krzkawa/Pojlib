package pojlib.util.json;

import static org.junit.Assert.assertEquals;

import com.google.gson.JsonObject;

import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import java.io.File;

import pojlib.util.GsonUtils;

public class VivecraftConfigTest {
    @Rule
    public TemporaryFolder folder = new TemporaryFolder();

    private JsonObject check() {
        MinecraftInstances.Instance instance = new MinecraftInstances.Instance();
        instance.gameDir = folder.getRoot().getPath();
        MinecraftInstances.CheckVivecraftConfig(instance);
        return GsonUtils.jsonFileToObject(config().getPath(), JsonObject.class);
    }

    private File config() {
        return new File(folder.getRoot(), "config/vivecraft-client-config.json");
    }

    @Test
    public void turnsVrOnWithoutAConfig() {
        JsonObject config = check();
        assertEquals("OPENXR", config.get("stereoProviderPluginID").getAsString());
        assertEquals("true", config.get("vrEnabled").getAsString());
    }

    @Test
    public void keepsThePlayersSettings() {
        JsonObject config = new JsonObject();
        config.addProperty("walkMultiplier", "2.0");
        config.addProperty("vrEnabled", "false");
        GsonUtils.objectToJsonFile(config().getPath(), config);

        config = check();
        assertEquals("2.0", config.get("walkMultiplier").getAsString());
        assertEquals("true", config.get("vrEnabled").getAsString());
    }
}
