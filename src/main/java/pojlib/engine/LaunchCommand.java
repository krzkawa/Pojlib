package pojlib.engine;

import java.io.File;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

/** Everything that the game's JVM is started with */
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
    public File dnsConfig;

    // The device
    public String androidVersion;
    public String language;
    public int processorCount;
    public long initialMemoryMB;
    public long maximumMemoryMB;

    /**
     * The game gives its server, world generation and chunk threads a low priority, which Java ignores by default.
     * With VR they take the cores from the render thread while a world loads. Android lets an app lower a priority.
     * Java would also raise the high ones above the render thread, so those are set to the normal value.
     */
    private static List<String> threadPriorities() {
        return Arrays.asList(
                "-XX:ThreadPriorityPolicy=1",
                "-XX:JavaPriority1_To_OSPriority=10", "-XX:JavaPriority2_To_OSPriority=10",
                "-XX:JavaPriority3_To_OSPriority=10", "-XX:JavaPriority4_To_OSPriority=5",
                "-XX:JavaPriority6_To_OSPriority=0", "-XX:JavaPriority7_To_OSPriority=0",
                "-XX:JavaPriority8_To_OSPriority=0", "-XX:JavaPriority9_To_OSPriority=0",
                "-XX:JavaPriority10_To_OSPriority=0");
    }

    /** @return the options in the form that JNI_CreateJavaVM takes, where each one is a single string */
    public List<String> jvmOptions() {
        String natives = nativeLibraryDir.getAbsolutePath();
        List<String> command = new ArrayList<>();

        command.add("-Xms" + Math.min(initialMemoryMB, maximumMemoryMB) + "M");
        command.add("-Xmx" + maximumMemoryMB + "M");
        command.addAll(runtime.gcArguments());
        // Android may hide cores that are asleep from the JVM
        command.add("-XX:ActiveProcessorCount=" + processorCount);
        command.addAll(threadPriorities());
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
        command.add("-Djava.library.path=" + natives);

        command.add("-Dorg.lwjgl.librarypath=" + natives);
        // LWJGL unpacks its other natives here. It has to be private storage, code can't be loaded from the shared one.
        command.add("-Dorg.lwjgl.system.SharedLibraryExtractPath=" + lwjglNativesDir());
        // MojoLauncher gives LWJGL the library from JvmLauncher.setupGraphics for this name
        command.add("-Dorg.lwjgl.opengl.libname=libGLMojo.so");
        command.add("-Dorg.lwjgl.opengles.libname=/system/lib64/libGLESv3.so");
        command.add("-Dorg.lwjgl.vulkan.libname=libvulkan.so");
        // Java has an older Freetype that would be found first
        command.add("-Dorg.lwjgl.freetype.libname=" + new File(nativeLibraryDir, "libfreetype.so"));
        // Vivecraft for 26.x brings the OpenXR loader for desktop Linux, which would be found first
        command.add("-Dorg.lwjgl.openxr.libname=" + new File(nativeLibraryDir, "libopenxr_loader.so"));
        command.add("-Dorg.lwjgl.spvc.libname=spirv-cross-c-shared");
        // Minecraft 26.3 replaced GLFW with it
        command.add("-Dorg.lwjgl.sdl.libname=" + new File(nativeLibraryDir, "libSDL3.so"));
        // There is no jemalloc for Android in the engine
        command.add("-Dorg.lwjgl.system.allocator=system");
        // Our OpenAL and Vivecraft's OpenXR loader aren't LWJGL's own builds, which it warns about.
        // The build already checks the engine's files.
        command.add("-Dorg.lwjgl.util.NoHashChecks=true");

        File jnaNatives = JnaNatives.directory(classpath, privateRoot);
        command.add("-Djna.boot.library.path=" + (jnaNatives == null ? natives : jnaNatives + ":" + natives));
        command.add("-Djna.nosys=true");
        command.add("-Djna.tmpdir=" + cacheDir);
        // For the narrator, which looks for the speech library of desktop Linux. Ours uses Android's text to speech.
        command.add("-Djna.library.path=" + natives);
        // Android has no locale variables, and without them JNA would only pass on ASCII
        command.add("-Djna.encoding=UTF-8");
        command.add("-Dorg.sqlite.lib.path=" + natives);

        command.add("-Dlog4j2.formatMsgNoLookups=true"); // Log4j RCE mitigation
        command.add("-Dnet.minecraft.clientmodname=QuestCraft");
        command.add("-Dext.net.resolvPath=" + dnsConfig);
        command.add("-Dsodium.checks.issue2561=false");
        command.add("-Dloader.disable_forked_guis=true");

        for (String argument : VersionArguments.joinValues(versionArguments)) {
            command.add(VersionArguments.fillPlaceholders(argument, unpackedNativesDir().getAbsolutePath()));
        }
        command.add("-Djava.class.path=" + classpath);
        return command;
    }

    public File lwjglNativesDir() {
        return new File(privateRoot, "engine/lwjgl");
    }

    /** Where the version json lets Netty and other libraries unpack their natives */
    public File unpackedNativesDir() {
        return new File(cacheDir, "natives");
    }

    public File crashReportDir() {
        return new File(gameDir, "crash-reports");
    }
}
