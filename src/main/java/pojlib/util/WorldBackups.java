package pojlib.util;

import org.apache.commons.io.FileUtils;

import java.io.BufferedOutputStream;
import java.io.File;
import java.io.IOException;
import java.nio.file.FileVisitResult;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.SimpleFileVisitor;
import java.nio.file.attribute.BasicFileAttributes;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import java.util.zip.Deflater;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

/**
 * Copies of the worlds of an instance, made before the game starts. They are outside of the instance, as
 * backups/instance/world/time.zip, so they also survive when it's deleted.
 */
public final class WorldBackups {
    /** The game and the headset need free space too */
    public static final long RESERVED_SPACE = 1_500_000_000L;
    private static final int KEPT = 3;
    private static final long DAY = 24 * 60 * 60 * 1000L;

    /** One backup. Unity reads the fields. */
    public static final class Backup {
        public String world;
        /** When it was made, in milliseconds since 1970 */
        public long time;
        public long size;
        public String path;
    }

    private final File saves;
    private final File backups;

    public WorldBackups(File gameDir, File userHome) {
        saves = new File(gameDir, "saves");
        backups = new File(userHome, "backups/" + gameDir.getName());
    }

    private static File[] list(File folder) {
        File[] files = folder.listFiles();
        return files == null ? new File[0] : files;
    }

    /** Backs up every world that was played since its last backup. A world that fails doesn't stop the others. */
    public void backUpChanged() {
        for (File world : list(saves)) {
            File level = new File(world, "level.dat");
            if (!level.isFile()) continue;

            List<Backup> existing = of(world.getName());
            if (!existing.isEmpty() && existing.get(0).time >= level.lastModified()) continue;
            Logger.getInstance().appendToLog("Backing up the world " + world.getName());
            try {
                backUp(world, System.currentTimeMillis());
            } catch (IOException e) {
                Logger.getInstance().appendToLog("Couldn't back up the world " + world.getName() + ": " + e.getMessage());
            }
        }
    }

    void backUp(File world, long time) throws IOException {
        File folder = new File(backups, world.getName());
        FileUtils.forceMkdir(folder);
        for (File file : list(folder)) {
            // Left behind when the app was closed during a backup
            if (file.getName().endsWith(".part")) file.delete();
        }

        long size = FileUtils.sizeOfDirectory(world);
        if (folder.getUsableSpace() - size < RESERVED_SPACE) {
            throw new IOException("There isn't enough free space, it needs " + size / 1_000_000 + " MB");
        }

        File partial = new File(folder, time + ".zip.part");
        try {
            zip(world.toPath(), partial);
            if (!partial.renameTo(new File(folder, time + ".zip"))) throw new IOException("Couldn't rename " + partial);
        } finally {
            partial.delete();
        }
        prune(of(world.getName()));
    }

    private static void zip(Path world, File target) throws IOException {
        try (ZipOutputStream out = new ZipOutputStream(new BufferedOutputStream(Files.newOutputStream(target.toPath()), 1 << 16))) {
            Files.walkFileTree(world, new SimpleFileVisitor<Path>() {
                @Override
                public FileVisitResult visitFile(Path file, BasicFileAttributes attributes) throws IOException {
                    String name = world.relativize(file).toString();
                    // The game writes this one again, and nobody can read it while a world is open
                    if (!attributes.isRegularFile() || name.equals("session.lock")) return FileVisitResult.CONTINUE;

                    // Chunks are compressed already, and they are nearly everything in a world
                    out.setLevel(name.endsWith(".mca") ? Deflater.NO_COMPRESSION : Deflater.BEST_SPEED);
                    ZipEntry entry = new ZipEntry(name);
                    entry.setTime(attributes.lastModifiedTime().toMillis());
                    out.putNextEntry(entry);
                    Files.copy(file, out);
                    out.closeEntry();
                    return FileVisitResult.CONTINUE;
                }
            });
        }
    }

    /**
     * Keeps the two newest backups and one that is at least a day older. Otherwise a few starts in a row would replace
     * every backup from before something went wrong.
     */
    private static void prune(List<Backup> newestFirst) {
        if (newestFirst.size() <= KEPT) return;
        Backup older = newestFirst.get(newestFirst.size() - 1);
        for (int i = KEPT - 1; i < newestFirst.size(); i++) {
            if (newestFirst.get(0).time - newestFirst.get(i).time >= DAY) {
                older = newestFirst.get(i);
                break;
            }
        }
        for (Backup backup : newestFirst.subList(KEPT - 1, newestFirst.size())) {
            if (backup != older) new File(backup.path).delete();
        }
    }

    /** The backups of one world, the newest first */
    private List<Backup> of(String world) {
        List<Backup> found = new ArrayList<>();
        for (File file : list(new File(backups, world))) {
            if (!file.getName().matches("\\d{1,18}\\.zip")) continue;
            Backup backup = new Backup();
            backup.world = world;
            backup.time = Long.parseLong(file.getName().replace(".zip", ""));
            backup.size = file.length();
            backup.path = file.getPath();
            found.add(backup);
        }
        found.sort((a, b) -> Long.compare(b.time, a.time));
        return found;
    }

    /** All backups of the instance, the newest first */
    public Backup[] all() {
        List<Backup> found = new ArrayList<>();
        for (File world : list(backups)) {
            found.addAll(of(world.getName()));
        }
        found.sort((a, b) -> Long.compare(b.time, a.time));
        return found.toArray(new Backup[0]);
    }

    /**
     * Unpacks a backup as a world of its own, so that nothing gets replaced.
     *
     * @return the folder name of the world. It's the original one if that world doesn't exist anymore.
     */
    public String restore(Backup backup) throws IOException {
        File archive = new File(backup.path);
        // Chunks aren't compressed in it, so the world has about the same size
        if (backups.getUsableSpace() - archive.length() < RESERVED_SPACE) {
            throw new IOException("There isn't enough free space. It needs " + archive.length() / 1_000_000 + " MB.");
        }

        String name = backup.world;
        if (new File(saves, name).exists()) {
            String copy = name + " backup " + new SimpleDateFormat("yyyy-MM-dd HH-mm", Locale.ROOT).format(new Date(backup.time));
            name = copy;
            for (int number = 2; new File(saves, name).exists(); number++) {
                name = copy + " (" + number + ")";
            }
        }

        // The game doesn't list it before it's complete, because the last step gives it its name
        File partial = new File(saves.getParentFile(), "restoring-" + backup.time);
        try {
            FileUtils.deleteDirectory(partial);
            FileUtil.extractArchive(archive, partial);
            FileUtils.forceMkdir(saves);
            if (!partial.renameTo(new File(saves, name))) throw new IOException("Couldn't create the world " + name);
        } finally {
            FileUtils.deleteQuietly(partial);
        }
        return name;
    }
}
