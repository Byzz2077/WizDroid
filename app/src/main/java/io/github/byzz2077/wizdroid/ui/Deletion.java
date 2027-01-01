package io.github.byzz2077.wizdroid.ui;

import android.os.Handler;
import android.os.Looper;
import io.github.byzz2077.wizdroid.R;
import io.github.byzz2077.wizdroid.core.Node;
import io.github.byzz2077.wizdroid.core.Sizes;
import io.github.byzz2077.wizdroid.core.StorageTree;
import java.io.File;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;

/**
 * Deletes files with a few seconds to change one's mind. Until then they are only gone from the screen.
 * Leaving the app makes it final.
 */
final class Deletion {
    private static final int GRACE = 6000;

    private static final class Entry {
        final Node node;
        final Node parent;
        final String path;

        Entry(Node node) {
            this.node = node;
            this.parent = node.parent;
            this.path = node.path();
        }
    }

    private final MainActivity host;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Runnable commit = () -> commit(null);
    private List<Entry> pending = new ArrayList<>();
    private StorageTree tree;

    Deletion(MainActivity host) {
        this.host = host;
    }

    void delete(Collection<Node> nodes) {
        commit(null);
        tree = host.tree();
        List<Entry> entries = new ArrayList<>();
        long freed = 0;
        for (Node node : nodes) {
            if (!tree.isDeletable(node) || isCovered(node, nodes)) continue;
            entries.add(new Entry(node));
            freed += node.size;
        }
        if (entries.isEmpty()) return;
        pending = entries;
        for (Entry entry : entries) host.leave(entry.node);
        synchronized (tree) {
            for (Entry entry : entries) tree.removed(entry.node);
        }
        host.treeChanged();
        host.say(host.getString(R.string.freed, Sizes.format(freed)), GRACE, this::undo);
        handler.postDelayed(commit, GRACE);
    }

    /** True when a folder around the node is deleted as well. */
    private static boolean isCovered(Node node, Collection<Node> nodes) {
        for (Node above = node.parent; above != null; above = above.parent) {
            if (nodes.contains(above)) return true;
        }
        return false;
    }

    private void undo() {
        handler.removeCallbacks(commit);
        List<Entry> entries = pending;
        pending = new ArrayList<>();
        if (tree != host.tree()) return;
        synchronized (tree) {
            for (Entry entry : entries) tree.restored(entry.node, entry.parent);
        }
        host.treeChanged();
    }

    /**
     * Makes the last deletion final.
     *
     * @param then runs on the main thread once the files are gone, or null
     */
    void commit(Runnable then) {
        handler.removeCallbacks(commit);
        List<Entry> entries = pending;
        pending = new ArrayList<>();
        MainActivity.BACKGROUND.execute(() -> {
            boolean complete = true;
            for (Entry entry : entries) complete &= FileActions.delete(new File(entry.path));
            boolean allGone = complete;
            handler.post(() -> {
                if (!allGone) host.deletionFailed();
                if (then != null) then.run();
            });
        });
    }
}
