package pojlib.install;

import com.google.gson.JsonParseException;
import com.google.gson.annotations.SerializedName;

import java.io.File;

import pojlib.APIHandler;
import pojlib.util.Constants;
import pojlib.util.GsonUtils;
import pojlib.util.Logger;

public class MinecraftMeta {

    private static final APIHandler handler = new APIHandler(Constants.MOJANG_META_URL);

    public static class MinecraftVersions {
        @SerializedName("versions")
        public MinecraftVersion[] versions;
    }

    public static class MinecraftVersion {
        @SerializedName("id")
        public String id;
        @SerializedName("sha1")
        public String sha1;
    }

    public static MinecraftVersion[] getVersions() {
        return handler.get("mc/game/version_manifest_v2.json", MinecraftVersions.class).versions;
    }

    /** Get the info of a Minecraft version, and keep a copy of it for when there is no connection */
    public static VersionInfo getVersionInfo(String versionName) {
        MinecraftVersions versions = handler.get("mc/game/version_manifest_v2.json", MinecraftVersions.class);
        if (versions != null) {
            for (MinecraftVersion minecraftVersion : versions.versions) {
                if (!minecraftVersion.id.equals(versionName)) continue;

                VersionInfo info = handler.get(String.format("v1/packages/%s/%s.json", minecraftVersion.sha1, minecraftVersion.id), VersionInfo.class);
                if (info == null) break;
                cacheVersionInfo(info);
                return info;
            }
        }
        return readCachedVersionInfo(versionName);
    }

    public static void cacheVersionInfo(VersionInfo info) {
        GsonUtils.objectToJsonFile(cacheFile(info.id).getAbsolutePath(), info);
    }

    /** @return the info of a Minecraft version or mod loader that was installed earlier, or null */
    public static VersionInfo readCachedVersionInfo(String versionName) {
        try {
            return GsonUtils.jsonFileToObject(cacheFile(versionName).getAbsolutePath(), VersionInfo.class);
        } catch (JsonParseException e) {
            Logger.getInstance().appendToLog("The saved info of " + versionName + " is damaged: " + e);
            return null;
        }
    }

    private static File cacheFile(String versionName) {
        return new File(Constants.USER_HOME, "versions/" + versionName + "/" + versionName + ".json");
    }
}
