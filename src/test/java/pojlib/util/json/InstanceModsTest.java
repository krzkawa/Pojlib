package pojlib.util.json;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;

import org.junit.Test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

public class InstanceModsTest {
    private static ProjectInfo[] mods(String... slugs) {
        ProjectInfo[] mods = new ProjectInfo[slugs.length];
        for (int i = 0; i < slugs.length; i++) {
            mods[i] = new ProjectInfo();
            mods[i].slug = slugs[i];
        }
        return mods;
    }

    private static List<String> slugs(List<ProjectInfo> mods) {
        List<String> slugs = new ArrayList<>();
        for (ProjectInfo mod : mods) {
            slugs.add(mod.slug);
        }
        return slugs;
    }

    private static MinecraftInstances.Instance instance(String... installed) {
        MinecraftInstances.Instance instance = new MinecraftInstances.Instance();
        instance.versionName = "26.2";
        instance.defaultMods = true;
        instance.extProjects = mods(installed);
        return instance;
    }

    private static ModsJson list(String... defaultMods) {
        ModsJson.Version version = new ModsJson.Version();
        version.name = "26.2";
        version.coreMods = mods("Vivecraft");
        version.defaultMods = mods(defaultMods);
        ModsJson list = new ModsJson();
        list.versions = new ModsJson.Version[] {version};
        return list;
    }

    @Test
    public void addsOnlyModsThatAreNewInTheList() {
        MinecraftInstances.Instance instance = instance("Vivecraft", "Sodium", "My-Own-Mod");
        // The player removed Lithium
        instance.setKnownMods(instance.listedMods(list("Sodium", "Lithium")));
        assertEquals(Collections.singletonList("Ferrite-Core"),
                slugs(instance.findNewMods(instance.listedMods(list("Sodium", "Lithium", "Ferrite-Core")))));
    }

    @Test
    public void keepsAModThatThePlayerAlreadyAdded() {
        MinecraftInstances.Instance instance = instance("Vivecraft", "Ferrite-Core");
        instance.setKnownMods(instance.listedMods(list()));
        assertEquals(0, instance.findNewMods(instance.listedMods(list("Ferrite-Core"))).size());
    }

    @Test
    public void addsNothingWithoutAnOlderList() {
        MinecraftInstances.Instance instance = instance("Vivecraft");
        assertEquals(0, instance.findNewMods(instance.listedMods(list("Sodium"))).size());
    }

    @Test
    public void leavesOutDefaultModsWhenTheyAreOff() {
        MinecraftInstances.Instance instance = instance("Vivecraft");
        instance.defaultMods = false;
        assertEquals(Arrays.asList("Vivecraft"), slugs(instance.listedMods(list("Sodium"))));
        instance.versionName = "1.21.11";
        assertNull(instance.listedMods(list("Sodium")));
    }
}
