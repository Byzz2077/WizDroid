package io.github.byzz2077.wizdroid.ui;

import android.content.Context;
import android.content.pm.PackageManager;
import android.content.res.ColorStateList;
import android.graphics.drawable.Drawable;
import android.util.LruCache;
import android.view.View;
import android.widget.ImageView;
import io.github.byzz2077.wizdroid.R;
import io.github.byzz2077.wizdroid.core.FileType;
import io.github.byzz2077.wizdroid.core.Node;

/** The rounded square in front of a name: an app icon, a preview, or a symbol in the colour of the map. */
final class NodeIcon extends ImageView {
    private static final LruCache<String, Drawable> APP_ICONS = new LruCache<>(200);
    private static final int[] SYMBOLS = {R.drawable.ic_video, R.drawable.ic_image, R.drawable.ic_music,
        R.drawable.ic_document, R.drawable.ic_archive, R.drawable.ic_box, R.drawable.ic_document,
        R.drawable.ic_chip, R.drawable.ic_lock, R.drawable.ic_bolt, R.drawable.ic_chip, R.drawable.ic_lock,
        R.drawable.ic_box};

    NodeIcon(Context context) {
        super(context);
        setClipToOutline(true);
        setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
    }

    static int symbol(FileType type) {
        return SYMBOLS[type.ordinal()];
    }

    static int color(FileType type) {
        return type == FileType.FREE ? Ui.NEUTRAL : type.color;
    }

    void show(Node node) {
        if (node.packageName != null) {
            setTag(null);
            setBackground(null);
            setPadding(0, 0, 0, 0);
            setImageTintList(null);
            setScaleType(ScaleType.FIT_CENTER);
            setImageDrawable(appIcon(node.packageName));
            return;
        }
        if (node.isContainer()) show(R.drawable.ic_folder, Ui.CONTROL);
        else show(symbol(node.type), color(node.type));
        if (Thumbnails.has(node)) {
            Thumbnails.load(this, node, bitmap -> {
                setPadding(0, 0, 0, 0);
                setImageTintList(null);
                setScaleType(ScaleType.CENTER_CROP);
                setImageBitmap(bitmap);
            });
        }
    }

    void show(int symbol, int color) {
        setTag(null);
        int padding = Ui.dp(getContext(), 11);
        setPadding(padding, padding, padding, padding);
        setScaleType(ScaleType.FIT_CENTER);
        setImageResource(symbol);
        setImageTintList(ColorStateList.valueOf(0xFFFFFFFF));
        setBackground(Ui.round(color, Ui.dp(getContext(), 15)));
    }

    private Drawable appIcon(String packageName) {
        Drawable icon = APP_ICONS.get(packageName);
        if (icon == null) {
            PackageManager packages = getContext().getPackageManager();
            try {
                icon = packages.getApplicationIcon(packageName);
            } catch (PackageManager.NameNotFoundException e) {
                icon = packages.getDefaultActivityIcon();
            }
            APP_ICONS.put(packageName, icon);
        }
        return icon;
    }
}
