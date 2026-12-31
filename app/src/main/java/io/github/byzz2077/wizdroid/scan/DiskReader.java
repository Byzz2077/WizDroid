package io.github.byzz2077.wizdroid.scan;

import io.github.byzz2077.wizdroid.core.Duplicates;
import java.io.EOFException;
import java.io.IOException;
import java.io.RandomAccessFile;
import java.security.MessageDigest;

/** Reads file contents for the duplicate search. Not safe for use by several threads. */
public final class DiskReader implements Duplicates.Reader {
    private final byte[] buffer = new byte[256 * 1024];

    @Override
    public void digest(String path, long offset, long count, MessageDigest digest) throws IOException {
        try (RandomAccessFile file = new RandomAccessFile(path, "r")) {
            file.seek(offset);
            while (count > 0) {
                int read = file.read(buffer, 0, (int) Math.min(buffer.length, count));
                if (read < 0) throw new EOFException(path);
                digest.update(buffer, 0, read);
                count -= read;
            }
        }
    }
}
