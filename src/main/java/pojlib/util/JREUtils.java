package pojlib.util;

import android.app.Activity;
import android.app.ActivityManager;
import android.content.Context;
import android.net.ConnectivityManager;
import android.net.LinkProperties;
import android.net.Network;
import android.os.Build;
import android.system.ErrnoException;
import android.system.Os;
import android.util.ArrayMap;
import android.util.Log;

import org.lwjgl.glfw.CallbackBridge;

import org.apache.commons.io.FileUtils;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileReader;
import java.io.FileWriter;
import java.io.IOException;
import java.net.InetAddress;
import java.util.Arrays;
import java.util.List;
import java.util.Map;

import git.artdeell.mojo.utils.jre.VMLoadException;

import pojlib.API;
import pojlib.account.MinecraftAccount;
import pojlib.engine.GameInstaller;
import pojlib.engine.JavaRuntime;
import pojlib.engine.JvmLauncher;
import pojlib.engine.LaunchCommand;
import pojlib.engine.Narrator;
import pojlib.engine.RuntimeInstaller;
import pojlib.engine.VivecraftLwjgl;
import pojlib.util.json.MinecraftInstances;

public class JREUtils {
    private JREUtils() {}

    private static final String GRAPHICS_LIBRARY = "libmobileglues.so";
    // The size of the game's virtual window. Vivecraft renders the eyes in the headset's own resolution.
    private static final int WINDOW_WIDTH = 1280;
    private static final int WINDOW_HEIGHT = 720;
    private static File runtimeHome;

    private static void initializeExtraNatives(MinecraftInstances.Instance instance) {
        if (instance.extraNatives == null) return;

        for (String nativeLib : instance.extraNatives.split(File.pathSeparator)) {
            if (!nativeLib.isEmpty() && !dlopen(nativeLib)) {
                Logger.getInstance().appendToLog("Could not load " + nativeLib + ". This can be safely ignored in most cases.");
            }
        }
    }

    public static void redirectAndPrintJRELog() {
        Log.v("jrelog","Log starts here");
        JREUtils.logToLogger(Logger.getInstance());
        new Thread(new Runnable(){
            int failTime = 0;
            ProcessBuilder logcatPb;
            @Override
            public void run() {
                try {
                    if (logcatPb == null) {
                        logcatPb = new ProcessBuilder().command("logcat", "-v", "brief", "-s", "jrelog:I", "LIBGL:I").redirectErrorStream(true);
                    }
                            Log.i("jrelog-logcat","Clearing logcat");
                    new ProcessBuilder().command("logcat", "-c").redirectErrorStream(true).start();
                    Log.i("jrelog-logcat","Starting logcat");
                    java.lang.Process p = logcatPb.start();

                    byte[] buf = new byte[1024];
                    int len;
                    while ((len = p.getInputStream().read(buf)) != -1) {
                        String currStr = new String(buf, 0, len);
                        Logger.getInstance().appendToLog(currStr);
                    }
                            if (p.waitFor() != 0) {
                        Log.e("jrelog-logcat", "Logcat exited with code " + p.exitValue());
                        failTime++;
                        Log.i("jrelog-logcat", (failTime <= 10 ? "Restarting logcat" : "Too many restart fails") + " (attempt " + failTime + "/10");
                        if (failTime <= 10) {
                            run();
                        } else {
                            Logger.getInstance().appendToLog("ERROR: Unable to get more log.");
                        }
                            }
                } catch (Throwable e) {
                    Log.e("jrelog-logcat", "Exception on logging thread", e);
                    Logger.getInstance().appendToLog("Exception on logging thread:\n" + Log.getStackTraceString(e));
                }
            }
        }).start();
        Log.i("jrelog-logcat","Logcat thread started");
    }

    private static String libraryPath(Context ctx, MinecraftInstances.Instance instance) {
        // Java's own libraries first, some of them have the same names as others on the system
        return runtimeHome + "/lib:" + runtimeHome + "/lib/server:" + ctx.getApplicationInfo().nativeLibraryDir + ":" +
                "/system/lib64:/vendor/lib64:/vendor/lib64/hw:" + ctx.getDataDir().toPath().resolve(instance.instanceName);
    }

    private static void setJavaEnvironment(Activity activity, MinecraftInstances.Instance instance) throws IOException, ErrnoException {
        String nativeLibraryDir = activity.getApplicationInfo().nativeLibraryDir;
        File mobileGluesDir = new File(activity.getFilesDir(), "mg");
        mobileGluesDir.mkdirs();

        Map<String, String> envMap = new ArrayMap<>();
        envMap.put("POJLIB_NATIVEDIR", nativeLibraryDir);
        envMap.put("JAVA_HOME", runtimeHome.getAbsolutePath());
        envMap.put("HOME", instance.gameDir);
        envMap.put("TMPDIR", activity.getCacheDir().getAbsolutePath());
        envMap.put("VR_MODEL", API.model);
        envMap.put("POJLIB_RENDERER", "MobileGLUES");
        envMap.put("MG_DIR_PATH", mobileGluesDir.getAbsolutePath());

        envMap.put("PATH", runtimeHome + "/bin:" + Os.getenv("PATH"));

        File customEnvFile = new File(Constants.USER_HOME, "custom_env.txt");
        if (customEnvFile.exists() && customEnvFile.isFile()) {
            try (BufferedReader reader = new BufferedReader(new FileReader(customEnvFile))) {
                String line;
                while ((line = reader.readLine()) != null) {
                    // Not use split() as only split first one
                    int index = line.indexOf("=");
                    if (index < 1) continue;
                    envMap.put(line.substring(0, index), line.substring(index + 1));
                }
            }
        }
        for (Map.Entry<String, String> env : envMap.entrySet()) {
            Logger.getInstance().appendToLog("Added custom env: " + env.getKey() + "=" + env.getValue());
            Os.setenv(env.getKey(), env.getValue(), true);
        }
    }

    /**
     * Called before game launch to ensure all files are present and correct
     *
     * @param online Whether missing files can be downloaded
     * @return false if there is no working Java runtime
     */
    public static boolean prelaunchCheck(Activity activity, MinecraftInstances.Instance instance, boolean online) throws Exception {
        if (online) GameInstaller.install(activity, instance);
        else GameInstaller.prepareOffline(instance);

        JavaRuntime runtime = JavaRuntime.select(instance.javaVersion);
        File nativeLibraryDir = new File(activity.getApplicationInfo().nativeLibraryDir);
        runtimeHome = runtime.home(activity.getFilesDir());
        setJavaEnvironment(activity, instance);

        if (online) RuntimeInstaller.install(runtime, activity.getFilesDir(), nativeLibraryDir, false);
        else if (!runtime.isInstalledIn(runtimeHome)) return false;

        // The runtime of versions before the engine was replaced takes up about 200 MB
        FileUtils.deleteQuietly(new File(activity.getFilesDir(), "runtimes/JRE"));
        return true;
    }

    /** Runs the game. When it exits, this doesn't return: the whole process is replaced by a new launcher. */
    public static void launchJavaVM(Activity activity, MinecraftAccount account, MinecraftInstances.Instance instance) throws IOException, ErrnoException, InterruptedException {
        LaunchCommand command = new LaunchCommand();
        command.privateRoot = activity.getFilesDir();
        command.cacheDir = activity.getCacheDir();
        command.nativeLibraryDir = new File(activity.getApplicationInfo().nativeLibraryDir);
        command.gameDir = new File(instance.gameDir);
        command.classpath = VivecraftLwjgl.install(activity.getAssets(), instance.classpath, activity.getFilesDir());
        command.mainClass = instance.mainClass;
        command.gameArguments = instance.generateGameArgs(account);
        command.gameArguments.addAll(Arrays.asList(
                "--width", String.valueOf(WINDOW_WIDTH), "--height", String.valueOf(WINDOW_HEIGHT)));
        // Newer versions prefer Vulkan, but Vivecraft and the renderer are only tested with OpenGL.
        // Versions without this option ignore it.
        command.gameArguments.addAll(Arrays.asList("--graphicsBackend", "opengl"));
        if (instance.jvmArguments != null) command.versionArguments = Arrays.asList(instance.jvmArguments);
        command.runtime = JavaRuntime.select(instance.javaVersion);
        command.dnsConfig = prepareDnsConfig(activity);
        command.androidVersion = Build.VERSION.RELEASE;
        command.language = System.getProperty("user.language");
        command.processorCount = Runtime.getRuntime().availableProcessors();
        setMemory(activity, command);

        FileUtils.forceMkdir(command.crashReportDir());
        FileUtils.forceMkdir(command.lwjglNativesDir());
        FileUtils.forceMkdir(command.unpackedNativesDir());
        initializeExtraNatives(instance);
        Narrator.prepare(activity);

        if (API.currentAcc != null && !API.currentAcc.uuid.isEmpty()) {
            System.out.println("UUID: " + API.currentAcc.uuid);
        } else {
            System.out.println("UUID is null! Make sure to log in!");
        }

        CallbackBridge.prepare(WINDOW_WIDTH, WINDOW_HEIGHT);
        JvmLauncher.setupGraphics(command.nativeLibraryDir, GRAPHICS_LIBRARY, WINDOW_WIDTH, WINDOW_HEIGHT,
                activity.getWindowManager().getDefaultDisplay().getRefreshRate());
        try {
            JvmLauncher.run(activity, command, libraryPath(activity, instance));
            Logger.getInstance().appendToLog("The game ended");
        } catch (VMLoadException e) {
            Logger.getInstance().appendToLog("ERROR! " + e.getMessage());
        }
        API.restartLauncher(activity);
    }

    private static void setMemory(Activity activity, LaunchCommand command) {
        if (API.customRAMValue) {
            Logger.getInstance().appendToLog("Setting JVM memory to " + API.memoryValue + "MB (Custom)");
            command.initialMemoryMB = command.maximumMemoryMB = Long.parseLong(API.memoryValue);
            return;
        }

        ActivityManager manager = (ActivityManager) activity.getSystemService(Activity.ACTIVITY_SERVICE);
        ActivityManager.MemoryInfo ami = new ActivityManager.MemoryInfo();
        manager.getMemoryInfo(ami);
        long availMem = (ami.availMem - ami.threshold) / (1024 * 1024);
        command.initialMemoryMB = 1024;
        command.maximumMemoryMB = Math.max(availMem, 1536);
        Logger.getInstance().appendToLog("Setting JVM memory to " + command.maximumMemoryMB + "MB");
    }

    private static File prepareDnsConfig(Context ctx) {
        File resConfFile = new File(Constants.USER_HOME + "/hacks/resolv.conf");
        try {
            if (!resConfFile.exists()) {
                resConfFile.createNewFile();
            }
            writeDNS(ctx, resConfFile);
        } catch (IOException e) {
            Logger.getInstance().appendToLog("Couldn't write DNS servers! " + e.getMessage());
        }
        return resConfFile;
    }

    private static void writeDNS(Context ctx, File out) throws IOException {
        FileWriter writer = new FileWriter(out);

        if(!API.hasConnection(ctx)) {
            writer.write("nameserver 8.8.8.8\n");
            writer.write("nameserver 8.8.4.4");
            writer.flush();
            writer.close();
            return;
        }

        ConnectivityManager cm = (ConnectivityManager) ctx.getSystemService(Context.CONNECTIVITY_SERVICE);
        Network activeNetwork = cm.getActiveNetwork();
        LinkProperties lp = cm.getLinkProperties(activeNetwork);
        if(lp == null) {
            throw new IOException("Link properties are null!");
        }

        List<InetAddress> dnsServers = lp.getDnsServers();
        for (InetAddress dns : dnsServers) {
            writer.write(String.format("nameserver %s\n", dns.getHostAddress()));
        }
        writer.flush();
        writer.close();
    }

    private static native boolean dlopen(String libPath);

    public static native void logToLogger(final Logger logger);

    static {
        System.loadLibrary("istdio");
        System.loadLibrary("questcraft");
    }
}
