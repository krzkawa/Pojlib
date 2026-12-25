package pojlib.engine;

/** A library that has to be on the classpath, and where to get it from */
public final class ResolvedLibrary {
    public final String name;
    /** Path inside the libraries folder */
    public final String path;
    public final String url;
    /** Null when the version json doesn't have it. The repository serves it at {@link #url} + ".sha1" */
    public final String sha1;
    /** 0 when unknown */
    public final long size;

    ResolvedLibrary(String name, String path, String url, String sha1, long size) {
        this.name = name;
        this.path = path;
        this.url = url;
        this.sha1 = sha1;
        this.size = size;
    }
}
