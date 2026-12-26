package pojlib;

import android.app.Activity;
import android.content.Context;
import android.net.ConnectivityManager;
import android.net.NetworkCapabilities;

import androidx.annotation.Nullable;

import com.google.gson.JsonObject;

import org.lwjgl.glfw.CallbackBridge;

import pojlib.account.MinecraftAccount;
import pojlib.account.OfflineAccounts;
import pojlib.install.ModUpdater;
import pojlib.util.FileUtil;
import pojlib.util.GsonUtils;
import pojlib.util.JREUtils;
import pojlib.util.Logger;
import pojlib.util.WorldBackups;
import pojlib.util.download.DownloadManager;
import pojlib.util.download.DownloadUtils;
import pojlib.util.json.MinecraftInstances;
import pojlib.util.Constants;
import pojlib.account.LoginHelper;

import java.io.File;
import java.io.FileOutputStream;
import java.io.FileReader;
import java.io.IOException;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.file.FileVisitResult;
import java.nio.file.FileVisitor;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.attribute.BasicFileAttributes;
import java.util.ArrayList;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;
import java.util.zip.ZipOutputStream;

/**
 * This class is the only class used by the launcher to communicate and talk to pojlib. This keeps pojlib and launcher separate.
 * If we ever make breaking change to either project, we can make a new api class to accommodate for those changes without
 * having to make changes to either project deeply.
 */
public class API {

    public static String msaMessage = "";
    public static String model = "Quest";
    private static boolean hasQueried = false;
    private static JsonObject initialResponse;
    public static boolean ignoreInstanceName;
    public static boolean customRAMValue = false;
    public static String profileImage;
    public static String profileName;
    public static String profileUUID;
    public static String memoryValue = "1800";
    public static boolean developerMods;
    public static MinecraftAccount currentAcc;
    public static boolean isDemoMode;
    public static MinecraftInstances.Instance currentInstance;
    private static boolean hasWifi;
    public static boolean advancedDebugger;
    /** Set by the game when it wants to start VR. The lobby then closes its own VR session. */
    public static volatile boolean gameReady = false;
    /** Set by the lobby when its VR session is closed, which the game waits for. There can only be one at a time. */
    public static volatile boolean lobbyClosed = false;
    /** The folder name of a world to open right after the game has loaded, or null for the title screen. Needs Minecraft 1.20+. */
    public static String quickPlayWorld;


    /**
     * Add a mod to an instance
     *
     * @param instances Acquired from {@link API#loadAll()}
     * @param instance Acquired from {@link API#(Activity, MinecraftInstances, String, String, boolean, String, String, String, String)}
     *                 or {@link API#load(MinecraftInstances, String)}
     * @param name Project name
     * @param version Project version
     * @param url Mod download URL
     */
    public static void addExtraProject(MinecraftInstances instances, MinecraftInstances.Instance instance, String name, String fileName, String version, String url, String type) {
        InstanceHandler.addExtraProject(instances, instance, name, fileName, version, url, type);
    }

    public static boolean isDownloadsCompleted() {
        return DownloadManager.downloadsCompleted();
    }

    public static float getDownloadPercentage() {
        return DownloadManager.getPercentComplete();
    }

    public static boolean fixDataPermissions() {
        try {
            FileUtil.fixDirectoryPermissions(new File(Constants.USER_HOME + "/instances"));
        } catch (IOException e) {
            Logger.getInstance().appendToLog("Couldn't fix directory permissions! | " + e);
            return false;
        }
        return true;
    }

    /**
     * Check if an instance has a mod
     *
     * @param instance Acquired from {@link API#createNewInstance(Activity, MinecraftInstances, String, boolean, String, String, String)}
     *                 or {@link API#load(MinecraftInstances, String)}
     * @param name Project name
     * @return True if the project is already in the instance
     */
    public static boolean hasExtraProject(MinecraftInstances.Instance instance, String name) {
        return InstanceHandler.hasExtraProject(instance, name);
    }

    /**
     * Remove a mod from an instance
     *
     * @param instances Acquired from {@link API#loadAll()}
     * @param instance Acquired from {@link API#createNewInstance(Activity, MinecraftInstances, String, boolean, String, String, String)}
     *                 or {@link API#load(MinecraftInstances, String)}
     * @param name project name
     * @return True if the project was deleted
     */
    public static boolean removeExtraProject(MinecraftInstances instances, MinecraftInstances.Instance instance, String name) {
        return InstanceHandler.removeExtraProject(instances, instance, name);
    }

    /**
     * Turn a mod or resource pack off without deleting it, or on again
     *
     * @param instances Acquired from {@link API#loadAll()}
     * @param instance Acquired from {@link API#load(MinecraftInstances, String)}
     * @param name Project name
     * @return False if it's a core mod, which has to stay on
     */
    public static boolean setModEnabled(MinecraftInstances instances, MinecraftInstances.Instance instance, String name, boolean enabled) {
        return InstanceHandler.setModEnabled(instances, instance, name, enabled);
    }

    /**
     * Update the mods and resource packs that the player added from Modrinth. Takes a while, don't call it on the UI thread
     *
     * @param instances Acquired from {@link API#loadAll()}
     * @param instance Acquired from {@link API#load(MinecraftInstances, String)}
     * @return A message for the player about what was done
     */
    public static String updateAddedMods(Activity activity, MinecraftInstances instances, MinecraftInstances.Instance instance) {
        if (!hasConnection(activity)) {
            return "Updating mods needs an internet connection.";
        }
        try {
            return new ModUpdater(instance).update().describe();
        } finally {
            GsonUtils.objectToJsonFile(Constants.USER_HOME + "/instances.json", instances);
            // The launcher keeps the Play button disabled until the downloads are done
            DownloadManager.reset();
        }
    }

    /**
     * Copy an instance with its worlds, mods and settings. Takes a while, don't call it on the UI thread
     *
     * @param instances Acquired from {@link API#loadAll()}
     * @param instance Acquired from {@link API#load(MinecraftInstances, String)}
     * @return A message for the player about what was done
     */
    public static String copyInstance(MinecraftInstances instances, MinecraftInstances.Instance instance) {
        try {
            return "Created \"" + InstanceHandler.copy(instances, instance).instanceName + "\".";
        } catch (IOException e) {
            Logger.getInstance().appendToLog("Couldn't copy " + instance.instanceName + ": " + e);
            return "Couldn't copy the instance. " + e.getMessage();
        }
    }

    private static WorldBackups worldBackups(MinecraftInstances.Instance instance) {
        return new WorldBackups(new File(instance.gameDir), new File(Constants.USER_HOME));
    }

    /**
     * The backups of the worlds of an instance, the newest first. {@link API#prelaunch} makes them.
     *
     * @param instance Acquired from {@link API#load(MinecraftInstances, String)}
     */
    public static WorldBackups.Backup[] getWorldBackups(MinecraftInstances.Instance instance) {
        return worldBackups(instance).all();
    }

    /**
     * Restore a backup as a world of its own, next to the current one. Takes a while, don't call it on the UI thread
     *
     * @param instance Acquired from {@link API#load(MinecraftInstances, String)}
     * @param backup Acquired from {@link API#getWorldBackups(MinecraftInstances.Instance)}
     * @return A message for the player about what was done
     */
    public static String restoreWorldBackup(MinecraftInstances.Instance instance, WorldBackups.Backup backup) {
        try {
            return "Restored as \"" + worldBackups(instance).restore(backup) + "\". Your current world wasn't changed.";
        } catch (IOException e) {
            Logger.getInstance().appendToLog("Couldn't restore " + backup.path + ": " + e);
            return "Couldn't restore the backup. " + e.getMessage();
        }
    }

    public static String[] getQCSupportedVersions(Activity ctx) {
        return APIHandler.getQCSupportedVersions(ctx);
    }

    /**
     * Loads all instances from the filesystem.
     *
     * @return                  A minecraft instance object
     */
    public static MinecraftInstances loadAll() throws IOException {
        return InstanceHandler.load(Constants.USER_HOME);
    }

    /**
     * Load a specific instance by name
     *
     * @param instances Acquired from {@link API#loadAll()}
     * @param name Name of the instance
     * @return The instance, or null if an instance with name does not exist
     */
    public static MinecraftInstances.Instance load(MinecraftInstances instances, String name) {
        return instances.load(name);
    }

    /**
     * Delete an instance
     * NOTE: Only deletes the instance, not the correlated mods for said instance
     *
     * @param instances Acquired from {@link API#loadAll()}
     * @param instance Instance object
     * @return True if it deletes successfully, false otherwise.
     */
    public static boolean deleteInstance(MinecraftInstances instances, MinecraftInstances.Instance instance) throws IOException {
        return InstanceHandler.delete(instances, instance);
    }

    /**
     * Creates a new game instance with a selected mod loader. The latest version of the mod loader will be installed
     *
     * @param activity          The active android activity
     * @param instanceName      The name of the instance being created - can be anything, used for identification
     * @param useDefaultMods    Use QC's default mods for the version (Core mods are automatically included)
     * @param minecraftVersion  The version of minecraft to install
     * @param imageURL          Modpack image url, nullable
     * @return                  A minecraft instance object
     * @throws                  IOException Throws if download of library or asset fails
     */
    public static MinecraftInstances.Instance createNewInstance(Activity activity, MinecraftInstances instances, String instanceName, boolean useDefaultMods, String minecraftVersion, String modLoader, String imageURL) throws IOException {
        return InstanceHandler.create(activity, instances, instanceName, Constants.USER_HOME, useDefaultMods, minecraftVersion, modLoader, imageURL, null);
    }

    /**
     * Creates a new game instance from a mrpack file.
     *
     * @param activity          The active android activity
     * @param instanceName      The name of the instance being created - can be anything, used for identification
     * @param imageURL          Modpack image url, nullable
     * @return                  A minecraft instance object
     * @throws                  IOException Throws if download of library or asset fails
     */
    public static MinecraftInstances.Instance createNewInstance(Activity activity, MinecraftInstances instances, String instanceName, String imageURL, String modLoader, String mrpackFile) throws IOException {
        if(ignoreInstanceName) {
            return InstanceHandler.create(activity, instances, instanceName, Constants.USER_HOME, modLoader, mrpackFile, imageURL);
        } else if (instanceName.contains("/") || instanceName.contains("!")) {
            throw new IOException("You cannot use special characters (!, /, ., etc) when creating instances.");
        } else {
            return InstanceHandler.create(activity, instances, instanceName, Constants.USER_HOME, modLoader, mrpackFile, imageURL);
        }
    }

    /**
     * Update the mods for the selected instance
     *
     * @param instance The instance to update
     */
    public static boolean prelaunch(Activity activity, MinecraftInstances instances, MinecraftInstances.Instance instance) {
        gameReady = false;
        lobbyClosed = false;
        boolean online = hasConnection(activity);

        try {
            if (online) {
                instance.updateMods(instances);
            } else {
                Logger.getInstance().appendToLog("Skipping most prelaunch checks due to no WiFi connection.");
            }
            if (!JREUtils.prelaunchCheck(activity, instance, online)) {
                Logger.getInstance().appendToLog("JVM is not properly installed! " + (online ? "Reinstalling it didn't help." : "Please connect to WiFi to install it!"));
                return false;
            }
            // Keep the launch info that the check may have updated
            GsonUtils.objectToJsonFile(Constants.USER_HOME + "/instances.json", instances);
        } catch (Throwable e) {
            Logger.getInstance().appendToLog("WARN! Instance launch failed! " + e);
            return false;
        } finally {
            // The launcher keeps the Play button disabled until the downloads are done
            DownloadManager.reset();
        }

        MinecraftInstances.CheckVivecraftConfig(instance);
        try {
            worldBackups(instance).backUpChanged();
        } catch (RuntimeException e) {
            // Playing is more important
            Logger.getInstance().appendToLog("Couldn't back up the worlds: " + e);
        }
        return true;
    }

    /**
     * Launch an instance
     *
     * @param activity Android activity object
     * @param account Account object
     * @param instance Instance object from {@link API#createNewInstance(Activity, MinecraftInstances, String, boolean, String, String, String)}
     *                 or {@link API#load(MinecraftInstances, String)}
     */
    public static void launchInstance(Activity activity, MinecraftAccount account, MinecraftInstances.Instance instance) {
        if (account != null && account.isOffline && !hasOfficialAccount(activity)) {
            Logger.getInstance().appendToLog("Offline accounts need an official account! Not launching.");
            return;
        }
        InstanceHandler.launchInstance(activity, account, instance);
    }

    /**
     * Kill the current instance
     *
     * @param activity Android activity object
     */
    public static void restartLauncher(Activity activity) {
        Logger.getInstance().appendToLog("QuestCraft: Restarting launcher...");
        CallbackBridge.restartUnitySession(activity);
    }

    /**
     * Removes the user account
     *
     * @param activity The base directory where minecraft should be setup
     * @param uuid The uuid of the profile to remove
     * @return True if removal was successful
     */
    public static boolean removeAccount(Activity activity, String uuid) {
        if(currentAcc != null && currentAcc.uuid.equals(uuid)) {
            currentAcc = null;
        }
        return MinecraftAccount.removeAccount(activity, uuid);
    }

    /**
     * Check if an account that signed in with Microsoft and owns Minecraft is added. Offline accounts need one.
     *
     * @param activity Android activity object
     */
    public static boolean hasOfficialAccount(Activity activity) {
        return OfflineAccounts.areUnlocked(new File(activity.getFilesDir(), "accounts"));
    }

    /**
     * Create an offline account and select it. Only works if {@link API#hasOfficialAccount(Activity)}
     *
     * @param activity Android activity object
     * @param name The name of the player
     * @return An empty string if it worked, otherwise a message for the player
     */
    public static String createOfflineAccount(Activity activity, String name) {
        try {
            selectAccount(OfflineAccounts.create(new File(activity.getFilesDir(), "accounts"), name));
            return "";
        } catch (IOException e) {
            Logger.getInstance().appendToLog("Couldn't create an offline account! | " + e.getMessage());
            return e.getMessage();
        }
    }

    private static void selectAccount(MinecraftAccount account) {
        API.profileImage = MinecraftAccount.getSkinFaceUrl(account);
        API.profileName = account.username;
        API.profileUUID = account.uuid;
        API.isDemoMode = account.isDemoMode;
        currentAcc = account;
    }

    /**
     * Start the login process
     *
     * @param activity Android activity object
     */
    public static void login(Activity activity, @Nullable String accountUUID)
    {
        if(accountUUID == null) {
            currentAcc = null;
            LoginHelper.login(activity);
            return;
        }

        MinecraftAccount acc = MinecraftAccount.load(activity.getFilesDir() + "/accounts", accountUUID);
        if(acc != null && acc.isOffline) {
            // Without an official account it's locked, and the sign in below asks for one
            if(hasOfficialAccount(activity)) {
                selectAccount(acc);
                return;
            }
        } else if(acc != null && (acc.expiresOn >= System.currentTimeMillis() || !hasConnection(activity) || acc.isDemoMode)) {
            selectAccount(acc);
            return;
        } else if(acc != null && acc.expiresOn < System.currentTimeMillis()) {
            MinecraftAccount refreshed = LoginHelper.refreshAccount(activity, accountUUID);
            if(refreshed != null) {
                selectAccount(refreshed);
                return;
            }
        }

        // Otherwise the launcher would take the account from before for the new one
        currentAcc = null;
        LoginHelper.login(activity);
    }

    /**
     * Check if the device has a valid wifi connection
     *
     * @param activity activity object
     * @return true if the device has a valid wifi connection
     */
    public static boolean hasConnection(Context activity) {
        boolean hasNetwork = false;
        ConnectivityManager connManager = (ConnectivityManager) activity.getSystemService(Context.CONNECTIVITY_SERVICE);
        NetworkCapabilities capabilities = connManager.getNetworkCapabilities(connManager.getActiveNetwork());

        if(capabilities != null) {
            hasNetwork = capabilities.hasTransport(NetworkCapabilities.TRANSPORT_WIFI);
        }

        if (hasNetwork) {
            try {
                URL url = new URL("https://piston-meta.mojang.com/mc/game/version_manifest_v2.json");
                HttpURLConnection conn = (HttpURLConnection)url.openConnection();
                conn.setConnectTimeout(10000);
                conn.setReadTimeout(10000);
                conn.connect();
                conn.disconnect();
                hasWifi = true;
                return true;
            } catch (Exception e) {
                Logger.getInstance().appendToLog("WARN! Unable to reach Microsoft servers!");
                hasWifi = false;
                return false;
            }
        } else {
            Logger.getInstance().appendToLog("WARN! Device has no wifi connection!");
            hasWifi = false;
            return false;
        }
    }

    public static void unzipSavesFromFolder(MinecraftInstances.Instance instance, String path) {
        try {
            Files.walkFileTree(Paths.get(path), new FileVisitor<Path>() {
                @Override
                public FileVisitResult preVisitDirectory(Path dir, BasicFileAttributes attrs) throws IOException {
                    return FileVisitResult.CONTINUE;
                }

                @Override
                public FileVisitResult visitFile(Path file, BasicFileAttributes attrs) throws IOException {
                    // A file that couldn't be installed may be the player's only copy of a world
                    if (tryInstallSave(instance, file)) Files.delete(file);
                    return FileVisitResult.CONTINUE;
                }

                @Override
                public FileVisitResult visitFileFailed(Path file, IOException exc) throws IOException {
                    return FileVisitResult.CONTINUE;
                }

                @Override
                public FileVisitResult postVisitDirectory(Path dir, IOException exc) throws IOException {
                    return FileVisitResult.CONTINUE;
                }
            });

            fixDataPermissions();
        } catch (IOException e) {
            Logger.getInstance().appendToLog("ERROR! Failed to bulk install saves from path: " + path);
        }
    }

    public static void zipSavesFromInstance(MinecraftInstances.Instance instance, String path) throws IOException {
        FileOutputStream file = new FileOutputStream(path + "/out.zip");
        try(ZipOutputStream out = new ZipOutputStream(file)) {
            Files.walkFileTree(Paths.get(instance.gameDir + "/saves"), new FileVisitor<Path>() {
                @Override
                public FileVisitResult preVisitDirectory(Path dir, BasicFileAttributes attrs) throws IOException {
                    out.putNextEntry(new ZipEntry(dir.toString()
                            .replace(instance.gameDir + "/saves", "") + "/"));
                    out.closeEntry();
                    return FileVisitResult.CONTINUE;
                }

                @Override
                public FileVisitResult visitFile(Path file, BasicFileAttributes attrs) throws IOException {
                    out.putNextEntry(new ZipEntry(file.toString()
                            .replace(instance.gameDir + "/saves", "")));
                    Files.copy(file, out);
                    out.closeEntry();
                    return FileVisitResult.CONTINUE;
                }

                @Override
                public FileVisitResult visitFileFailed(Path file, IOException exc) throws IOException {
                    return FileVisitResult.CONTINUE;
                }

                @Override
                public FileVisitResult postVisitDirectory(Path dir, IOException exc) throws IOException {
                    return FileVisitResult.CONTINUE;
                }
            });
            out.finish();
        } catch (IOException e) {
            Logger.getInstance().appendToLog("ERROR! Failed to bulk export saves from path: " + path);
        }
        file.close();
    }

    public static void installSave(MinecraftInstances.Instance instance, Path file) {
        tryInstallSave(instance, file);
    }

    private static boolean tryInstallSave(MinecraftInstances.Instance instance, Path file) {
        try {
            Path outPath = Paths.get(instance.gameDir, "saves");

            Files.createDirectories(outPath);
            FileUtil.extractArchive(file.toFile(), outPath.toFile());
            return true;
        } catch (IOException e) {
            Logger.getInstance().appendToLog("ERROR! Failed to install the save " + file + ": " + e);
            return false;
        }
    }

    public static void mirrorNativesInFolder(Context activity, MinecraftInstances instances, MinecraftInstances.Instance instance, String path) {
        try {
            Files.createDirectories(activity.getDataDir().toPath().resolve(instance.instanceName));
            removeNatives(activity, instances, instance);

            Files.walkFileTree(Paths.get(path), new FileVisitor<Path>() {
                @Override
                public FileVisitResult preVisitDirectory(Path dir, BasicFileAttributes attrs) throws IOException {
                    return FileVisitResult.CONTINUE;
                }

                @Override
                public FileVisitResult visitFile(Path file, BasicFileAttributes attrs) throws IOException {
                    installNativeFromExisting(activity, instances, instance, file.toString());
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
        } catch (IOException e) {
            Logger.getInstance().appendToLog("ERROR! Failed to bulk install natives from path: " + path);
        }
    }

    public static void installNativeFromExisting(Context activity, MinecraftInstances instances, MinecraftInstances.Instance instance, String nativePath) {
        try {
            Files.createDirectories(activity.getDataDir().toPath().resolve(instance.instanceName));
            String[] splitPath = nativePath.split("/");
            String name = splitPath[splitPath.length - 1];
            Path out = activity.getDataDir().toPath().resolve(instance.instanceName).resolve(name);

            Files.copy(Paths.get(nativePath), out);
            if(instance.extraNatives == null || instance.extraNatives.isEmpty()) {
                instance.extraNatives = out.toString();
            } else {
                instance.extraNatives += File.pathSeparator + out.toString();
            }

            GsonUtils.objectToJsonFile(Constants.USER_HOME + "/instances.json", instances);
        } catch (IOException e) {
            Logger.getInstance().appendToLog("ERROR! Failed to install native from path: " + nativePath);
        }
    }

    public static void installNative(Context activity, MinecraftInstances instances, MinecraftInstances.Instance instance, String downloadPath, String downloadName) {
        try {
            Files.createDirectories(activity.getDataDir().toPath().resolve(instance.instanceName));
            Path out = activity.getDataDir().toPath().resolve(instance.instanceName).resolve(downloadName);

            DownloadUtils.downloadFile(downloadPath, out.toFile());
            if(instance.extraNatives == null || instance.extraNatives.isEmpty()) {
                instance.extraNatives = out.toString();
            } else {
                instance.extraNatives += File.pathSeparator + out;
            }

            GsonUtils.objectToJsonFile(Constants.USER_HOME + "/instances.json", instances);
        } catch (IOException e) {
            Logger.getInstance().appendToLog("ERROR! Failed to install native from url: " + downloadPath);
        }
    }

    public static void removeNatives(Context activity, MinecraftInstances instances, MinecraftInstances.Instance instance) {
        try {
            Path out = activity.getDataDir().toPath().resolve(instance.instanceName);
            Files.walkFileTree(out, new FileVisitor<Path>() {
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
            instance.extraNatives = "";

            GsonUtils.objectToJsonFile(Constants.USER_HOME + "/instances.json", instances);
        } catch (IOException e) {
            Logger.getInstance().appendToLog("ERROR! Failed to delete natives by folder");
        }
    }
}
