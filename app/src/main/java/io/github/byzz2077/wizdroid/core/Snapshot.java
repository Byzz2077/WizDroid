package io.github.byzz2077.wizdroid.core;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.Writer;
import java.util.HashMap;
import java.util.Map;

/** The sizes of all apps and folders at one moment, to compare a later scan with. */
public final class Snapshot {
    private static final String HEADER = "wizdroid-snapshot 1";
    static final String HIDDEN = "hidden";

    /** In seconds since 1970. */
    public final long time;
    /** Used space on the whole phone. */
    public final long used;
    final Map<String, Long> sizes = new HashMap<>();

    private Snapshot(long time, long used) {
        this.time = time;
        this.used = used;
    }

    public static Snapshot of(StorageTree tree, long time) {
        Snapshot snapshot = new Snapshot(time, tree.used());
        snapshot.collect(tree.root);
        return snapshot;
    }

    private void collect(Node node) {
        String key = key(node);
        if (key != null) sizes.put(key, sizeOf(node));
        for (int i = 0; i < node.childCount(); i++) collect(node.child(i));
    }

    /** Folders are compared by the files directly in them, so that growth shows where it happened. */
    static long sizeOf(Node node) {
        if (node.kind != Node.Kind.FOLDER) return node.size;
        long own = 0;
        for (int i = 0; i < node.childCount(); i++) {
            if (node.child(i).kind == Node.Kind.FILE) own += node.child(i).size;
        }
        return own;
    }

    /** Null for nodes that are not compared: single files, groups, and folders without files. */
    static String key(Node node) {
        switch (node.kind) {
            case APP: return "app " + node.packageName;
            case APP_PART: return "part " + node.type + ' ' + node.parent.packageName;
            case SPACE: return node.type == FileType.HIDDEN ? HIDDEN : null;
            case FOLDER: return sizeOf(node) > 0 ? "folder " + node.path() : null;
            default: return null;
        }
    }

    public void write(Writer out) throws IOException {
        out.write(HEADER + '\n' + time + '\n' + used + '\n');
        for (Map.Entry<String, Long> entry : sizes.entrySet()) {
            // A line break in a folder name would corrupt the file, and is too rare to escape.
            if (entry.getKey().indexOf('\n') < 0) out.write(entry.getValue() + "\t" + entry.getKey() + '\n');
        }
    }

    public static Snapshot read(BufferedReader in) throws IOException {
        if (!HEADER.equals(in.readLine())) throw new IOException("Not a snapshot");
        try {
            Snapshot snapshot = new Snapshot(Long.parseLong(in.readLine()), Long.parseLong(in.readLine()));
            for (String line = in.readLine(); line != null; line = in.readLine()) {
                int tab = line.indexOf('\t');
                snapshot.sizes.put(line.substring(tab + 1), Long.parseLong(line.substring(0, tab)));
            }
            return snapshot;
        } catch (NumberFormatException | IndexOutOfBoundsException e) {
            throw new IOException("Damaged snapshot", e);
        }
    }
}
