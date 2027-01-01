package io.github.byzz2077.wizdroid.core;

import java.util.Arrays;

/** One entry of the storage tree: a file, a folder, an app, or a block of space with no contents. */
public final class Node {
    public enum Kind { GROUP, FOLDER, FILE, APP, APP_PART, SPACE }

    private static final Node[] NONE = new Node[0];

    public final String name;
    public final Kind kind;
    public final FileType type;
    /** Set on the folders where a file system tree starts. Everything below derives its path from it. */
    public final String mountPath;
    /** Set on apps only. */
    public final String packageName;

    public Node parent;
    public long size;
    public int fileCount;
    /** Files only: exact length in bytes, while {@link #size} is the space taken on disk. */
    public long length;
    /** Files only: when the contents last changed, in seconds since 1970. */
    public long modified;
    /** Largest first once {@link #finish()} has run. */
    private Node[] children = NONE;
    private int childCount;

    private Node(String name, Kind kind, FileType type, String mountPath, String packageName) {
        this.name = name;
        this.kind = kind;
        this.type = type;
        this.mountPath = mountPath;
        this.packageName = packageName;
    }

    public static Node group(String name) {
        return new Node(name, Kind.GROUP, FileType.OTHER, null, null);
    }

    public static Node folder(String name) {
        return new Node(name, Kind.FOLDER, FileType.OTHER, null, null);
    }

    public static Node mount(String name, String path) {
        return new Node(name, Kind.FOLDER, FileType.OTHER, path, null);
    }

    public static Node file(String name, long size, long length, long modified) {
        Node node = new Node(name, Kind.FILE, FileType.ofFileName(name), null, null);
        node.size = size;
        node.length = length;
        node.modified = modified;
        node.fileCount = 1;
        return node;
    }

    public static Node app(String label, String packageName) {
        return new Node(label, Kind.APP, FileType.APP_DATA, null, packageName);
    }

    public static Node appPart(String name, FileType type, long size) {
        Node node = new Node(name, Kind.APP_PART, type, null, null);
        node.size = size;
        return node;
    }

    public static Node space(String name, FileType type, long size) {
        Node node = new Node(name, Kind.SPACE, type, null, null);
        node.size = size;
        return node;
    }

    public void add(Node child) {
        if (childCount == children.length) {
            children = Arrays.copyOf(children, Math.max(4, childCount * 2));
        }
        children[childCount++] = child;
        child.parent = this;
    }

    public int childCount() {
        return childCount;
    }

    public Node child(int index) {
        return children[index];
    }

    public boolean isContainer() {
        return kind == Kind.GROUP || kind == Kind.FOLDER || kind == Kind.APP;
    }

    /** Adds up sizes and file counts and sorts every level, largest first. */
    public void finish() {
        if (!isContainer()) return;
        long total = 0;
        int files = 0;
        for (int i = 0; i < childCount; i++) {
            children[i].finish();
            total += children[i].size;
            files += children[i].fileCount;
        }
        size = total;
        fileCount = files;
        if (children.length != childCount) children = Arrays.copyOf(children, childCount);
        sortChildren();
    }

    private void sortChildren() {
        Arrays.sort(children, 0, childCount, (a, b) -> Long.compare(b.size, a.size));
    }

    /** Adds a finished node to a finished tree. */
    public void attach(Node child) {
        add(child);
        changeBy(child.size, child.fileCount);
    }

    /** Moves this folder's contents into a new mount that can live anywhere in the tree. */
    public Node toMount(String mountName) {
        Node mount = mount(mountName, path());
        for (int i = 0; i < childCount; i++) mount.add(children[i]);
        mount.finish();
        return mount;
    }

    /** Takes this node out of the tree and subtracts it from every folder above. */
    public void detach() {
        Node above = parent;
        if (above == null) return;
        int index = above.indexOf(this);
        if (index < 0) return;
        System.arraycopy(above.children, index + 1, above.children, index, above.childCount - index - 1);
        above.children[--above.childCount] = null;
        parent = null;
        above.changeBy(-size, -fileCount);
    }

    /** Swaps this node for another one in the same place. */
    public void replaceWith(Node other) {
        Node above = parent;
        int index = above.indexOf(this);
        above.children[index] = other;
        other.parent = above;
        parent = null;
        above.changeBy(other.size - size, other.fileCount - fileCount);
    }

    public void resize(long newSize) {
        long delta = newSize - size;
        size = newSize;
        if (parent != null) parent.changeBy(delta, 0);
    }

    private void changeBy(long bytes, int files) {
        for (Node node = this; node != null; node = node.parent) {
            node.size += bytes;
            node.fileCount += files;
            node.sortChildren();
        }
    }

    private int indexOf(Node child) {
        for (int i = 0; i < childCount; i++) if (children[i] == child) return i;
        return -1;
    }

    public Node find(String childName) {
        for (int i = 0; i < childCount; i++) if (children[i].name.equals(childName)) return children[i];
        return null;
    }

    public boolean isInside(Node ancestor) {
        for (Node node = this; node != null; node = node.parent) if (node == ancestor) return true;
        return false;
    }

    /** The real path of a file or folder, or null for anything that is not one. */
    public String path() {
        if (mountPath != null) return mountPath;
        if (parent == null || (kind != Kind.FILE && kind != Kind.FOLDER)) return null;
        String above = parent.path();
        return above == null ? null : above + '/' + name;
    }

    /** The largest thing inside, down to a file or a block of space. This node when it is empty. */
    public Node largestLeaf() {
        Node node = this;
        while (node.childCount > 0) node = node.children[0];
        return node;
    }

    /** The app this node is or belongs to, or null. */
    public Node owningApp() {
        for (Node node = this; node != null; node = node.parent) if (node.kind == Kind.APP) return node;
        return null;
    }
}
