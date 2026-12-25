package git.artdeell.mojo.utils;

import androidx.annotation.Keep;

/**
 * Functions of MojoLauncher's native code that the launcher calls. JNI ties them to the name of this
 * class, which is why it's not in QuestCraft's own package. Use {@link pojlib.engine.JvmLauncher}.
 */
@Keep
public final class JREUtils {
    private JREUtils() {}

    public static native void setLdLibraryPath(String ldLibraryPath);
    /** @return 0, or -1 if the folder can't be opened */
    public static native int chdir(String path);

    static {
        System.loadLibrary("mojort");
    }
}
