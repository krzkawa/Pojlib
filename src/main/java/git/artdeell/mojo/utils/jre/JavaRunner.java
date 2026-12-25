package git.artdeell.mojo.utils.jre;

import android.content.Context;

import androidx.annotation.Keep;

/**
 * Starts the game's JVM. The names in this package are the ones that MojoLauncher's native code
 * looks for. Use {@link pojlib.engine.JvmLauncher}.
 */
@Keep
public final class JavaRunner {
    private JavaRunner() {}

    /** Copies the strings to native memory. {@link #nativeLoadJVM} frees them. */
    public static native long nativeTransferArguments(String[] args);
    /** Runs a main class. Returns when it returns, but not when the game calls System.exit(). */
    public static native boolean nativeLoadJVM(String vmPath, long javaArgs, String mainClass, long appArgs, boolean hasJavaAgents) throws VMLoadException;
    /** The context is given to {@link git.artdeell.mojo.ExitActivity} when the JVM exits */
    public static native void nativeSetupExit(Context context);

    static {
        System.loadLibrary("mojort");
    }
}
