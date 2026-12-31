package io.github.byzz2077.wizdroid.ui;

import android.graphics.Bitmap;
import android.media.ThumbnailUtils;
import android.os.Handler;
import android.os.Looper;
import android.util.LruCache;
import android.util.Size;
import android.widget.ImageView;
import io.github.byzz2077.wizdroid.core.FileType;
import io.github.byzz2077.wizdroid.core.Node;
import java.io.File;
import java.io.IOException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** Loads small previews of images and videos in the background. */
final class Thumbnails {
    private static final Bitmap NONE = Bitmap.createBitmap(1, 1, Bitmap.Config.ARGB_8888);
    private static final int SIDE = 144;

    private static final LruCache<String, Bitmap> CACHE = new LruCache<String, Bitmap>(16 << 20) {
        @Override
        protected int sizeOf(String path, Bitmap bitmap) {
            return bitmap.getByteCount();
        }
    };
    private static final ExecutorService POOL = Executors.newFixedThreadPool(3);
    private static final Handler MAIN = new Handler(Looper.getMainLooper());

    private Thumbnails() {}

    static boolean has(Node node) {
        return node.kind == Node.Kind.FILE && (node.type == FileType.IMAGE || node.type == FileType.VIDEO);
    }

    /** Runs the action with the preview once it is there, unless the view shows something else by then. */
    static void load(ImageView view, Node file, java.util.function.Consumer<Bitmap> show) {
        String path = file.path();
        view.setTag(path);
        Bitmap known = CACHE.get(path);
        if (known != null) {
            if (known != NONE) show.accept(known);
            return;
        }
        POOL.execute(() -> {
            // Rows that were scrolled past already are not worth the work.
            if (!path.equals(view.getTag())) return;
            Bitmap bitmap = CACHE.get(path);
            if (bitmap == null) {
                Bitmap created = create(new File(path), file.type, SIDE);
                bitmap = created == null ? NONE : created;
                CACHE.put(path, bitmap);
            }
            Bitmap loaded = bitmap;
            MAIN.post(() -> {
                if (loaded != NONE && path.equals(view.getTag())) show.accept(loaded);
            });
        });
    }

    /** Takes a while. Returns null for a file that has no picture, or one that cannot be read. */
    static Bitmap create(File file, FileType type, int side) {
        try {
            Size size = new Size(side, side);
            Bitmap bitmap = type == FileType.VIDEO ? ThumbnailUtils.createVideoThumbnail(file, size, null)
                    : ThumbnailUtils.createImageThumbnail(file, size, null);
            // Android stops at the next size that is easy to decode, which can be a lot larger.
            float scale = (float) side / Math.min(bitmap.getWidth(), bitmap.getHeight());
            return scale > 0.8f ? bitmap : Bitmap.createScaledBitmap(bitmap,
                    Math.max(1, Math.round(bitmap.getWidth() * scale)),
                    Math.max(1, Math.round(bitmap.getHeight() * scale)), true);
        } catch (IOException | RuntimeException | OutOfMemoryError e) {
            return null;
        }
    }
}
