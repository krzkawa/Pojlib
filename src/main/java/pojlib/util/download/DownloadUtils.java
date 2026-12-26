package pojlib.util.download;

import org.apache.commons.codec.binary.Hex;
import org.apache.commons.codec.digest.DigestUtils;
import org.apache.commons.io.IOUtils;

import pojlib.API;
import pojlib.util.Logger;

import javax.net.ssl.SSLException;
import java.io.*;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.file.Files;
import java.util.Objects;
import javax.annotation.Nullable;

public class DownloadUtils {
    private static final int MAX_ATTEMPTS = 3;
    private static final long START = System.currentTimeMillis();

    private static void download(URL url, OutputStream os, long size) throws IOException {
        HttpURLConnection conn = (HttpURLConnection) url.openConnection();
        conn.setRequestProperty("User-Agent", "QuestCraft");
        conn.setConnectTimeout(10000);
        conn.setReadTimeout(30000);
        conn.setDoInput(true);
        conn.connect();

        int code = conn.getResponseCode();
        if (code != HttpURLConnection.HTTP_OK) throw new IOException("The server answered with " + code);
        if (size == -1) size = conn.getContentLengthLong();

        try (InputStream is = new StreamDL(conn.getInputStream(), size)) {
            IOUtils.copy(is, os);
        }
    }

    public static void downloadFile(String url, File out) throws IOException {
        downloadFile(url, out, -1);
    }

    public static void downloadFile(String url, File out, long size) throws IOException {
        Objects.requireNonNull(out.getParentFile()).mkdirs();
        deleteLeftovers(out, START);
        for (int attempt = 1; ; attempt++) {
            // Each attempt starts with an empty file
            File tempOut = File.createTempFile(out.getName(), ".part", out.getParentFile());
            try {
                try (OutputStream os = new BufferedOutputStream(Files.newOutputStream(tempOut.toPath()))) {
                    download(new URL(url), os, size);
                }
                if (!tempOut.renameTo(out)) throw new IOException("Couldn't create " + out);
                return;
            } catch (IOException e) {
                if (attempt >= MAX_ATTEMPTS || e instanceof SSLException) {
                    throw new IOException("Unable to download from " + url, e);
                }
            } finally {
                tempOut.delete();
            }
        }
    }

    /** Removes the parts of a file that were left behind when the app was closed during its download */
    static void deleteLeftovers(File out, long before) {
        File[] files = out.getParentFile().listFiles((dir, name) -> name.startsWith(out.getName())
                && name.substring(out.getName().length()).matches("\\d+\\.part"));
        if (files == null) return;
        for (File file : files) {
            // Newer ones can belong to another thread
            if (file.lastModified() < before) file.delete();
        }
    }

    public static boolean compareSHA1(File f, @Nullable String sourceSHA) {
        try {
            String sha1_dst;
            try (InputStream is = Files.newInputStream(f.toPath())) {
                sha1_dst = new String(Hex.encodeHex(DigestUtils.sha1(is)));
            }
            if (sourceSHA != null) return sha1_dst.equalsIgnoreCase(sourceSHA);
            else return true; // No hash provided

        } catch (IOException e) {
            Logger.getInstance().appendToLog("Issue while comparing SHA1: " + e);
            return false;
        }
    }
}
