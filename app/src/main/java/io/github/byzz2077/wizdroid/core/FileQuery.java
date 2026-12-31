package io.github.byzz2077.wizdroid.core;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.EnumSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/** Conditions a file has to meet, and the order to list the matches in. */
public final class FileQuery {
    public enum Order { LARGEST, OLDEST, NEWEST }

    /** No types means all of them. */
    public final Set<FileType> types = EnumSet.noneOf(FileType.class);
    public long minSize;
    /** In seconds since 1970, or 0 for any age. */
    public long modifiedBefore;
    public String name = "";
    public Order order = Order.LARGEST;

    public FileQuery copy() {
        FileQuery copy = new FileQuery();
        copy.types.addAll(types);
        copy.minSize = minSize;
        copy.modifiedBefore = modifiedBefore;
        copy.name = name;
        copy.order = order;
        return copy;
    }

    /** Every match below a node, leaving out what is in a trash already. */
    public List<Node> run(Node root) {
        List<Node> found = new ArrayList<>();
        collect(root, name.trim().toLowerCase(Locale.ROOT), found);
        found.sort(comparator());
        return found;
    }

    private Comparator<Node> comparator() {
        switch (order) {
            case OLDEST: return (a, b) -> Long.compare(a.modified, b.modified);
            case NEWEST: return (a, b) -> Long.compare(b.modified, a.modified);
            default: return (a, b) -> Long.compare(b.size, a.size);
        }
    }

    private void collect(Node node, String needle, List<Node> found) {
        for (int i = 0; i < node.childCount(); i++) {
            Node child = node.child(i);
            // Largest first, so nothing after this one can be large enough either.
            if (child.size < minSize) return;
            if (Trash.isTrash(child)) continue;
            if (child.isContainer()) {
                collect(child, needle, found);
            } else if (child.kind == Node.Kind.FILE && matches(child, needle)) {
                found.add(child);
            }
        }
    }

    private boolean matches(Node file, String needle) {
        return (types.isEmpty() || types.contains(file.type))
                && (modifiedBefore == 0 || file.modified < modifiedBefore)
                && (needle.isEmpty() || file.name.toLowerCase(Locale.ROOT).contains(needle));
    }

    public static long totalSize(Collection<Node> nodes) {
        long total = 0;
        for (Node node : nodes) total += node.size;
        return total;
    }
}
