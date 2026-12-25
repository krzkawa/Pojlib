package pojlib.install;

import com.google.gson.JsonElement;
import com.google.gson.annotations.SerializedName;

import java.util.Map;

public class VersionInfo {
    @SerializedName("id")
    public String id;
    @SerializedName("inheritsFrom")
    public String inheritsFrom;
    @SerializedName("type")
    public String type;
    @SerializedName("assetIndex")
    public AssetIndex assetIndex;
    @SerializedName("downloads")
    public Downloads downloads;
    @SerializedName("javaVersion")
    public JavaVersion javaVersion;
    @SerializedName("libraries")
    public Library[] libraries;
    @SerializedName("mainClass")
    public String mainClass;
    @SerializedName("arguments")
    public Arguments arguments;
    @SerializedName("assets")
    public String assets;

    public static class AssetIndex {
        @SerializedName("id")
        public String id;
        @SerializedName("sha1")
        public String sha1;
        @SerializedName("totalSize")
        public int totalSize;
        @SerializedName("url")
        public String url;
    }

    public static class JavaVersion {
        @SerializedName("component")
        public String component;
        @SerializedName("majorVersion")
        public int majorVersion;
    }

    public static class Downloads {
        @SerializedName("client")
        public Client client;

        public static class Client {
            @SerializedName("sha1")
            public String sha1;
            @SerializedName("url")
            public String url;
        }
    }

    /** Each argument is either a string, or an object with a "rules" array and a "value" */
    public static class Arguments {
        @SerializedName("game")
        public JsonElement[] game;
        @SerializedName("jvm")
        public JsonElement[] jvm;
    }

    public static class Rule {
        @SerializedName("action")
        public String action;
        @SerializedName("features")
        public Map<String, Boolean> features;
        @SerializedName("os")
        public Os os;

        public static class Os {
            @SerializedName("name")
            public String name;
            @SerializedName("arch")
            public String arch;
        }
    }

    public static class Library {
        @SerializedName("downloads")
        public Downloads downloads;
        @SerializedName("name")
        public String name;
        @SerializedName("url")
        public String url;
        @SerializedName("sha1")
        public String sha1;
        @SerializedName("rules")
        public Rule[] rules;

        public static class Downloads {
            @SerializedName("artifact")
            public Artifact artifact;
        }

        public static class Artifact {
            @SerializedName("path")
            public String path;
            @SerializedName("sha1")
            public String sha1;
            @SerializedName("size")
            public int size;
            @SerializedName("url")
            public String url;
        }
    }

    public static class Asset {
        @SerializedName("hash")
        public String hash;
        @SerializedName("size")
        public int size;
    }
}
