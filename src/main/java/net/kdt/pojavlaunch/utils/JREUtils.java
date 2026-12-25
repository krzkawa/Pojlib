package net.kdt.pojavlaunch.utils;

import androidx.annotation.Keep;

/**
 * The functions of Amethyst's engine that the launcher calls. JNI ties them to the name of this
 * class, which is why it's not in QuestCraft's own package. Use {@link pojlib.util.JREUtils}.
 */
@Keep
public final class JREUtils {
    private JREUtils() {}

    public static native int chdir(String path);
    public static native boolean dlopen(String libPath);
    public static native void setLdLibraryPath(String ldLibraryPath);

    static {
        System.loadLibrary("pojavexec");
    }
}
