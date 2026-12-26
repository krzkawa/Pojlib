package pojlib.util.json;

import java.io.File;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public class ProjectInfo {
    private static final Pattern MODRINTH_FILE = Pattern.compile("https://cdn\\.modrinth\\.com/data/([^/]+)/versions/([^/]+)/.*");

    public String slug;
    public String fileName;
    public String version;
    public String type = "mod";
    public String download_link;
    /** Turned off by the player. The file stays, with a name that the mod loader ignores. */
    public boolean disabled;

    /** Where the file of this project belongs in an instance */
    public File file(String gameDir) {
        boolean resourcePack = "resourcepack".equals(type);
        return new File(gameDir + (resourcePack ? "/resourcepacks" : "/mods"),
                (fileName == null ? slug : fileName) + (resourcePack ? ".zip" : ".jar") + (disabled ? ".disabled" : ""));
    }

    /** The id of the project on Modrinth, or null if the file isn't from there */
    public String modrinthProject() {
        return modrinthId(1);
    }

    /** The id of the installed version on Modrinth, or null if the file isn't from there */
    public String modrinthVersion() {
        return modrinthId(2);
    }

    private String modrinthId(int group) {
        if (download_link == null) return null;
        Matcher matcher = MODRINTH_FILE.matcher(download_link);
        return matcher.matches() ? matcher.group(group) : null;
    }
}
