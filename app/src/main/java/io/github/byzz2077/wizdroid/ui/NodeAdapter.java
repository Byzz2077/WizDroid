package io.github.byzz2077.wizdroid.ui;

import android.content.pm.PackageManager;
import android.content.res.ColorStateList;
import android.graphics.drawable.Drawable;
import android.util.LruCache;
import android.view.View;
import android.view.ViewGroup;
import android.widget.BaseAdapter;
import android.widget.ImageView;
import android.widget.ProgressBar;
import android.widget.TextView;
import io.github.byzz2077.wizdroid.R;
import io.github.byzz2077.wizdroid.core.FileType;
import io.github.byzz2077.wizdroid.core.Node;
import io.github.byzz2077.wizdroid.core.Sizes;
import java.util.ArrayList;
import java.util.List;

/** Rows for files, folders and apps, each with a bar that shows its share. */
final class NodeAdapter extends BaseAdapter {
    private final LruCache<String, Drawable> icons = new LruCache<>(200);
    private final boolean showLocation;
    private List<Node> nodes = new ArrayList<>();
    private long whole = 1;
    private Node selected;

    /** @param showLocation put the folder a file is in on the second line, instead of its contents */
    NodeAdapter(boolean showLocation) {
        this.showLocation = showLocation;
    }

    /** @param whole the size that fills a bar completely */
    void set(List<Node> nodes, long whole) {
        this.nodes = nodes;
        this.whole = Math.max(1, whole);
        notifyDataSetChanged();
    }

    void select(Node node) {
        if (selected == node) return;
        selected = node;
        notifyDataSetChanged();
    }

    @Override
    public int getCount() {
        return nodes.size();
    }

    @Override
    public Node getItem(int position) {
        return nodes.get(position);
    }

    @Override
    public long getItemId(int position) {
        return position;
    }

    @Override
    public View getView(int position, View recycled, ViewGroup parent) {
        View row = recycled != null ? recycled
                : View.inflate(parent.getContext(), R.layout.row_node, null);
        Node node = getItem(position);
        ((TextView) row.findViewById(R.id.name)).setText(node.name);
        ((TextView) row.findViewById(R.id.size)).setText(Sizes.format(node.size));
        TextView detail = row.findViewById(R.id.detail);
        if (showLocation) {
            detail.setText(Descriptions.location(node));
        } else {
            detail.setText(Descriptions.contents(row.getContext(), node, whole));
        }
        ProgressBar bar = row.findViewById(R.id.bar);
        bar.setProgress((int) (1000 * node.size / whole));
        bar.setProgressTintList(ColorStateList.valueOf(barColor(node)));
        bindIcon(row.findViewById(R.id.icon), node);
        row.setActivated(node == selected);
        return row;
    }

    private static int barColor(Node node) {
        return node.isContainer() ? 0xFFF2B431 : node.type == FileType.FREE ? 0xFF4A5160 : node.type.color;
    }

    /** Shows the launcher icon of an app, or a symbol in the colour the node has on the map. */
    void bindIcon(ImageView view, Node node) {
        if (node.packageName != null) {
            Drawable icon = icons.get(node.packageName);
            if (icon == null) {
                PackageManager packages = view.getContext().getPackageManager();
                try {
                    icon = packages.getApplicationIcon(node.packageName);
                } catch (PackageManager.NameNotFoundException e) {
                    icon = packages.getDefaultActivityIcon();
                }
                icons.put(node.packageName, icon);
            }
            view.setImageTintList(null);
            view.setImageDrawable(icon);
            return;
        }
        view.setImageResource(node.isContainer() ? R.drawable.ic_folder
                : node.kind == Node.Kind.FILE ? R.drawable.ic_file : R.drawable.ic_block);
        view.setImageTintList(ColorStateList.valueOf(barColor(node)));
    }
}
