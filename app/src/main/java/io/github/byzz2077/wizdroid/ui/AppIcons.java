package io.github.byzz2077.wizdroid.ui;

import android.content.Context;
import android.content.pm.PackageManager;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.drawable.Drawable;
import android.os.Handler;
import android.os.Looper;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** Small pictures of app icons for the map, loaded in the background. Main thread only. */
final class AppIcons {
    private static final ExecutorService POOL = Executors.newFixedThreadPool(2);

    private final Handler main = new Handler(Looper.getMainLooper());
    private final PackageManager packages;
    private final int side;
    private final Runnable onLoaded;
    private final Map<String, Bitmap> icons = new HashMap<>();
    private final Set<String> requested = new HashSet<>();

    /** @param onLoaded called whenever another icon is there */
    AppIcons(Context context, int side, Runnable onLoaded) {
        this.packages = context.getPackageManager();
        this.side = side;
        this.onLoaded = onLoaded;
    }

    /** Null while the icon is still being loaded, or when the app has none. */
    Bitmap get(String packageName) {
        Bitmap icon = icons.get(packageName);
        if (icon == null && requested.add(packageName)) {
            POOL.execute(() -> {
                Bitmap loaded = load(packageName);
                if (loaded == null) return;
                main.post(() -> {
                    icons.put(packageName, loaded);
                    onLoaded.run();
                });
            });
        }
        return icon;
    }

    private Bitmap load(String packageName) {
        try {
            Drawable icon = packages.getApplicationIcon(packageName);
            Bitmap bitmap = Bitmap.createBitmap(side, side, Bitmap.Config.ARGB_8888);
            icon.setBounds(0, 0, side, side);
            icon.draw(new Canvas(bitmap));
            return bitmap;
        } catch (PackageManager.NameNotFoundException | RuntimeException e) {
            return null;
        }
    }
}
