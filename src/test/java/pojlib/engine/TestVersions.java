package pojlib.engine;

import com.google.gson.Gson;

import java.nio.file.Files;
import java.nio.file.Paths;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.Reader;
import java.nio.charset.StandardCharsets;

import pojlib.install.VersionInfo;

/** Reads the unmodified version jsons in the test resources */
final class TestVersions {
    private TestVersions() {}

    static VersionInfo read(String id) throws IOException {
        try (Reader reader = new InputStreamReader(TestVersions.class.getResourceAsStream("/versions/" + id + ".json"), StandardCharsets.UTF_8)) {
            return new Gson().fromJson(reader, VersionInfo.class);
        }
    }

    /** The list that the build puts into the app */
    static Substitutions substitutions() throws IOException {
        try (Reader reader = Files.newBufferedReader(Paths.get("build/generated/engine/assets/mojolauncher/substitutions.json"))) {
            return Substitutions.read(reader);
        }
    }
}
