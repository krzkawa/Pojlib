package pojlib.engine;

import android.app.Activity;
import android.system.ErrnoException;
import android.system.Os;

import java.io.File;

import git.artdeell.mojo.CallbackBridge;
import git.artdeell.mojo.utils.JREUtils;
import git.artdeell.mojo.utils.jre.JavaRunner;
import git.artdeell.mojo.utils.jre.VMLoadException;
import git.artdeell.mojoexec.MojoExec;

/** Runs the game in a JVM inside of Unity's process, with MojoLauncher's native code */
public final class JvmLauncher {
    private static final int GLES_VERSION = 3;
    private static final int THREAD_STACK_BYTES = 8 * 1024 * 1024;

    private JvmLauncher() {}

    /**
     * Choose the library that translates OpenGL to OpenGL ES. GLFW makes the context with it, and
     * LWJGL gets its functions from it.
     */
    public static void setupGraphics(File nativeLibraryDir, String library, int width, int height, float refreshRate) {
        System.loadLibrary("mojoexec");
        MojoExec.setNativeLibraryDir(nativeLibraryDir.getAbsolutePath());
        MojoExec.setDisplayParams(width, height, refreshRate);
        if (!MojoExec.prepareEgl(library, false, true, GLES_VERSION)) {
            throw new IllegalStateException("Couldn't load " + library);
        }
    }

    /** Runs the game until it returns. If it exits instead, the launcher is restarted. */
    public static void run(Activity activity, LaunchCommand command, String libraryPath) throws VMLoadException, ErrnoException, InterruptedException {
        // The linker reads the path when the process starts, so changing the variable isn't enough.
        // The native code also searches it.
        Os.setenv("LD_LIBRARY_PATH", libraryPath, true);
        JREUtils.setLdLibraryPath(libraryPath);
        if (JREUtils.chdir(command.gameDir.getAbsolutePath()) != 0) {
            throw new IllegalStateException("Couldn't open " + command.gameDir);
        }
        CallbackBridge.minibridgeInit();
        JavaRunner.nativeSetupExit(activity);

        String jvm = new File(command.runtime.home(command.privateRoot), "lib/server/libjvm.so").getAbsolutePath();
        long options = JavaRunner.nativeTransferArguments(command.jvmOptions().toArray(new String[0]));
        long arguments = JavaRunner.nativeTransferArguments(command.gameArguments.toArray(new String[0]));
        if (options == 0 || arguments == 0) throw new OutOfMemoryError("Couldn't copy the arguments of the game");

        // This becomes the game's main and render thread. Unity's threads have OpenGL contexts of
        // their own, and a stack that is too small for the game.
        VMLoadException[] failure = new VMLoadException[1];
        Thread thread = new Thread(null, () -> {
            try {
                JavaRunner.nativeLoadJVM(jvm, options, command.mainClass, arguments, false);
            } catch (VMLoadException e) {
                failure[0] = e;
            }
        }, "Minecraft", THREAD_STACK_BYTES);
        thread.start();
        thread.join();
        if (failure[0] != null) throw failure[0];
    }
}
