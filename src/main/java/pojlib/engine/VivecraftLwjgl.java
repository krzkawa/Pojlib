package pojlib.engine;

import android.content.res.AssetManager;

import org.apache.commons.io.FileUtils;

import java.io.File;
import java.io.IOException;
import java.io.InputStream;

/**
 * MojoLauncher's LWJGL with the method that Vivecraft's OpenXR classes need, made by the
 * addVivecraftMethod task of the build. It takes the place of the original jar on the classpath.
 */
public final class VivecraftLwjgl {
    private static final String ASSET = "mojolauncher/lwjgl-3.3.3-vivecraft.jar";
    private static final String ORIGINAL = "/org/lwjgl/lwjgl/3.3.3/lwjgl-3.3.3.jar";

    private VivecraftLwjgl() {}

    /** Unpacks the jar on every launch, so that it always belongs to this version of the launcher */
    public static String install(AssetManager assets, String classpath, File privateRoot) throws IOException {
        File jar = new File(privateRoot, "engine/lwjgl-3.3.3-vivecraft.jar");
        String replaced = replace(classpath, jar);
        if (replaced.equals(classpath)) return classpath;
        try (InputStream input = assets.open(ASSET)) {
            FileUtils.copyInputStreamToFile(input, jar);
        }
        return replaced;
    }

    static String replace(String classpath, File jar) {
        String[] entries = classpath.split(File.pathSeparator);
        for (int i = 0; i < entries.length; i++) {
            if (entries[i].endsWith(ORIGINAL)) entries[i] = jar.getAbsolutePath();
        }
        return String.join(File.pathSeparator, entries);
    }
}
