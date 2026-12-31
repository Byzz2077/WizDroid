package io.github.byzz2077.wizdroid.core;

import java.util.Set;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicLong;

/**
 * Reads a folder tree with several threads. On Android every call goes through a FUSE daemon, so
 * most of the time is spent waiting and more threads than cores still help.
 */
public final class FileScanner {
    /** The two file system calls the scanner needs. */
    public interface Source {
        /** Names in a folder, or null when it cannot be read. */
        String[] list(String path);

        /** Size on disk in bytes, {@link #FOLDER} for a folder, or {@link #SKIP} to leave it out. */
        long stat(String path);
    }

    public static final long FOLDER = -1;
    public static final long SKIP = -2;
    private static final int THREADS = 8;

    private final Source source;
    private final Set<String> excluded;
    public final AtomicLong files = new AtomicLong();
    public final AtomicLong bytes = new AtomicLong();

    public FileScanner(Source source, Set<String> excludedPaths) {
        this.source = source;
        this.excluded = excludedPaths;
    }

    /** Fills a mount node with everything below its path and finishes it. */
    public Node scan(Node mount) throws InterruptedException {
        ExecutorService pool = Executors.newFixedThreadPool(THREADS);
        AtomicLong openFolders = new AtomicLong(1);
        CountDownLatch done = new CountDownLatch(1);
        try {
            pool.execute(() -> read(mount, mount.mountPath, pool, openFolders, done));
            done.await();
        } finally {
            pool.shutdownNow();
        }
        mount.finish();
        return mount;
    }

    private void read(
            Node folder, String path, ExecutorService pool, AtomicLong openFolders, CountDownLatch done) {
        try {
            String[] names = source.list(path);
            if (names == null) return;
            for (String name : names) {
                String childPath = path + '/' + name;
                if (excluded.contains(childPath)) continue;
                long size = source.stat(childPath);
                if (size == SKIP) continue;
                if (size == FOLDER) {
                    Node child = Node.folder(name);
                    folder.add(child);
                    openFolders.incrementAndGet();
                    pool.execute(() -> read(child, childPath, pool, openFolders, done));
                } else {
                    folder.add(Node.file(name, size));
                    files.incrementAndGet();
                    bytes.addAndGet(size);
                }
            }
        } finally {
            if (openFolders.decrementAndGet() == 0) done.countDown();
        }
    }
}
