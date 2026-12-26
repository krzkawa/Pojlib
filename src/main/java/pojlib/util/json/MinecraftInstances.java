package pojlib.util.json;

import com.google.gson.JsonObject;
import com.google.gson.JsonPrimitive;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import pojlib.account.MinecraftAccount;
import pojlib.API;
import pojlib.InstanceHandler;
import pojlib.util.Constants;
import pojlib.util.download.DownloadManager;
import pojlib.util.download.DownloadUtils;
import pojlib.util.GsonUtils;
import pojlib.util.Logger;

public class MinecraftInstances {
    public Instance[] instances;

    public Instance load(String name) {
        for(Instance instance : instances) {
            if(instance.instanceName.equals(name)) {
                return instance;
            }
        }

        return null;
    }

    public Instance[] toArray() {
        if(instances == null) {
            return new Instance[0];
        }
        return instances;
    }

    public static void CheckVivecraftConfig(MinecraftInstances.Instance instance) {
        File config = new File(instance.gameDir + "/config/vivecraft-client-config.json");
        try {
            Logger.getInstance().appendToLog("Modifying Vivecraft config for QuestCraft");
            JsonObject obj = GsonUtils.jsonFileToObject(config.getAbsolutePath(), JsonObject.class);
            // Without a config some versions of Vivecraft start with VR turned off. Settings that aren't in it get their default.
            if (obj == null) obj = new JsonObject();

            obj.addProperty("stereoProviderPluginID", "OPENXR");
            obj.addProperty("alwaysShowUpdates", "false");
            obj.addProperty("vrEnabled", "true");
            obj.addProperty("vrToggleButtonEnabled", "false");
            obj.addProperty("disableGarbageCollectorMessage", "true");
            obj.addProperty("vrHotswitchingEnabled", "false");
            obj.addProperty("seated", "false");

            GsonUtils.objectToJsonFile(config.getAbsolutePath(), obj);
        } catch (Exception e) {
            Logger.getInstance().appendToLog("Failed to modify Vivecraft config");
            e.printStackTrace();
        }
    }

    public static class Instance {
        public String instanceName;
        public String instanceImageURL;
        public String versionName;
        public String versionType;
        public String classpath;
        public String gameDir;
        public String assetIndex;
        public String assetsDir;
        public String mainClass;
        public String extraNatives;
        public ProjectInfo[] extProjects;
        public boolean defaultMods;
        /**
         * The slugs in the mod list at the last update. A mod that isn't here is new in the list and gets installed.
         * One that is here, but not in extProjects, was removed by the player. Older instances don't have this yet.
         */
        public String[] knownMods;

        // Launch info for the engine, see GameInstaller. Instances of older versions don't have it yet.
        public int engineVersion;
        public int javaVersion;
        /** The id of the mod loader's version json */
        public String loaderProfile;
        /** The JVM arguments that the version jsons ask for */
        public String[] jvmArguments;

        /** The arguments for the game itself, after the main class */
        public List<String> generateGameArgs(MinecraftAccount account) {
            List<String> args = new ArrayList<>(Arrays.asList(
                    "--username", account.username, "--version", versionName, "--gameDir", gameDir,
                    "--assetsDir", assetsDir, "--assetIndex", assetIndex, "--uuid", account.uuid.replace("-", ""),
                    "--accessToken", account.accessToken, "--userType", account.isOffline ? "legacy" : account.userType, "--versionType", "release"));
            if (account.isDemoMode) {
                args.add("--demo");
            }
            if (API.quickPlayWorld != null) {
                args.addAll(Arrays.asList("--quickPlaySingleplayer", API.quickPlayWorld));
            }

            return args;
        }

        public ProjectInfo[] toArray() {
            if(extProjects == null) {
                return new ProjectInfo[0];
            }
            return extProjects;
        }

        public ModsJson parseModsJson(String jsonPath) {
            return GsonUtils.jsonFileToObject(jsonPath, ModsJson.class);
        }

        private ModsJson downloadCurrentModsJson(String userHome) throws Exception {
            File mods = new File(userHome + "/new_mods.json");
            if(API.developerMods) {
                DownloadUtils.downloadFile(InstanceHandler.DEV_MODS, mods);
            } else {
                DownloadUtils.downloadFile(InstanceHandler.MODS, mods);
            }

            return parseModsJson(mods.getAbsolutePath());
        }

        private void removeModByType(List<ProjectInfo> oldMods, List<ProjectInfo> newMods) {
            ArrayList<ProjectInfo> removedMods = new ArrayList<>();

            for(ProjectInfo oldMod : oldMods) {
                boolean exists = false;
                for(ProjectInfo newMod : newMods) {
                    if(!oldMod.slug.equals(newMod.slug)) {
                        continue;
                    }
                    exists = true;
                    break;
                }

                if(!exists) {
                    removedMods.add(oldMod);
                }
            }

            ArrayList<ProjectInfo> newExtProjects = new ArrayList<>();
            for(ProjectInfo extProject : extProjects) {
                boolean remove = false;
                for(ProjectInfo removedMod : removedMods) {
                    if (extProject.slug.equals(removedMod.slug)) {
                        remove = true;
                        break;
                    }
                }
                if(!remove) {
                    newExtProjects.add(extProject);
                } else {
                    boolean legacyMod = extProject.fileName == null;
                    File mod = new File(
                            gameDir + (extProject.type.equals("mod") ? "/mods" : "/resourcepacks"),
                            (legacyMod ? extProject.slug : extProject.fileName) + (extProject.type.equals("resourcepack") ? ".zip" : ".jar")
                    );
                    if(mod.exists()) {
                        mod.delete();
                    }
                }
            }
            extProjects = newExtProjects.toArray(new ProjectInfo[0]);
        }

        private void removeOldMods(ModsJson oldMods, ModsJson newMods) {
            for(ModsJson.Version oldVersion : oldMods.versions) {
                if(!versionName.equals(oldVersion.name)) {
                    continue;
                }

                for(ModsJson.Version newVersion : newMods.versions) {
                    if(!versionName.equals(newVersion.name)) {
                        continue;
                    }

                    ArrayList<ProjectInfo> mergedOldMods = new ArrayList<>();
                    mergedOldMods.addAll(Arrays.asList(oldVersion.coreMods));
                    mergedOldMods.addAll(Arrays.asList(oldVersion.defaultMods));

                    ArrayList<ProjectInfo> mergedNewMods = new ArrayList<>();
                    mergedNewMods.addAll(Arrays.asList(newVersion.coreMods));
                    mergedNewMods.addAll(Arrays.asList(newVersion.defaultMods));

                    if(defaultMods) {
                        removeModByType(mergedOldMods, mergedNewMods);
                    } else {
                        removeModByType(Arrays.asList(oldVersion.coreMods), Arrays.asList(newVersion.coreMods));
                    }
                    break;
                }
            }
        }

        private void updateModByType(List<ProjectInfo> newMods) throws IOException {
            ArrayList<ProjectInfo> newExtMods = new ArrayList<>();
            for(ProjectInfo extMod : extProjects) {
                boolean manual = true;
                for(ProjectInfo newMod : newMods) {
                    if(!extMod.slug.equals(newMod.slug)) {
                        continue;
                    }
                    manual = false;
                    boolean legacyMod = newMod.fileName == null;
                    File mod = new File(
                            gameDir + (newMod.type.equals("mod") ? "/mods" : "/resourcepacks"),
                            (legacyMod ? newMod.slug : newMod.fileName) + (newMod.type.equals("resourcepack") ? ".zip" : ".jar")
                    );
                    if(!mod.exists() || !extMod.version.equals(newMod.version)) {
                        DownloadUtils.downloadFile(newMod.download_link, mod);
                        extMod = newMod;
                        break;
                    }
                }
                if(manual) {
                    boolean legacyMod = extMod.fileName == null;
                    File mod = new File(
                            gameDir + (extMod.type.equals("mod") ? "/mods" : "/resourcepacks"),
                            (legacyMod ? extMod.slug : extMod.fileName) + (extMod.type.equals("resourcepack") ? ".zip" : ".jar")
                    );
                    if(!mod.exists()) {
                        DownloadUtils.downloadFile(extMod.download_link, mod, 0);
                    }
                }
                newExtMods.add(extMod);
            }

            extProjects = newExtMods.toArray(new ProjectInfo[0]);
        }

        /** The mods of the list for this instance, or null if the list doesn't have its version */
        List<ProjectInfo> listedMods(ModsJson mods) {
            for (ModsJson.Version version : mods.versions) {
                if (versionName.equals(version.name)) {
                    ArrayList<ProjectInfo> listed = new ArrayList<>(Arrays.asList(version.coreMods));
                    if (defaultMods) {
                        listed.addAll(Arrays.asList(version.defaultMods));
                    }
                    return listed;
                }
            }
            return null;
        }

        void setKnownMods(List<ProjectInfo> listed) {
            knownMods = new String[listed.size()];
            for (int i = 0; i < knownMods.length; i++) {
                knownMods[i] = listed.get(i).slug;
            }
        }

        /** The listed mods that were added to the list after the last update of this instance */
        List<ProjectInfo> findNewMods(List<ProjectInfo> listed) {
            ArrayList<ProjectInfo> added = new ArrayList<>();
            if (knownMods == null) {
                return added;
            }
            List<String> present = new ArrayList<>(Arrays.asList(knownMods));
            for (ProjectInfo project : toArray()) {
                present.add(project.slug);
            }
            for (ProjectInfo mod : listed) {
                if (!present.contains(mod.slug)) {
                    added.add(mod);
                }
            }
            return added;
        }

        private void installNewMods(List<ProjectInfo> listed) throws IOException {
            ArrayList<ProjectInfo> projects = new ArrayList<>(Arrays.asList(toArray()));
            for (ProjectInfo mod : findNewMods(listed)) {
                String name = mod.fileName == null ? mod.slug : mod.fileName;
                File file = new File(gameDir + (mod.type.equals("mod") ? "/mods/" : "/resourcepacks/")
                        + name + (mod.type.equals("resourcepack") ? ".zip" : ".jar"));
                DownloadUtils.downloadFile(mod.download_link, file, 0);
                projects.add(mod);
            }
            extProjects = projects.toArray(new ProjectInfo[0]);
        }

        private void downloadAllMods(List<ProjectInfo> newMods) throws IOException {
            for(ProjectInfo newMod : newMods) {
                boolean legacyMod = newMod.fileName == null;
                File mod = new File(
                        gameDir + (newMod.type.equals("mod") ? "/mods" : "/resourcepacks"),
                        (legacyMod ? newMod.slug : newMod.fileName) + (newMod.type.equals("resourcepack") ? ".zip" : ".jar")
                );
                DownloadUtils.downloadFile(newMod.download_link, mod, 0);
            }

            extProjects = newMods.toArray(new ProjectInfo[0]);
        }

        public void updateMods(MinecraftInstances instances) {
            if(extProjects == null) {
                extProjects = new ProjectInfo[0];
            }
            try {
                ModsJson newMods = downloadCurrentModsJson(Constants.USER_HOME);
                ModsJson oldMods = parseModsJson(Constants.USER_HOME + "/mods.json");

                if(oldMods != null) {
                    // The old list is replaced below, so this is the last chance to look at it for every instance
                    for (Instance instance : instances.toArray()) {
                        List<ProjectInfo> listed = instance.knownMods == null ? instance.listedMods(oldMods) : null;
                        if (listed != null) {
                            instance.setKnownMods(listed);
                        }
                    }
                    removeOldMods(oldMods, newMods);
                }

                File modsFolder = new File(gameDir + "/mods");
                List<ProjectInfo> listed = listedMods(newMods);
                if (listed != null) {
                    if (extProjects.length == 0 || !modsFolder.exists()) {
                        downloadAllMods(listed);
                    } else {
                        updateModByType(listed);
                        installNewMods(listed);
                    }
                    setKnownMods(listed);
                }

                GsonUtils.objectToJsonFile(Constants.USER_HOME + "/instances.json", instances);
                File newModsFile = new File(Constants.USER_HOME + "/new_mods.json");
                File modsFile = new File(Constants.USER_HOME + "/mods.json");

                modsFile.delete();
                Files.copy(newModsFile.toPath(), modsFile.toPath());
                newModsFile.delete();
            } catch (Exception e) {
                Logger.getInstance().appendToLog("Mods failed to download! Are you offline?\n" + e);
            }
        }
    }
}
