package pojlib.engine;

import android.content.res.AssetManager;

import org.apache.commons.io.FileUtils;
import org.apache.commons.io.IOUtils;

import java.io.File;
import java.io.FileNotFoundException;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;

import pojlib.util.Logger;

/** Unpacks the parts of the engine that are shipped as assets */
public final class EngineAssets {
    private static final String BRIDGE_ASSET = "components/bridge/questcraft-bridge.jar";

    private EngineAssets() {}

    public static void install(AssetManager assets, LwjglComponent component, File gameRoot, File privateRoot) throws IOException {
        String version;
        try (InputStream input = assets.open(component.jarsAsset() + "/version")) {
            version = IOUtils.toString(input, StandardCharsets.UTF_8).trim();
        }

        installFolder(assets, component.jarsAsset(), component.jarsDir(gameRoot), version);
        installFolder(assets, component.nativesAsset(), component.nativesDir(privateRoot), version);

        // Small enough to not need a version check
        try (InputStream input = assets.open(BRIDGE_ASSET)) {
            FileUtils.copyInputStreamToFile(input, bridgeJar(privateRoot));
        }
    }

    public static File bridgeJar(File privateRoot) {
        return new File(privateRoot, "engine/questcraft-bridge.jar");
    }

    private static void installFolder(AssetManager assets, String asset, File destination, String version) throws IOException {
        // Written last, so it's only there when all the files are
        File marker = new File(destination, "installed_version");
        if (marker.isFile() && FileUtils.readFileToString(marker, StandardCharsets.UTF_8).equals(version)) return;

        Logger.getInstance().appendToLog("Unpacking " + asset);
        String[] files = assets.list(asset);
        if (files == null || files.length == 0) throw new FileNotFoundException("The app was built without " + asset);

        FileUtils.deleteDirectory(destination);
        for (String file : files) {
            try (InputStream input = assets.open(asset + "/" + file)) {
                FileUtils.copyInputStreamToFile(input, new File(destination, file));
            }
        }
        FileUtils.writeStringToFile(marker, version, StandardCharsets.UTF_8);
    }
}
