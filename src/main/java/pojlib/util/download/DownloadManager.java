package pojlib.util.download;

import java.util.concurrent.atomic.AtomicLong;

public class DownloadManager {
    // Several threads download at the same time
    private static final AtomicLong downloadedBytes = new AtomicLong();
    private static final AtomicLong totalBytes = new AtomicLong();
    
    public static void addBytes(long add) {
        downloadedBytes.addAndGet(add);
    }
    
    public static void addTotalBytes(long add) {
        totalBytes.addAndGet(add);
    }

    public static void reset() {
        downloadedBytes.set(0);
        totalBytes.set(0);
    }

    public static boolean downloadsCompleted() {
        return downloadedBytes.get() == totalBytes.get();
    }

    public static float getPercentComplete() {
        long downloaded = downloadedBytes.get();
        long total = totalBytes.get();
        if(total == 0 || downloaded > total) {
            return 100.0f;
        }

        return (float) downloaded/total * 100;
    }
}


