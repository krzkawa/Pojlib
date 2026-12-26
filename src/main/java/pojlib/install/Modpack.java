package pojlib.install;

import org.apache.commons.io.FileUtils;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import pojlib.util.Logger;
import pojlib.util.download.DownloadUtils;
import pojlib.util.json.ModrinthIndexJson;
import pojlib.util.json.ProjectInfo;

/** The contents of an unpacked .mrpack file, see https://support.modrinth.com/en/articles/8802351 */
public final class Modpack {
    private static final String VIVECRAFT = "wGoQDPN5";

    private Modpack() {}

    private static boolean isMod(ModrinthIndexJson.ModpackFile file) {
        return file.path.startsWith("mods/") && file.path.endsWith(".jar");
    }

    private static boolean isForClient(ModrinthIndexJson.ModpackFile file) {
        return file.env == null || !"unsupported".equals(file.env.get("client"));
    }

    /** The mods of the pack. Core mods are left out, because the instance has the versions that work in VR. */
    public static List<ProjectInfo> mods(ModrinthIndexJson index, List<ProjectInfo> coreMods) {
        Set<String> coreProjects = new HashSet<>();
        // QuestCraft's own build isn't from Modrinth
        coreProjects.add(VIVECRAFT);
        for (ProjectInfo mod : coreMods) {
            if (mod.modrinthProject() != null) coreProjects.add(mod.modrinthProject());
        }

        List<ProjectInfo> mods = new ArrayList<>();
        for (ModrinthIndexJson.ModpackFile file : index.files) {
            if (!isMod(file) || !isForClient(file)) continue;

            ProjectInfo info = new ProjectInfo();
            info.slug = file.path.replaceAll(".*/", "").replaceAll("\\..*", "");
            info.version = "1.0.0";
            info.download_link = file.downloads[0];
            if (!coreProjects.contains(info.modrinthProject())) mods.add(info);
        }
        return mods;
    }

    /** Copies the settings and other files that are in the pack itself */
    public static void copyOverrides(File pack, File gameDir) throws IOException {
        // The ones for the client replace the ones for both
        for (String name : new String[] {"overrides", "client-overrides"}) {
            File overrides = new File(pack, name);
            if (overrides.isDirectory()) FileUtils.copyDirectory(overrides, gameDir);
        }
    }

    /** Downloads what isn't a mod, like resource packs and shaders. The game also runs without them, so a failure isn't one of the pack. */
    public static void downloadOtherFiles(ModrinthIndexJson index, File gameDir) {
        for (ModrinthIndexJson.ModpackFile file : index.files) {
            if (isMod(file) || !isForClient(file)) continue;
            try {
                File target = new File(gameDir, file.path);
                if (!target.getCanonicalPath().startsWith(gameDir.getCanonicalPath() + File.separator)) {
                    throw new IOException("It's outside of the instance");
                }
                String sha1 = file.hashes == null ? null : file.hashes.get("sha1");
                if (target.exists() && DownloadUtils.compareSHA1(target, sha1)) continue;
                DownloadUtils.downloadFile(file.downloads[0], target);
            } catch (IOException e) {
                Logger.getInstance().appendToLog("Couldn't install " + file.path + " of the modpack: " + e);
            }
        }
    }
}
