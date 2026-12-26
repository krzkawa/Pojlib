package pojlib.util;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.StandardCopyOption;

public class GsonUtils {
    public static final Gson GLOBAL_GSON = new GsonBuilder().setPrettyPrinting().create();

    public static <T> T jsonFileToObject(String path, Class<T> tClass) {
        try (Reader reader = Files.newBufferedReader(Paths.get(path), StandardCharsets.UTF_8)) {
            return new Gson().fromJson(reader, tClass);
        } catch (IOException e) {
            return null;
        }
    }

    public static void objectToJsonFile(String path, Object object) {
        File dir = new File(path).getParentFile();
        if (dir != null) dir.mkdirs();

        // Written next to the old file first, so that the instances aren't lost if the app is closed halfway
        Path target = Paths.get(path);
        Path partial = Paths.get(path + "." + Thread.currentThread().getId() + ".part");
        try {
            try (Writer writer = Files.newBufferedWriter(partial, StandardCharsets.UTF_8)) {
                GLOBAL_GSON.toJson(object, writer);
            }
            Files.move(partial, target, StandardCopyOption.REPLACE_EXISTING);
        } catch (IOException e) {
            Logger.getInstance().appendToLog("Couldn't write " + path + ": " + e);
        } finally {
            partial.toFile().delete();
        }
    }
}
