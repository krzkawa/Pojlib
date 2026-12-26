package pojlib;

import android.app.Activity;

import com.google.common.collect.Lists;

import org.apache.commons.io.FileUtils;

import java.io.File;
import java.io.IOException;
import java.nio.file.FileVisitResult;
import java.nio.file.FileVisitor;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.attribute.BasicFileAttributes;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Locale;
import java.util.concurrent.CompletableFuture;
import java.util.function.Consumer;

import pojlib.account.MinecraftAccount;
import pojlib.engine.GameInstaller;
import pojlib.install.FabricMeta;
import pojlib.install.Installer;
import pojlib.install.MinecraftMeta;
import pojlib.install.Modpack;
import pojlib.install.QuiltMeta;
import pojlib.install.VersionInfo;
import pojlib.util.Constants;
import pojlib.util.FileUtil;
import pojlib.util.WorldBackups;
import pojlib.util.VLoader;
import pojlib.util.download.DownloadManager;
import pojlib.util.json.MinecraftInstances;
import pojlib.util.json.ProjectInfo;
import pojlib.util.GsonUtils;
import pojlib.util.JREUtils;
import pojlib.util.Logger;
import pojlib.util.json.ModrinthIndexJson;

public class InstanceHandler {
    public static final String MODS = Constants.LISTS_URL + "/mods.json";
    public static final String DEV_MODS = Constants.LISTS_URL + "/devmods.json";

    public static MinecraftInstances.Instance create(Activity activity, MinecraftInstances instances, String instanceName, String userHome, String modLoader, String mrpackFilePath, String imageURL) {
        File mrpackJson = new File(Constants.USER_HOME + "/instances/" + instanceName.toLowerCase(Locale.ROOT).replaceAll(" ", "_") + "/setup/modrinth.index.json");

        mrpackJson.getParentFile().mkdirs();
        File setupFile = new File(Constants.USER_HOME + "/instances/" + instanceName.toLowerCase(Locale.ROOT).replaceAll(" ", "_") + "/setup");
        FileUtil.unzipArchive(mrpackFilePath, setupFile.getPath());

        ModrinthIndexJson index = GsonUtils.jsonFileToObject(mrpackJson.getAbsolutePath(), ModrinthIndexJson.class);
        if(index == null) {
            Logger.getInstance().appendToLog("Couldn't install the modpack with path " + mrpackJson.getAbsolutePath());
            return null;
        }

        return create(activity, instances, instanceName, userHome, false, index.dependencies.minecraft, modLoader, imageURL, (instance) -> {
            if (instance.extProjects == null) {
                instance.extProjects = new ProjectInfo[0];
            }
            ArrayList<ProjectInfo> mods = Lists.newArrayList(instance.extProjects);
            mods.addAll(Modpack.mods(index, instance.listedCoreMods()));
            instance.extProjects = mods.toArray(new ProjectInfo[0]);
            try {
                Modpack.copyOverrides(setupFile, new File(instance.gameDir));
            } catch (IOException e) {
                throw new RuntimeException(e);
            }
            Modpack.downloadOtherFiles(index, new File(instance.gameDir));
            instance.updateMods(instances);
            GsonUtils.objectToJsonFile(userHome + "/instances.json", instances);
        });
    }

    //creates a new instance of a minecraft version, install game + mod loader, stores non login related launch info to json
    public static MinecraftInstances.Instance create(Activity activity, MinecraftInstances instances, String instanceName, String gameDir, boolean useDefaultMods, String minecraftVersion, String modLoader, String imageURL, Consumer<MinecraftInstances.Instance> postInstall) {
        File instancesFile = new File(gameDir + "/instances.json");
        if (instancesFile.exists()) {
            for (MinecraftInstances.Instance instance : instances.instances) {
                if (instance.instanceName.equals(instanceName)) {
                    Logger.getInstance().appendToLog("Instance " + instanceName + " already exists! Using original instance.");
                    return instance;
                }
            }
        }

        Logger.getInstance().appendToLog("Creating new instance: " + instanceName);

        MinecraftInstances.Instance instance = new MinecraftInstances.Instance();
        instance.instanceName = instanceName;
        instance.instanceImageURL = imageURL;
        instance.versionName = minecraftVersion;
        instance.gameDir = Constants.USER_HOME + "/instances/" + instanceName.toLowerCase(Locale.ROOT).replaceAll(" ", "_");
        instance.defaultMods = useDefaultMods;

        File gameDirFile = new File(instance.gameDir);
        if(!gameDirFile.exists()) {
            gameDirFile.mkdirs();
        }

        VersionInfo modLoaderVersionInfo = null;
        switch (modLoader) {
            case "Fabric": {
                FabricMeta.FabricVersion fabricVersion = FabricMeta.getLatestVersion();
                assert fabricVersion != null;
                modLoaderVersionInfo = FabricMeta.getVersionInfo(fabricVersion, minecraftVersion);
                break;
            }
            case "Quilt": {
                QuiltMeta.QuiltVersion quiltVersion = QuiltMeta.getLatestVersion();
                assert quiltVersion != null;
                modLoaderVersionInfo = QuiltMeta.getVersionInfo(quiltVersion, minecraftVersion);
                break;
            }
            default:
                // Forge and NeoForge need their installer to be run, which the launcher can't do yet
                throw new UnsupportedOperationException("The mod loader " + modLoader + " is not supported yet");
        }

        if (modLoaderVersionInfo == null || modLoaderVersionInfo.libraries == null) {
            throw new IllegalArgumentException(modLoader + " is not available for Minecraft " + minecraftVersion);
        }
        MinecraftMeta.cacheVersionInfo(modLoaderVersionInfo);
        instance.loaderProfile = modLoaderVersionInfo.id;

        VersionInfo minecraftVersionInfo = MinecraftMeta.getVersionInfo(minecraftVersion);
        instance.versionType = minecraftVersionInfo.type;
        instance.mainClass = modLoaderVersionInfo.mainClass;

        // Install minecraft
        VersionInfo finalModLoaderVersionInfo = modLoaderVersionInfo;

        if(instances.instances == null) {
            instances.instances = new MinecraftInstances.Instance[0];
        }

        ArrayList<MinecraftInstances.Instance> instances1 = Lists.newArrayList(instances.instances);
        instances1.add(instance);
        instances.instances = instances1.toArray(new MinecraftInstances.Instance[0]);

        CompletableFuture.supplyAsync(() ->
        {
            try {
                Installer.moveLocalAssets(activity, instance);
                GameInstaller.install(activity, instance, minecraftVersionInfo, finalModLoaderVersionInfo);
            } catch (Exception e) {
                // The next launch tries again
                Logger.getInstance().appendToLog("Couldn't install " + instanceName + ": " + e);
                e.printStackTrace();
            }
            instance.assetIndex = minecraftVersionInfo.assetIndex.id;

            try {
                // Write instance to json file
                instance.updateMods(instances);
                GsonUtils.objectToJsonFile(gameDir + "/instances.json", instances);

                if(postInstall != null)
                    postInstall.accept(instance);
            } catch (RuntimeException e) {
                Logger.getInstance().appendToLog("Couldn't finish " + instanceName + ": " + e);
            } finally {
                // The launcher keeps the Play button disabled until the downloads are done
                DownloadManager.reset();
            }
            Logger.getInstance().appendToLog("Finished Creating Instance!");
            return null;
        });

        return instance;
    }

    // Load an instance from json
    public static MinecraftInstances load(String gameDir) {
        MinecraftInstances instances;
        try {
            instances = GsonUtils.jsonFileToObject(gameDir + "/instances.json", MinecraftInstances.class);
        } catch (Exception e) {
            instances = new MinecraftInstances();
            instances.instances = new MinecraftInstances.Instance[0];
        }
        if(instances == null) {
            instances = new MinecraftInstances();
            instances.instances = new MinecraftInstances.Instance[0];
            GsonUtils.objectToJsonFile(gameDir + "/instances.json", instances);
        }

        return instances;
    }

    public static void addExtraProject(MinecraftInstances instances, MinecraftInstances.Instance instance, String name, String fileName, String version, String url, String type) {
        ProjectInfo info = new ProjectInfo();
        info.slug = name;
        info.fileName = fileName;
        info.download_link = url;
        info.version = version;
        info.type = type;

        if(instance.extProjects == null) {
            instance.extProjects = new ProjectInfo[0];
        }

        ArrayList<ProjectInfo> mods = Lists.newArrayList(instance.extProjects);
        mods.add(info);
        instance.extProjects = mods.toArray(mods.toArray(new ProjectInfo[0]));

        GsonUtils.objectToJsonFile(Constants.USER_HOME + "/instances.json", instances);
    }

    public static boolean hasExtraProject(MinecraftInstances.Instance instance, String name) {
        for(ProjectInfo info : instance.toArray()) {
            if(info.slug.equalsIgnoreCase(name)) {
                return true;
            }
        }

        return false;
    }

    private static boolean isCoreMod(MinecraftInstances.Instance instance, ProjectInfo oldInfo) {
        return instance.listedCoreMods().stream().anyMatch((mod) -> mod.slug.equals(oldInfo.slug));
    }

    /**
     * Turn a mod off without deleting it, or on again. The loader ignores files that don't end with .jar.
     *
     * @return false if it's a core mod or the file couldn't be renamed
     */
    public static boolean setModEnabled(MinecraftInstances instances, MinecraftInstances.Instance instance, String name, boolean enabled) {
        ProjectInfo info = Arrays.stream(instance.toArray()).filter(mod -> mod.slug.equalsIgnoreCase(name)).findFirst().orElse(null);
        if(info == null || isCoreMod(instance, info)) {
            return false;
        }
        if(info.disabled != enabled) {
            return true;
        }

        File before = info.file(instance.gameDir);
        info.disabled = !enabled;
        File after = info.file(instance.gameDir);
        // A mod that isn't downloaded yet gets the right name later
        if(before.exists()) {
            after.delete();
            if(!before.renameTo(after)) {
                info.disabled = enabled;
                Logger.getInstance().appendToLog("Couldn't rename " + before);
                return false;
            }
        }
        GsonUtils.objectToJsonFile(Constants.USER_HOME + "/instances.json", instances);
        return true;
    }

    static File instanceDir(String instanceName) {
        return new File(Constants.USER_HOME + "/instances/" + instanceName.toLowerCase(Locale.ROOT).replaceAll(" ", "_"));
    }

    /** Copies an instance with its worlds, mods and settings, and adds the copy to the list */
    public static MinecraftInstances.Instance copy(MinecraftInstances instances, MinecraftInstances.Instance instance) throws IOException {
        String name = instance.instanceName + " copy";
        for(int number = 2; instances.load(name) != null || instanceDir(name).exists(); number++) {
            name = instance.instanceName + " copy " + number;
        }

        File source = new File(instance.gameDir);
        File target = instanceDir(name);
        long size = FileUtils.sizeOfDirectory(source);
        if(source.getUsableSpace() - size < WorldBackups.RESERVED_SPACE) {
            throw new IOException("There isn't enough free space for a copy. It needs " + size / 1_000_000 + " MB.");
        }
        try {
            // Logs only tell what happened in the original
            File logs = new File(source, "logs");
            File crashReports = new File(source, "crash-reports");
            FileUtils.copyDirectory(source, target, file -> !file.equals(logs) && !file.equals(crashReports));
        } catch (IOException e) {
            FileUtils.deleteQuietly(target);
            throw e;
        }

        MinecraftInstances.Instance copy = GsonUtils.GLOBAL_GSON.fromJson(GsonUtils.GLOBAL_GSON.toJson(instance), MinecraftInstances.Instance.class);
        copy.instanceName = name;
        copy.gameDir = target.getPath();
        ArrayList<MinecraftInstances.Instance> list = Lists.newArrayList(instances.instances);
        list.add(copy);
        instances.instances = list.toArray(new MinecraftInstances.Instance[0]);
        GsonUtils.objectToJsonFile(Constants.USER_HOME + "/instances.json", instances);
        return copy;
    }

    public static boolean removeExtraProject(MinecraftInstances instances, MinecraftInstances.Instance instance, String name) {
        ProjectInfo oldInfo = Arrays.stream(instance.toArray()).filter(info -> info.slug.equalsIgnoreCase(name)).findFirst().orElse(null);

        if(oldInfo != null) {
            if(isCoreMod(instance, oldInfo)) {
                return false;
            }

            // Delete the mod
            oldInfo.file(instance.gameDir).delete();

            ArrayList<ProjectInfo> mods = Lists.newArrayList(instance.extProjects);
            mods.remove(oldInfo);
            instance.extProjects = mods.toArray(mods.toArray(new ProjectInfo[0]));
            GsonUtils.objectToJsonFile(Constants.USER_HOME + "/instances.json", instances);
            return true;
        }

        return false;
    }

    // Return true if instance was deleted
    public static boolean delete(MinecraftInstances instances, MinecraftInstances.Instance instance) throws IOException {
        File instanceDir = new File(instance.gameDir);
        Files.walkFileTree(instanceDir.toPath(), new FileVisitor<Path>() {
            @Override
            public FileVisitResult preVisitDirectory(Path dir, BasicFileAttributes attrs) throws IOException {
                return FileVisitResult.CONTINUE;
            }

            @Override
            public FileVisitResult visitFile(Path file, BasicFileAttributes attrs) throws IOException {
                Files.delete(file);
                return FileVisitResult.CONTINUE;
            }

            @Override
            public FileVisitResult visitFileFailed(Path file, IOException exc) throws IOException {
                return FileVisitResult.CONTINUE;
            }

            @Override
            public FileVisitResult postVisitDirectory(Path dir, IOException exc) throws IOException {
                Files.delete(dir);
                return FileVisitResult.CONTINUE;
            }
        });

        ArrayList<MinecraftInstances.Instance> instances1 = Lists.newArrayList(instances.instances);
        instances1.remove(instance);
        instances.instances = instances1.toArray(new MinecraftInstances.Instance[0]);
        GsonUtils.objectToJsonFile(Constants.USER_HOME + "/instances.json", instances);

        return instanceDir.delete();
    }

    public static void launchInstance(Activity activity, MinecraftAccount account, MinecraftInstances.Instance instance) {
        try {
            API.currentInstance = instance;
            JREUtils.redirectAndPrintJRELog();
            VLoader.setAndroidInitInfo(activity);
            JREUtils.launchJavaVM(activity, account, instance);
        } catch (Throwable e) {
            e.printStackTrace();
        }
    }
}