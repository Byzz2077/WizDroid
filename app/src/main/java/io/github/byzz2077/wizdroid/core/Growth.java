package io.github.byzz2077.wizdroid.core;

import java.util.ArrayList;
import java.util.List;

/** What has changed between an earlier snapshot and a tree. */
public final class Growth {
    public static final class Change {
        public final Node node;
        public final long bytes;

        Change(Node node, long bytes) {
            this.node = node;
            this.bytes = bytes;
        }
    }

    /** Smaller changes are noise. */
    private static final long MIN_CHANGE = 1_000_000;

    public final Snapshot before;
    /** Apps, folders and hidden data, the largest growth first and the largest shrinkage last. */
    public final List<Change> changes = new ArrayList<>();
    /** Change of the used space, including what cannot be attributed to anything that still exists. */
    public final long total;

    public Growth(Snapshot before, StorageTree tree) {
        this.before = before;
        total = tree.used() - before.used;
        collect(tree.root);
        changes.sort((a, b) -> Long.compare(b.bytes, a.bytes));
    }

    private void collect(Node node) {
        String key = Snapshot.key(node);
        if (key != null && node.kind != Node.Kind.APP_PART) {
            long bytes = Snapshot.sizeOf(node) - sizeBefore(key);
            if (Math.abs(bytes) >= MIN_CHANGE) changes.add(new Change(node, bytes));
        }
        if (node.kind == Node.Kind.APP) return;
        for (int i = 0; i < node.childCount(); i++) collect(node.child(i));
    }

    private long sizeBefore(String key) {
        Long size = before.sizes.get(key);
        return size == null ? 0 : size;
    }

    /** How much of a block is new, from 0 to 1, or a negative number if it shrank. */
    public double share(Node leaf) {
        if (leaf.size <= 0) return 0;
        if (leaf.kind == Node.Kind.FILE) return leaf.modified > before.time ? 1 : 0;
        String key = Snapshot.key(leaf);
        if (key == null) return 0;
        long bytes = Snapshot.sizeOf(leaf) - sizeBefore(key);
        return Math.abs(bytes) < MIN_CHANGE ? 0 : Math.max(-1, Math.min(1, (double) bytes / leaf.size));
    }

    /** Growth of an app, a folder with everything in it, or a block of space. */
    public long of(Node node) {
        if (node.kind == Node.Kind.FILE) return node.modified > before.time ? node.size : 0;
        if (node.kind == Node.Kind.APP || !node.isContainer()) {
            String key = Snapshot.key(node);
            return key == null ? 0 : Snapshot.sizeOf(node) - sizeBefore(key);
        }
        long bytes = node.kind == Node.Kind.FOLDER && Snapshot.key(node) != null
                ? Snapshot.sizeOf(node) - sizeBefore(Snapshot.key(node)) : 0;
        for (int i = 0; i < node.childCount(); i++) {
            if (node.child(i).isContainer()) bytes += of(node.child(i));
        }
        return bytes;
    }
}
