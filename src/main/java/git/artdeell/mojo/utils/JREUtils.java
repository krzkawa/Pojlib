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
    /**
     * Loads other builds of some libraries in the game's JVM.
     *
     * @param directory where the other builds are, with the same file names
     * @param libraries the last folder and file name of each library to replace, separated by colons
     */
    public static native void setLibraryOverrides(String directory, String libraries);

    static {
        System.loadLibrary("mojort");
    }
}
