package pojlib;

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

import pojlib.util.Constants;
import pojlib.util.json.MinecraftInstances;
import pojlib.util.json.ProjectInfo;

public class InstanceHandlerTest {
    @Rule
    public TemporaryFolder folder = new TemporaryFolder();
    private MinecraftInstances instances;
    private MinecraftInstances.Instance instance;

    @Before
    public void setUp() throws IOException {
        Constants.USER_HOME = folder.getRoot().getPath();
        instance = new MinecraftInstances.Instance();
        instance.instanceName = "My Pack";
        instance.versionName = "26.2";
        instance.gameDir = InstanceHandler.instanceDir("My Pack").getPath();
        instance.extProjects = new ProjectInfo[] {mod("Vivecraft"), mod("Sodium")};
        instances = new MinecraftInstances();
        instances.instances = new MinecraftInstances.Instance[] {instance};
        write("saves/New World/level.dat");
        write("logs/latest.log");
        FileUtils.write(new File(folder.getRoot(), "mods.json"),
                "{'versions': [{'name': '26.2', 'coreMods': [{'slug': 'Vivecraft'}], 'defaultMods': [{'slug': 'Sodium'}]}]}", StandardCharsets.UTF_8);
    }

    private ProjectInfo mod(String slug) throws IOException {
        ProjectInfo info = new ProjectInfo();
        info.slug = slug;
        write("mods/" + slug + ".jar");
        return info;
    }

    private void write(String path) throws IOException {
        FileUtils.write(new File(instance.gameDir, path), path, StandardCharsets.UTF_8);
    }

    private boolean exists(String path) {
        return new File(instance.gameDir, path).exists();
    }

    @Test
    public void turnsAModOffAndOn() {
        assertTrue(InstanceHandler.setModEnabled(instances, instance, "sodium", false));
        assertTrue(exists("mods/Sodium.jar.disabled"));
        assertFalse(exists("mods/Sodium.jar"));
        assertTrue(InstanceHandler.load(Constants.USER_HOME).load("My Pack").extProjects[1].disabled);

        assertTrue(InstanceHandler.setModEnabled(instances, instance, "sodium", true));
        assertTrue(exists("mods/Sodium.jar"));
        assertFalse(exists("mods/Sodium.jar.disabled"));
    }

    @Test
    public void coreModsStayOn() {
        assertFalse(InstanceHandler.setModEnabled(instances, instance, "vivecraft", false));
        assertTrue(exists("mods/Vivecraft.jar"));
    }

    @Test
    public void deletesAModThatIsOff() {
        InstanceHandler.setModEnabled(instances, instance, "sodium", false);
        assertTrue(InstanceHandler.removeExtraProject(instances, instance, "sodium"));
        assertFalse(exists("mods/Sodium.jar.disabled"));
    }

    @Test
    public void copiesAnInstance() throws IOException {
        MinecraftInstances.Instance copy = InstanceHandler.copy(instances, instance);
        assertEquals("My Pack copy", copy.instanceName);
        assertTrue(new File(copy.gameDir, "saves/New World/level.dat").exists());
        assertFalse(new File(copy.gameDir, "logs").exists());
        assertEquals("My Pack copy 2", InstanceHandler.copy(instances, instance).instanceName);

        // The original doesn't change with its copy
        InstanceHandler.setModEnabled(instances, copy, "sodium", false);
        assertFalse(instance.extProjects[1].disabled);
        assertTrue(exists("mods/Sodium.jar"));
        assertEquals(3, InstanceHandler.load(Constants.USER_HOME).toArray().length);
    }
}
