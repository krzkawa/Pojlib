package pojlib.engine;

/** A library name from a version json: group:artifact:version[:classifier][@extension] */
public final class MavenCoordinate {
    public final String group;
    public final String artifact;
    public final String version;
    public final String classifier;
    public final String extension;

    private MavenCoordinate(String group, String artifact, String version, String classifier, String extension) {
        this.group = group;
        this.artifact = artifact;
        this.version = version;
        this.classifier = classifier;
        this.extension = extension;
    }

    public static MavenCoordinate parse(String name) {
        String extension = "jar";
        int at = name.indexOf('@');
        if (at != -1) {
            extension = name.substring(at + 1);
            name = name.substring(0, at);
        }

        String[] parts = name.split(":");
        if (parts.length < 3) {
            throw new IllegalArgumentException("Not a maven library name: " + name);
        }
        return new MavenCoordinate(parts[0], parts[1], parts[2], parts.length > 3 ? parts[3] : null, extension);
    }

    /** Everything but the version. Two libraries with the same key can't share a classpath. */
    public String key() {
        return group + ":" + artifact + (classifier == null ? "" : ":" + classifier);
    }

    /** The path of the file in a maven repository */
    public String path() {
        return group.replace('.', '/') + "/" + artifact + "/" + version + "/"
                + artifact + "-" + version + (classifier == null ? "" : "-" + classifier) + "." + extension;
    }

    /** Compare two dotted versions by their numbers. Anything after a non-numeric part is ignored. */
    public static int compareVersions(String left, String right) {
        String[] leftParts = left.split("[.\\-+]");
        String[] rightParts = right.split("[.\\-+]");
        for (int i = 0; i < Math.max(leftParts.length, rightParts.length); i++) {
            int leftPart = numberAt(leftParts, i);
            int rightPart = numberAt(rightParts, i);
            if (leftPart == -1 || rightPart == -1) return 0;
            if (leftPart != rightPart) return Integer.compare(leftPart, rightPart);
        }
        return 0;
    }

    private static int numberAt(String[] parts, int index) {
        if (index >= parts.length) return 0;
        try {
            return Integer.parseInt(parts[index]);
        } catch (NumberFormatException e) {
            return -1;
        }
    }
}
