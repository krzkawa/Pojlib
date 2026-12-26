package pojlib.util.download;

import java.io.FilterInputStream;
import java.io.IOException;
import java.io.InputStream;

/** Counts the bytes of a download for the progress bar */
public class StreamDL extends FilterInputStream {
    public StreamDL(InputStream in, long totalBytes) {
        super(in);
        // The server doesn't have to say how long the file is
        DownloadManager.addTotalBytes(Math.max(totalBytes, 0));
    }

    @Override
    public int read() throws IOException {
        int b = in.read();
        if (b != -1) DownloadManager.addBytes(1);
        return b;
    }

    @Override
    public int read(byte[] buffer, int offset, int length) throws IOException {
        int count = in.read(buffer, offset, length);
        if (count > 0) DownloadManager.addBytes(count);
        return count;
    }
}
