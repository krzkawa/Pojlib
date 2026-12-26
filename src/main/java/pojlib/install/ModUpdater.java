package pojlib.install;

import com.google.gson.Gson;
import com.google.gson.JsonParseException;

import java.io.File;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.Reader;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;

import pojlib.util.Logger;
import pojlib.util.download.DownloadUtils;
import pojlib.util.json.MinecraftInstances;
import pojlib.util.json.ProjectInfo;

/**
 * Updates the mods and resource packs that the player added from Modrinth. QuestCraft's own mods are updated from its list
 * before every launch, and the ones of a modpack stay at the versions that the pack was made with.
 */
public final class ModUpdater {
    /** Where the answers and files of Modrinth come from. Tests have their own. */
    interface Source {
        <T> T get(String endpoint, Class<T> type) throws IOException;

        void download(String url, File target) throws IOException;
    }

    private static final Source MODRINTH = new Source() {
        @Override
        public <T> T get(String endpoint, Class<T> type) throws IOException {
            return fetch(endpoint, type);
        }

        @Override
        public void download(String url, File target) throws IOException {
            DownloadUtils.downloadFile(url, target);
        }
    };

    static class ModVersion {
        String id;
        String project_id;
        String version_number;
        String version_type;
        String date_published;
        VersionFile[] files;
        Dependency[] dependencies;

        VersionFile mainFile() {
            for (VersionFile file : files) {
                if (file.primary) return file;
            }
            return files[0];
        }
    }

    static class VersionFile {
        String url;
        String filename;
        boolean primary;
        Map<String, String> hashes;
    }

    static class Dependency {
        String project_id;
        String dependency_type;
    }

    static class Project {
        String slug;
    }

    /** What an update did */
    public static final class Result {
        public final List<String> updated = new ArrayList<>();
        public final List<String> added = new ArrayList<>();
        public final List<String> failed = new ArrayList<>();
        public int checked;

        /** The window for messages has space for a few lines */
        private static String names(List<String> all) {
            if (all.size() <= 6) return String.join(", ", all);
            return String.join(", ", all.subList(0, 5)) + " and " + (all.size() - 5) + " more";
        }

        /** A text for the player */
        public String describe() {
            if (checked == 0) {
                return "There are no mods to update. QuestCraft's own mods are updated when you press Play.";
            }
            StringBuilder text = new StringBuilder(updated.isEmpty()
                    ? (failed.isEmpty() ? "All mods you added are up to date." : "No mod was updated.")
                    : "Updated: " + names(updated) + ".");
            if (!added.isEmpty()) text.append(" Also needed and installed: ").append(names(added)).append(".");
            if (!failed.isEmpty()) text.append(" Failed: ").append(names(failed)).append(".");
            return text.toString();
        }
    }

    private final MinecraftInstances.Instance instance;
    private final Source source;

    public ModUpdater(MinecraftInstances.Instance instance) {
        this(instance, MODRINTH);
    }

    ModUpdater(MinecraftInstances.Instance instance, Source source) {
        this.instance = instance;
        this.source = source;
    }

    private static <T> T fetch(String endpoint, Class<T> type) throws IOException {
        HttpURLConnection connection = (HttpURLConnection) new URL("https://api.modrinth.com/v2/" + endpoint).openConnection();
        connection.setRequestProperty("User-Agent", "QuestCraft");
        connection.setConnectTimeout(10000);
        connection.setReadTimeout(30000);
        try {
            if (connection.getResponseCode() != HttpURLConnection.HTTP_OK) {
                throw new IOException("Modrinth answered with " + connection.getResponseCode());
            }
            try (Reader reader = new InputStreamReader(connection.getInputStream(), StandardCharsets.UTF_8)) {
                T answer = new Gson().fromJson(reader, type);
                if (answer == null) throw new IOException("Modrinth's answer was empty");
                return answer;
            } catch (JsonParseException e) {
                throw new IOException("Modrinth's answer can't be read", e);
            }
        } finally {
            connection.disconnect();
        }
    }

    /** Older instances don't have the file name of a mod from a pack either, so this works for them too */
    private boolean isAddedByPlayer(ProjectInfo project) {
        return project.fileName != null && project.modrinthProject() != null && !instance.isListed(project);
    }

    public Result update() {
        Result result = new Result();
        for (ProjectInfo project : instance.toArray()) {
            if (!isAddedByPlayer(project)) continue;
            result.checked++;
            try {
                ModVersion newer = findUpdate(versions(project.modrinthProject(), project.type), project.modrinthVersion());
                if (newer == null) continue;
                // First, because the new version may not start without them
                addDependencies(newer, project.type, result);
                replace(project, newer);
                result.updated.add(project.slug);
            } catch (IOException e) {
                Logger.getInstance().appendToLog("Couldn't update " + project.slug + ": " + e);
                result.failed.add(project.slug);
            }
        }
        return result;
    }

    private ModVersion[] versions(String project, String type) throws IOException {
        String query = "game_versions=" + URLEncoder.encode("[\"" + instance.versionName + "\"]", "UTF-8");
        if ("mod".equals(type)) {
            boolean quilt = instance.loaderProfile != null && instance.loaderProfile.startsWith("quilt");
            query += "&loaders=" + URLEncoder.encode(quilt ? "[\"quilt\",\"fabric\"]" : "[\"fabric\"]", "UTF-8");
        }
        return source.get("project/" + project + "/version?" + query, ModVersion[].class);
    }

    private static int stability(ModVersion version) {
        return Arrays.asList("alpha", "beta", "release").indexOf(version.version_type);
    }

    /**
     * The newest version that is at least as stable as the installed one, or null if that's the installed one.
     * Only the versions for this version of Minecraft are given, so the installed one can be missing.
     */
    static ModVersion findUpdate(ModVersion[] versions, String installedId) {
        ModVersion installed = null;
        for (ModVersion version : versions) {
            if (version.id.equals(installedId)) installed = version;
        }

        ModVersion newest = installed;
        int stability = installed == null ? 2 : stability(installed);
        for (ModVersion version : versions) {
            if (version.files.length == 0 || stability(version) < stability) continue;
            if (newest == null || Instant.parse(version.date_published).isAfter(Instant.parse(newest.date_published))) {
                newest = version;
            }
        }
        return newest == installed ? null : newest;
    }

    private boolean isInstalled(String project, String slug) {
        for (ProjectInfo info : instance.toArray()) {
            if (project.equals(info.modrinthProject()) || info.slug.equalsIgnoreCase(slug)) return true;
        }
        return false;
    }

    private void addDependencies(ModVersion version, String type, Result result) throws IOException {
        if (version.dependencies == null) return;
        for (Dependency dependency : version.dependencies) {
            if (!"required".equals(dependency.dependency_type) || dependency.project_id == null) continue;
            if (isInstalled(dependency.project_id, null)) continue;
            // Some mods of QuestCraft's list aren't from Modrinth, but have the same name there
            String slug = source.get("project/" + dependency.project_id, Project.class).slug;
            if (isInstalled(dependency.project_id, slug)) continue;

            ModVersion[] versions = versions(dependency.project_id, type);
            ModVersion newest = findUpdate(versions, null);
            if (newest == null && versions.length > 0) newest = versions[0];
            if (newest == null || newest.files.length == 0) {
                throw new IOException("It needs " + slug + ", which isn't available for " + instance.versionName);
            }

            ProjectInfo info = new ProjectInfo();
            info.slug = slug;
            info.type = type;
            replace(info, newest);
            List<ProjectInfo> projects = new ArrayList<>(Arrays.asList(instance.toArray()));
            projects.add(info);
            instance.extProjects = projects.toArray(new ProjectInfo[0]);
            result.added.add(slug);
            addDependencies(newest, type, result);
        }
    }

    /** Downloads a version, and only removes the old file once the new one is complete */
    private void replace(ProjectInfo project, ModVersion version) throws IOException {
        VersionFile newFile = version.mainFile();
        if (newFile.filename.contains("/")) throw new IOException("The file name " + newFile.filename + " isn't allowed");

        ProjectInfo updated = new ProjectInfo();
        updated.slug = project.slug;
        updated.type = project.type;
        updated.disabled = project.disabled;
        updated.fileName = newFile.filename;
        File target = updated.file(instance.gameDir);
        // The loader ignores this name if the app is closed now
        File download = new File(target.getPath() + ".update");
        try {
            source.download(newFile.url, download);
            if (!DownloadUtils.compareSHA1(download, newFile.hashes == null ? null : newFile.hashes.get("sha1"))) {
                throw new IOException("The downloaded file is damaged");
            }
            File old = project.fileName == null ? null : project.file(instance.gameDir);
            Files.move(download.toPath(), target.toPath(), StandardCopyOption.REPLACE_EXISTING);
            if (old != null && !old.equals(target)) old.delete();
        } finally {
            download.delete();
        }

        project.fileName = newFile.filename;
        project.version = version.version_number;
        project.download_link = newFile.url;
    }
}
