package pojlib.engine;

import android.app.Activity;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutionException;

import pojlib.install.Installer;
import pojlib.install.MinecraftMeta;
import pojlib.install.VersionInfo;
import pojlib.util.Constants;
import pojlib.util.json.MinecraftInstances;

/** Installs everything an instance needs to run, and records in the instance how to launch it */
public final class GameInstaller {
    /** Bump this when the launch info in instances.json has to be created again */
    private static final int ENGINE_VERSION = 2;
    // Where the LWJGL jar was before the engine was replaced
    private static final String OLD_LWJGL_FOLDER = "/lwjgl3/";

    private GameInstaller() {}

    /** Install or repair the files of an instance. Needs a connection. */
    public static void install(Activity activity, MinecraftInstances.Instance instance) throws IOException, ExecutionException, InterruptedException {
        VersionInfo minecraft = MinecraftMeta.getVersionInfo(instance.versionName);
        if (minecraft == null) throw new IOException("Couldn't get the info of Minecraft " + instance.versionName);

        if (instance.loaderProfile == null) {
            // Created before the mod loader's info was kept, so only its existing classpath is known
            migrate(activity, instance, minecraft);
            return;
        }

        VersionInfo loader = MinecraftMeta.readCachedVersionInfo(instance.loaderProfile);
        if (loader == null) throw new IOException("The info of " + instance.loaderProfile + " is missing");
        install(activity, instance, minecraft, loader);
    }

    public static void install(Activity activity, MinecraftInstances.Instance instance, VersionInfo minecraft, VersionInfo loader) throws IOException, ExecutionException, InterruptedException {
        Substitutions substitutions = Substitutions.read(activity.getAssets());
        InstalledFiles files = installVanillaFiles(minecraft, LibraryResolver.resolve(substitutions, loader, minecraft));

        List<String> classpath = new ArrayList<>(files.libraries);
        classpath.add(Constants.USER_HOME + "/hacks/ResConfHack.jar"); // DNS SRV Resolver fix
        classpath.add(files.client);

        instance.classpath = String.join(File.pathSeparator, classpath);
        instance.mainClass = loader.mainClass;
        instance.assetsDir = files.assets;
        instance.assetIndex = minecraft.assetIndex.id;
        finish(activity, instance, minecraft, VersionArguments.jvmArguments(minecraft, loader));
    }

    /** Without a connection, make sure that an instance that was installed earlier can start */
    public static void prepareOffline(MinecraftInstances.Instance instance) throws IOException {
        if (instance.classpath == null) throw new IOException("The instance was never fully installed");
        if (instance.engineVersion < ENGINE_VERSION) {
            throw new IOException("QuestCraft was updated, and needs a connection once to update this instance");
        }
    }

    /** Move an instance of an older QuestCraft to this engine */
    private static void migrate(Activity activity, MinecraftInstances.Instance instance, VersionInfo minecraft) throws IOException, ExecutionException, InterruptedException {
        List<ResolvedLibrary> libraries = LibraryResolver.resolve(Substitutions.read(activity.getAssets()), minecraft);
        List<String> installed = installVanillaFiles(minecraft, libraries).libraries;

        List<String> lwjgl = new ArrayList<>();
        for (int i = 0; i < libraries.size(); i++) {
            if (Substitutions.appliesTo(MavenCoordinate.parse(libraries.get(i).name))) lwjgl.add(installed.get(i));
        }
        instance.classpath = replaceLwjgl(instance.classpath, lwjgl);
        finish(activity, instance, minecraft, VersionArguments.jvmArguments(minecraft));
    }

    private static void finish(Activity activity, MinecraftInstances.Instance instance, VersionInfo minecraft, List<String> jvmArguments) {
        instance.javaVersion = JavaRuntime.select(requiredJava(minecraft)).majorVersion;
        instance.jvmArguments = jvmArguments.toArray(new String[0]);
        instance.engineVersion = ENGINE_VERSION;
        JnaNatives.install(instance.classpath, activity.getFilesDir());
    }

    /** Swap the LWJGL jars on an existing classpath */
    static String replaceLwjgl(String classpath, List<String> lwjglJars) {
        List<String> entries = new ArrayList<>(lwjglJars);
        for (String entry : classpath.split(File.pathSeparator)) {
            if (entry.isEmpty() || entry.contains(OLD_LWJGL_FOLDER) || entries.contains(entry)) continue;
            entries.add(entry);
        }
        return String.join(File.pathSeparator, entries);
    }

    private static int requiredJava(VersionInfo minecraft) {
        // Only versions before 1.17 can lack this, and they need Java 8
        return minecraft.javaVersion == null ? 8 : minecraft.javaVersion.majorVersion;
    }

    private static final class InstalledFiles {
        String client;
        List<String> libraries;
        String assets;
    }

    private static InstalledFiles installVanillaFiles(VersionInfo minecraft, List<ResolvedLibrary> libraries) throws IOException, ExecutionException, InterruptedException {
        CompletableFuture<String> client = Installer.installClient(minecraft, Constants.USER_HOME);
        CompletableFuture<List<String>> installedLibraries = Installer.installLibraries(libraries, Constants.USER_HOME);
        CompletableFuture<String> assets = Installer.installAssets(minecraft, Constants.USER_HOME);

        InstalledFiles files = new InstalledFiles();
        files.client = client.get();
        files.libraries = installedLibraries.get();
        files.assets = assets.get();
        if (files.client == null) throw new IOException("Couldn't download Minecraft " + minecraft.id);
        return files;
    }
}
