package io.github.byzz2077.wizdroid.core;

import java.io.IOException;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicLong;

/**
 * Finds files with the same contents. Files of the same length are narrowed down by a checksum of their
 * beginning and end, and what is left is compared by a checksum of everything.
 */
public final class Duplicates {
    /** Access to the contents of a file. */
    public interface Reader {
        /** Feeds part of a file to a digest. */
        void digest(String path, long offset, long count, MessageDigest digest) throws IOException;
    }

    /** Files with the same contents, oldest first. */
    public static final class Group {
        public final List<Node> files;

        Group(List<Node> files, Map<Node, String> paths) {
            this.files = files;
            files.sort((a, b) -> a.modified != b.modified
                    ? Long.compare(a.modified, b.modified) : paths.get(a).compareTo(paths.get(b)));
        }

        /** Space taken by every copy but one. */
        public long waste() {
            return FileQuery.totalSize(files) - files.get(0).size;
        }
    }

    /** Smaller files are not worth the time and rarely copies made by hand. */
    public static final long MIN_LENGTH = 64 * 1024;
    private static final long SAMPLE = 16 * 1024;

    private final Reader reader;
    private final Map<String, List<Node>> byLength = new HashMap<>();
    private final Map<Node, String> paths = new IdentityHashMap<>();
    private final AtomicBoolean cancelled = new AtomicBoolean();
    /** Bytes compared so far. */
    public final AtomicLong progress = new AtomicLong();

    /**
     * Reads everything it needs from the tree right away, so that the tree may change while
     * {@link #find()} is running.
     */
    public Duplicates(Reader reader, List<Node> files) {
        this.reader = reader;
        for (Node file : files) {
            if (file.length >= MIN_LENGTH) add(byLength, Long.toString(file.length), file);
        }
        byLength.values().removeIf(sameLength -> sameLength.size() < 2);
        for (List<Node> sameLength : byLength.values()) {
            for (Node file : sameLength) paths.put(file, file.path());
        }
    }

    public void cancel() {
        cancelled.set(true);
    }

    /** Groups the files, most wasteful group first. Returns null when cancelled. */
    public List<Group> find() {
        List<Group> groups = new ArrayList<>();
        for (List<Node> sameLength : byLength.values()) {
            for (List<Node> sameEnds : split(sameLength, false)) {
                for (List<Node> same : split(sameEnds, true)) groups.add(new Group(same, paths));
            }
            if (cancelled.get()) return null;
        }
        groups.sort((a, b) -> Long.compare(b.waste(), a.waste()));
        return groups;
    }

    /** Splits files into sets with the same checksum and drops the ones that are alone. */
    private List<List<Node>> split(List<Node> files, boolean whole) {
        Map<String, List<Node>> byDigest = new HashMap<>();
        for (Node file : files) {
            if (cancelled.get()) return new ArrayList<>();
            try {
                add(byDigest, digest(file, whole), file);
            } catch (IOException ignored) {
                // Gone or unreadable, so it cannot be offered as a copy.
            }
        }
        List<List<Node>> result = new ArrayList<>();
        for (List<Node> same : byDigest.values()) if (same.size() > 1) result.add(same);
        return result;
    }

    private String digest(Node file, boolean whole) throws IOException {
        MessageDigest digest;
        try {
            digest = MessageDigest.getInstance("SHA-256");
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
        String path = paths.get(file);
        if (whole) {
            long step = 4 << 20;
            for (long at = 0; at < file.length && !cancelled.get(); at += step) {
                long count = Math.min(step, file.length - at);
                reader.digest(path, at, count, digest);
                progress.addAndGet(count);
            }
        } else {
            reader.digest(path, 0, SAMPLE, digest);
            reader.digest(path, file.length - SAMPLE, SAMPLE, digest);
        }
        StringBuilder text = new StringBuilder();
        for (byte part : digest.digest()) text.append(Character.forDigit(part >> 4 & 15, 16)).append(Character.forDigit(part & 15, 16));
        return text.toString();
    }

    private static void add(Map<String, List<Node>> map, String key, Node file) {
        List<Node> list = map.get(key);
        if (list == null) map.put(key, list = new ArrayList<>());
        list.add(file);
    }
}
