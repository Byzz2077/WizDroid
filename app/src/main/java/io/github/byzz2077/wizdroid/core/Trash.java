package io.github.byzz2077.wizdroid.core;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** Recognises files that were deleted but still take up space. */
public final class Trash {
    private Trash() {}

    /** Android's own trash renames files. Samsung and many file managers move them to a hidden folder. */
    static boolean isTrash(Node node) {
        String name = node.name.toLowerCase(Locale.ROOT);
        if (node.kind == Node.Kind.FILE) return name.startsWith(".trashed-");
        return node.kind == Node.Kind.FOLDER
                && (name.startsWith(".trash") || name.equals(".recycle") || name.equals(".recyclebin"));
    }

    public static List<Node> files(Node root) {
        List<Node> found = new ArrayList<>();
        collect(root, false, found);
        found.sort((a, b) -> Long.compare(b.size, a.size));
        return found;
    }

    private static void collect(Node node, boolean inside, List<Node> found) {
        for (int i = 0; i < node.childCount(); i++) {
            Node child = node.child(i);
            boolean trash = inside || isTrash(child);
            if (child.kind == Node.Kind.FILE) {
                if (trash) found.add(child);
            } else if (child.isContainer()) {
                collect(child, trash, found);
            }
        }
    }
}
