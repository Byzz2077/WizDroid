package io.github.byzz2077.wizdroid.ui;

import android.content.Context;
import android.text.format.DateUtils;
import io.github.byzz2077.wizdroid.R;
import io.github.byzz2077.wizdroid.core.FileType;
import io.github.byzz2077.wizdroid.core.Node;
import io.github.byzz2077.wizdroid.core.Sizes;

/** Words for things that are shown in more than one place. */
final class Text {
    private Text() {}

    static String type(Context context, FileType type) {
        return context.getResources().getStringArray(R.array.type_names)[type.ordinal()];
    }

    static String files(Context context, int count) {
        return context.getResources().getQuantityString(R.plurals.files, count, count);
    }

    /** The names of the folders around a node. */
    static String location(Context context, Node node) {
        StringBuilder names = new StringBuilder();
        for (Node above = node.parent; above != null && above.parent != null; above = above.parent) {
            // Everything that is a file is in here, so it says nothing.
            if (above.mountPath != null && above.parent.parent == null) continue;
            names.insert(0, names.length() == 0 ? above.name : above.name + " / ");
        }
        return names.length() == 0 ? context.getString(R.string.top_folder) : names.toString();
    }

    static String age(Node file) {
        return DateUtils.getRelativeTimeSpanString(file.modified * 1000, System.currentTimeMillis(),
                DateUtils.DAY_IN_MILLIS, DateUtils.FORMAT_ABBREV_MONTH).toString();
    }

    static String fileDetail(Context context, Node file) {
        return context.getString(R.string.two_facts, location(context, file), age(file));
    }

    /** Share of the phone, and how many files are inside. */
    static String shareAndCount(Context context, Node node, long whole) {
        String share = context.getString(R.string.of_the_phone, Sizes.percent(node.size, whole));
        return node.fileCount == 0 || !node.isContainer() ? share
                : context.getString(R.string.two_facts, share, files(context, node.fileCount));
    }

    /** What a block without contents stands for, or null. */
    static String about(Context context, Node node) {
        if (node.type == FileType.HIDDEN) return context.getString(R.string.about_hidden);
        if (node.type == FileType.SYSTEM) return context.getString(R.string.about_system);
        return null;
    }
}
