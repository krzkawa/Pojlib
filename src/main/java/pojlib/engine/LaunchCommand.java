package pojlib.engine;

import java.io.File;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/** Builds the command line that the game's JVM is started with */
public final class LaunchCommand {
    // The folders of the app
    public File privateRoot;
    public File cacheDir;
    public File nativeLibraryDir;

    // The instance
    public File gameDir;
    public String classpath;
    public String mainClass;
    public List<String> gameArguments = Collections.emptyList();
    /** What the version json asks for, see {@link VersionArguments} */
    public List<String> versionArguments = Collections.emptyList();

    // The engine
    public JavaRuntime runtime;
    public LwjglComponent lwjgl;
    public String graphicsLibrary;
    public File dnsConfig;

    // The device
    public String androidVersion;
    public String language;
    public int processorCount;
    public long initialMemoryMB;
    public long maximumMemoryMB;

    public List<String> build() {
        String natives = nativeLibraryDir.getAbsolutePath();
        File lwjglNatives = lwjgl.nativesDir(privateRoot);
        // LWJGL's own natives first, then the ones of the app like the OpenXR loader
        String libraryPath = lwjglNatives.getAbsolutePath() + ":" + natives;

        List<String> command = new ArrayList<>();
        command.add("java"); // argv[0] is the program name according to C standard

        command.add("-Xms" + Math.min(initialMemoryMB, maximumMemoryMB) + "M");
        command.add("-Xmx" + maximumMemoryMB + "M");
        command.addAll(runtime.gcArguments());
        // Android may hide cores that are asleep from the JVM
        command.add("-XX:ActiveProcessorCount=" + processorCount);
        command.add("-XX:ErrorFile=" + crashReportDir() + "/hs_err_pid%p.log");

        command.add("-Djava.home=" + runtime.home(privateRoot));
        command.add("-Djava.io.tmpdir=" + cacheDir);
        command.add("-Duser.home=" + gameDir);
        command.add("-Duser.language=" + language);
        command.add("-Dos.name=Linux");
        // Vivecraft recognises a standalone headset by the word Android in this property
        command.add("-Dos.version=Android-" + androidVersion);
        // The default starts a helper program, which Android doesn't allow
        command.add("-Djdk.lang.Process.launchMechanism=FORK");
        command.add("-Djava.library.path=" + libraryPath);

        command.add("-Dorg.lwjgl.librarypath=" + libraryPath);
        command.add("-Dorg.lwjgl.opengl.libname=" + graphicsLibrary);
        command.add("-Dorg.lwjgl.opengles.libname=/system/lib64/libGLESv3.so");
        command.add("-Dorg.lwjgl.egl.libname=/system/lib64/libEGL_dri.so");
        command.add("-Dorg.lwjgl.vulkan.libname=libvulkan.so");
        // Java has an older Freetype that would be found first
        command.add("-Dorg.lwjgl.freetype.libname=" + new File(lwjglNatives, "libfreetype.so"));
        command.add("-Dorg.lwjgl.spvc.libname=spirv-cross-c-shared");
        // There is no jemalloc for Android in the engine
        command.add("-Dorg.lwjgl.system.allocator=system");
        command.add("-Dglfwstub.initEgl=false");
        // Our OpenAL and Vivecraft's OpenXR loader aren't LWJGL's own builds, which it warns about.
        // The build already checks the engine's files.
        command.add("-Dorg.lwjgl.util.NoHashChecks=true");

        File jnaNatives = JnaNatives.directory(classpath, privateRoot);
        command.add("-Djna.boot.library.path=" + (jnaNatives == null ? natives : jnaNatives + ":" + natives));
        command.add("-Djna.nosys=true");
        command.add("-Djna.tmpdir=" + cacheDir);
        command.add("-Dorg.sqlite.lib.path=" + natives);

        command.add("-Dlog4j2.formatMsgNoLookups=true"); // Log4j RCE mitigation
        command.add("-Dnet.minecraft.clientmodname=QuestCraft");
        command.add("-Dext.net.resolvPath=" + dnsConfig);
        command.add("-Dsodium.checks.issue2561=false");
        command.add("-Dloader.disable_forked_guis=true");

        // Brings Unity back when the game exits
        command.add("-javaagent:" + EngineAssets.bridgeJar(privateRoot));

        for (String argument : versionArguments) {
            command.add(VersionArguments.fillPlaceholders(argument, new File(cacheDir, "natives").getAbsolutePath()));
        }

        command.add("-cp");
        command.add(classpath);
        command.add(mainClass);
        command.addAll(gameArguments);
        return command;
    }

    public File crashReportDir() {
        return new File(gameDir, "crash-reports");
    }
}
