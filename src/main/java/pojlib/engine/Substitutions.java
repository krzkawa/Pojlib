package pojlib.engine;

import android.content.res.AssetManager;

import com.google.gson.Gson;

import java.io.IOException;
import java.io.InputStreamReader;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import pojlib.install.VersionInfo;

/**
 * MojoLauncher's list of libraries that it builds for Android. Minecraft's own LWJGL is never used,
 * because its natives are built for desktop systems.
 */
public final class Substitutions {
    private static final String ASSET = "mojolauncher/substitutions.json";
    private static final String PLATFORM = "android-arm64";
    private static final String LWJGL_GROUP = "org.lwjgl";
    /**
     * Vivecraft brings the OpenXR and OpenVR modules of LWJGL 3.3.3, and modules only work with a
     * core of their own version or a newer one
     */
    private static final String OLDEST_LWJGL = "3.3.3";

    // Filled by Gson
    private Map<String, Entry> libraries;
    private Map<String, String> artifactMapping;

    private static final class Entry {
        boolean skip;
        String name;
        Map<String, String> natives;
        Downloads downloads;
    }

    private static final class Downloads {
        VersionInfo.Library.Artifact artifact;
        Map<String, VersionInfo.Library.Artifact> classifiers;
    }

    private Substitutions() {}

    public static Substitutions read(AssetManager assets) throws IOException {
        try (Reader reader = new InputStreamReader(assets.open(ASSET), StandardCharsets.UTF_8)) {
            return read(reader);
        }
    }

    static Substitutions read(Reader reader) {
        return new Gson().fromJson(reader, Substitutions.class);
    }

    static boolean appliesTo(MavenCoordinate library) {
        return library.group.equals(LWJGL_GROUP);
    }

    /**
     * @return the jars to use instead of a library, first the library and then its natives. Empty if
     *         Android doesn't need it.
     */
    List<ResolvedLibrary> replace(MavenCoordinate library) {
        List<ResolvedLibrary> replacements = new ArrayList<>();
        // Natives for desktop systems
        if (library.classifier != null && library.classifier.startsWith("natives")) return replacements;

        // MojoLauncher's SDL draws to an Android surface, which there isn't in VR
        if (library.artifact.equals("lwjgl-sdl")) {
            throw new IllegalArgumentException("This version of Minecraft uses SDL, which QuestCraft doesn't support yet");
        }

        String version = MavenCoordinate.compareVersions(library.version, OLDEST_LWJGL) < 0 ? OLDEST_LWJGL : library.version;
        String name = library.group + ":" + library.artifact + ":" + version
                + (library.classifier == null ? "" : ":" + library.classifier);
        Entry entry = libraries.get(artifactMapping.getOrDefault(name, name));
        if (entry == null) throw new IllegalArgumentException("There is no Android build of " + name);
        if (entry.skip) return replacements;

        replacements.add(resolve(entry.name, entry.downloads.artifact));
        if (entry.natives != null) {
            String classifier = entry.natives.get(PLATFORM);
            VersionInfo.Library.Artifact natives = classifier == null ? null : entry.downloads.classifiers.get(classifier);
            if (natives == null) throw new IllegalArgumentException("There are no arm64 natives for " + name);
            replacements.add(resolve(entry.name + ":" + classifier, natives));
        }
        return replacements;
    }

    private static ResolvedLibrary resolve(String name, VersionInfo.Library.Artifact artifact) {
        return new ResolvedLibrary(name, artifact.path, artifact.url, artifact.sha1, artifact.size);
    }
}
