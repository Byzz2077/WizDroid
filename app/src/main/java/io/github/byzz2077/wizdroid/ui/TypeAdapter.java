package io.github.byzz2077.wizdroid.ui;

import android.content.Context;
import android.content.res.ColorStateList;
import android.view.View;
import android.view.ViewGroup;
import android.widget.BaseAdapter;
import android.widget.ImageView;
import android.widget.ProgressBar;
import android.widget.TextView;
import io.github.byzz2077.wizdroid.R;
import io.github.byzz2077.wizdroid.core.FileType;
import io.github.byzz2077.wizdroid.core.Sizes;
import io.github.byzz2077.wizdroid.core.StorageTree;
import java.util.ArrayList;
import java.util.List;

/** What the colours on the map mean, and how much space each kind of data takes. */
final class TypeAdapter extends BaseAdapter {
    private final List<FileType> types = new ArrayList<>();
    private long[] sizes = new long[FileType.values().length];
    private long whole = 1;

    void set(StorageTree tree) {
        sizes = tree.sizeByType();
        whole = Math.max(1, tree.root.size);
        types.clear();
        for (FileType type : FileType.values()) if (sizes[type.ordinal()] > 0) types.add(type);
        types.sort((a, b) -> Long.compare(sizes[b.ordinal()], sizes[a.ordinal()]));
        notifyDataSetChanged();
    }

    static String name(Context context, FileType type) {
        return context.getResources().getStringArray(R.array.type_names)[type.ordinal()];
    }

    /** True for the kinds that are made up of files that can be listed. */
    static boolean hasFiles(FileType type) {
        return type.ordinal() <= FileType.OTHER.ordinal();
    }

    @Override
    public int getCount() {
        return types.size();
    }

    @Override
    public FileType getItem(int position) {
        return types.get(position);
    }

    @Override
    public long getItemId(int position) {
        return position;
    }

    @Override
    public boolean areAllItemsEnabled() {
        return false;
    }

    @Override
    public boolean isEnabled(int position) {
        return hasFiles(getItem(position));
    }

    @Override
    public View getView(int position, View recycled, ViewGroup parent) {
        View row = recycled != null ? recycled
                : View.inflate(parent.getContext(), R.layout.row_node, null);
        FileType type = getItem(position);
        long size = sizes[type.ordinal()];
        ((TextView) row.findViewById(R.id.name)).setText(name(row.getContext(), type));
        ((TextView) row.findViewById(R.id.size)).setText(Sizes.format(size));
        ((TextView) row.findViewById(R.id.detail)).setText(Sizes.percent(size, whole));
        int color = type == FileType.FREE ? 0xFF4A5160 : type.color;
        ProgressBar bar = row.findViewById(R.id.bar);
        bar.setProgress((int) (1000 * size / whole));
        bar.setProgressTintList(ColorStateList.valueOf(color));
        ImageView icon = row.findViewById(R.id.icon);
        icon.setImageResource(R.drawable.ic_block);
        icon.setImageTintList(ColorStateList.valueOf(color));
        return row;
    }
}
