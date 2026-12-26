package pojlib.util.download;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.apache.commons.io.IOUtils;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;

import java.io.ByteArrayInputStream;
import java.io.IOException;

public class DownloadManagerTest {
    @Before
    @After
    public void reset() {
        DownloadManager.reset();
    }

    @Test
    public void countsEveryByteOnce() throws IOException {
        byte[] data = new byte[20000];
        StreamDL stream = new StreamDL(new ByteArrayInputStream(data), data.length);
        assertFalse(DownloadManager.downloadsCompleted());
        assertEquals(0, stream.read());
        assertEquals(data.length - 1, IOUtils.toByteArray(stream).length);
        assertTrue(DownloadManager.downloadsCompleted());
        assertEquals(100f, DownloadManager.getPercentComplete(), 0);
    }

    @Test
    public void anUnknownLengthDoesNotLowerTheTotal() {
        DownloadManager.addTotalBytes(100);
        new StreamDL(new ByteArrayInputStream(new byte[0]), -1);
        DownloadManager.addBytes(50);
        assertEquals(50f, DownloadManager.getPercentComplete(), 0);
    }

    @Test
    public void countsDownloadsOfSeveralThreads() throws InterruptedException {
        Thread[] threads = new Thread[4];
        for (int i = 0; i < threads.length; i++) {
            threads[i] = new Thread(() -> {
                for (int n = 0; n < 100000; n++) {
                    DownloadManager.addTotalBytes(1);
                    DownloadManager.addBytes(1);
                }
            });
            threads[i].start();
        }
        for (Thread thread : threads) thread.join();
        DownloadManager.addTotalBytes(400000);
        assertEquals(50f, DownloadManager.getPercentComplete(), 0);
    }
}
