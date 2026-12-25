package pojlib.engine;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import pojlib.install.VersionInfo;

/** Works out which libraries a version of the game needs on Android */
public final class LibraryResolver {
    private static final String MINECRAFT_LIBRARIES = "https://libraries.minecraft.net/";
    private static final String MAVEN_CENTRAL = "https://repo1.maven.org/maven2/";

    private LibraryResolver() {}

    /**
     * @param versions The version jsons to merge. When a library is in more than one of them, the
     *                 first json wins, so a mod loader goes before the Minecraft version it's for.
     */
    public static List<ResolvedLibrary> resolve(VersionInfo... versions) {
        Map<String, ResolvedLibrary> libraries = new LinkedHashMap<>();
        for (VersionInfo version : versions) {
            for (VersionInfo.Library library : version.libraries) {
                if (!Rules.allow(library.rules)) continue;

                MavenCoordinate coordinate = MavenCoordinate.parse(library.name);
                // The engine has its own, see LwjglComponent
                if (coordinate.group.equals("org.lwjgl")) continue;

                ResolvedLibrary resolved = resolve(library, coordinate);
                if (resolved != null && !libraries.containsKey(coordinate.key())) {
                    libraries.put(coordinate.key(), resolved);
                }
            }
        }
        return new ArrayList<>(libraries.values());
    }

    private static ResolvedLibrary resolve(VersionInfo.Library library, MavenCoordinate coordinate) {
        ResolvedLibrary replacement = replaceForAndroid(coordinate);
        if (replacement != null) return replacement;

        if (library.downloads != null) {
            VersionInfo.Library.Artifact artifact = library.downloads.artifact;
            // Without an artifact there are only natives in it, for desktop systems
            if (artifact == null) return null;
            String path = artifact.path != null ? artifact.path : coordinate.path();
            return new ResolvedLibrary(library.name, path, artifact.url, artifact.sha1, artifact.size);
        }

        String repository = library.url != null ? library.url : MINECRAFT_LIBRARIES;
        if (!repository.endsWith("/")) repository += "/";
        return new ResolvedLibrary(library.name, coordinate.path(), repository + coordinate.path(), library.sha1, 0);
    }

    /** The same replacements that Amethyst makes: older builds of these don't work on Android */
    private static ResolvedLibrary replaceForAndroid(MavenCoordinate coordinate) {
        if (coordinate.key().equals("net.java.dev.jna:jna")
                && MavenCoordinate.compareVersions(coordinate.version, "5.13.0") < 0) {
            return fromMavenCentral("net.java.dev.jna:jna:5.13.0", "1200e7ebeedbe0d10062093f32925a912020e747");
        }
        if (coordinate.key().equals("com.github.oshi:oshi-core") && coordinate.version.startsWith("6.2.")) {
            return fromMavenCentral("com.github.oshi:oshi-core:6.3.0", "9e98cf55be371cafdb9c70c35d04ec2a8c2b42ac");
        }
        return null;
    }

    private static ResolvedLibrary fromMavenCentral(String name, String sha1) {
        String path = MavenCoordinate.parse(name).path();
        return new ResolvedLibrary(name, path, MAVEN_CENTRAL + path, sha1, 0);
    }
}
