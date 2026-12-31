package io.github.byzz2077.wizdroid.core;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.PriorityQueue;

/**
 * Everything on the phone as one tree whose size is the capacity of the phone.
 *
 * <p>Android lets an app read shared files and ask for the size of other apps, and nothing else.
 * What remains is not dropped: it is shown as "Android system" (partitions outside the data
 * partition) and "Hidden data" (used space on the data partition that nothing accounts for).
 */
public final class StorageTree {
    /** Capacity figures, in bytes. */
    public static final class Capacity {
        public final long device;
        public final long dataPartition;
        public final long free;

        public Capacity(long device, long dataPartition, long free) {
            this.device = Math.max(asSold(device), dataPartition);
            this.dataPartition = dataPartition;
            this.free = free;
        }

        /**
         * Android rounds the capacity up to a power of two. Some versions round in binary units and
         * report 256 GiB (275 GB) for a phone that has 256 GB.
         */
        private static long asSold(long bytes) {
            long gibibytes = bytes >> 30;
            boolean rounded = gibibytes << 30 == bytes && Long.bitCount(gibibytes) == 1;
            return rounded ? gibibytes * 1_000_000_000L : bytes;
        }
    }

    /** Names shown to the user. */
    public static final class Labels {
        public String phone = "Phone";
        public String apps = "Apps";
        public String systemApps = "System apps";
        public String system = "Android system";
        public String hidden = "Hidden data";
        public String free = "Free space";
    }

    public final Node root;
    public final Node files;
    public final Node hidden;
    public final Node free;
    public final Capacity capacity;

    private StorageTree(Node root, Node files, Node hidden, Node free, Capacity capacity) {
        this.root = root;
        this.files = files;
        this.hidden = hidden;
        this.free = free;
        this.capacity = capacity;
    }

    /** Every node passed in must be finished already. */
    public static StorageTree assemble(
            Labels labels, Capacity capacity, Node files, List<Node> apps, List<Node> systemApps) {
        Node root = Node.group(labels.phone);
        root.add(files);
        long known = files.size;
        known += addGroup(root, labels.apps, apps);
        known += addGroup(root, labels.systemApps, systemApps);

        long system = capacity.device - capacity.dataPartition;
        if (system > 0) root.add(Node.space(labels.system, FileType.SYSTEM, system));

        long unexplained = Math.max(0, capacity.dataPartition - capacity.free - known);
        Node hidden = Node.space(labels.hidden, FileType.HIDDEN, unexplained);
        root.add(hidden);
        Node free = Node.space(labels.free, FileType.FREE, capacity.free);
        root.add(free);
        root.finish();
        return new StorageTree(root, files, hidden, free, capacity);
    }

    private static long addGroup(Node root, String name, List<Node> members) {
        if (members.isEmpty()) return 0;
        Node group = Node.group(name);
        for (Node member : members) group.add(member);
        group.finish();
        root.add(group);
        return group.size;
    }

    /** Takes a deleted file, folder or app out of the tree and turns its size into free space. */
    public void removed(Node node) {
        long bytes = node.size;
        node.detach();
        free.resize(free.size + bytes);
    }

    /** Free space can be left out, so that the map shows used space only. */
    public void showFree(boolean show) {
        if (show && free.parent == null) root.attach(free);
        if (!show) free.detach();
    }

    /** True when measuring an app again gave the same result. Its media files are not measured again. */
    public static boolean isUnchanged(Node app, Node measuredAgain) {
        long media = 0;
        for (int i = 0; i < app.childCount(); i++) {
            if (app.child(i).mountPath != null) media += app.child(i).size;
        }
        return app.size - media == measuredAgain.size;
    }

    /** Swaps an app for a freshly measured version of itself, which takes over its media files. */
    public void replaced(Node oldApp, Node newApp) {
        for (int i = 0; i < oldApp.childCount(); i++) {
            Node child = oldApp.child(i);
            if (child.mountPath != null) newApp.attach(child.toMount(child.name));
        }
        long freed = oldApp.size - newApp.size;
        oldApp.replaceWith(newApp);
        free.resize(Math.max(0, free.size + freed));
    }

    /** False for the folders Android itself relies on, and for anything that is not a real file. */
    public boolean isDeletable(Node node) {
        if (node.kind != Node.Kind.FILE && node.kind != Node.Kind.FOLDER) return false;
        if (node == files || node.path() == null) return false;
        if (node.parent == files && node.name.equals("Android")) return false;
        return !(node.parent != null && node.parent.parent == files
                && node.parent.name.equals("Android") && node.kind == Node.Kind.FOLDER);
    }

    /** The largest files on the phone, largest first, optionally narrowed by type and name. */
    public List<Node> largestFiles(int limit, FileType type, String nameContains) {
        String needle = nameContains == null ? "" : nameContains.trim().toLowerCase(Locale.ROOT);
        PriorityQueue<Node> best = new PriorityQueue<>((a, b) -> Long.compare(a.size, b.size));
        collect(root, limit, type, needle, best);
        List<Node> result = new ArrayList<>(best);
        result.sort((a, b) -> Long.compare(b.size, a.size));
        return result;
    }

    private static void collect(
            Node node, int limit, FileType type, String needle, PriorityQueue<Node> best) {
        for (int i = 0; i < node.childCount(); i++) {
            Node child = node.child(i);
            // Children are sorted, so nothing after this one can make the list either.
            if (best.size() == limit && child.size <= best.peek().size) return;
            if (child.isContainer()) {
                collect(child, limit, type, needle, best);
            } else if (child.kind == Node.Kind.FILE
                    && (type == null || child.type == type)
                    && (needle.isEmpty() || child.name.toLowerCase(Locale.ROOT).contains(needle))) {
                best.add(child);
                if (best.size() > limit) best.poll();
            }
        }
    }

    /** Space used by each type, indexed by {@link FileType#ordinal()}. */
    public long[] sizeByType() {
        long[] sizes = new long[FileType.values().length];
        addByType(root, sizes);
        return sizes;
    }

    private static void addByType(Node node, long[] sizes) {
        if (!node.isContainer()) {
            sizes[node.type.ordinal()] += node.size;
            return;
        }
        for (int i = 0; i < node.childCount(); i++) addByType(node.child(i), sizes);
    }
}
