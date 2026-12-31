package io.github.byzz2077.wizdroid.ui;

import android.content.Context;
import io.github.byzz2077.wizdroid.R;
import io.github.byzz2077.wizdroid.core.FileType;
import io.github.byzz2077.wizdroid.core.Node;
import io.github.byzz2077.wizdroid.core.Sizes;

/** The second line shown under a name. */
final class Descriptions {
    private Descriptions() {}

    /** Share of the whole, and what is inside. */
    static String contents(Context context, Node node, long whole) {
        String share = Sizes.percent(node.size, whole);
        int count = node.isContainer() && node.fileCount == 0 ? node.childCount() : node.fileCount;
        if (!node.isContainer() || node.kind == Node.Kind.APP || count == 0) return share;
        int plural = node.fileCount == 0 ? R.plurals.items : R.plurals.files;
        return context.getString(R.string.two_facts, share,
                context.getResources().getQuantityString(plural, count, count));
    }

    /** Where a node is, as the names above it. */
    static String location(Node node) {
        StringBuilder names = new StringBuilder();
        for (Node above = node.parent; above != null && above.parent != null; above = above.parent) {
            names.insert(0, names.length() == 0 ? above.name : above.name + " / ");
        }
        return names.toString();
    }

    /** What to say about a selected node: its location, or what a block of space means. */
    static String about(Context context, Node node) {
        if (node.type == FileType.HIDDEN) return context.getString(R.string.about_hidden);
        if (node.type == FileType.SYSTEM) return context.getString(R.string.about_system);
        if (node.type == FileType.APP_DATA && node.kind == Node.Kind.APP_PART) {
            return context.getString(R.string.about_app_data);
        }
        if (node.type == FileType.APP_CACHE) return context.getString(R.string.about_app_cache);
        String location = location(node);
        return location.isEmpty() ? context.getString(R.string.phone) : location;
    }
}
