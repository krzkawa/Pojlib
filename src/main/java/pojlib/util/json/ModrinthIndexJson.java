package pojlib.util.json;

import com.google.gson.annotations.SerializedName;

import java.util.Map;

public class ModrinthIndexJson {
    public String versionId;
    public String name;
    public String summary;
    public ModpackFile[] files;
    public Dependencies dependencies;

    public static class ModpackFile {
        public String path;
        public String[] downloads;
        public int fileSize;
        /** Whether the file is for the "client" and the "server", or null if it's for both */
        public Map<String, String> env;
        public Map<String, String> hashes;
    }

    public static class Dependencies {
        public String minecraft;
        @SerializedName("fabric-loader")
        public String fabricLoader;
    }
}
