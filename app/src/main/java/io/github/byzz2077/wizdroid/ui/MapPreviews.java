package io.github.byzz2077.wizdroid.ui;

import android.graphics.Bitmap;
import android.graphics.BitmapShader;
import android.graphics.Canvas;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.Shader;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.util.LruCache;
import io.github.byzz2077.wizdroid.core.FileType;
import io.github.byzz2077.wizdroid.core.Node;
import java.io.File;
import java.util.HashSet;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Pictures of images and videos for their blocks on the map. Only what is on screen gets loaded, and a
 * block that is enlarged gets a sharper picture. Main thread only.
 */
final class MapPreviews {
    /** Sides of the two picture sizes, in pixels. */
    private static final int SMALL = 160;
    private static final int LARGE = 640;
    /** Enough for a screen full of small pictures several times over. */
    private static final int CACHE_BYTES = 72 << 20;
    private static final int FADE = 220;
    private static final ExecutorService POOL = Executors.newFixedThreadPool(3);

    private static final class Preview {
        final Bitmap bitmap;
        final BitmapShader shader;
        long firstDrawn;

        Preview(Bitmap bitmap) {
            this.bitmap = bitmap;
            this.shader = new BitmapShader(bitmap, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP);
        }
    }

    private final Handler main = new Handler(Looper.getMainLooper());
    private final Runnable onLoaded;
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
    private final Matrix matrix = new Matrix();
    private final Set<String> pending = new HashSet<>();
    private final Set<String> failed = new HashSet<>();
    /** What the last frame asked for. Read by the loading threads to skip what is off screen by now. */
    private final Set<String> wanted = ConcurrentHashMap.newKeySet();
    private final LruCache<String, Preview> cache = new LruCache<String, Preview>(CACHE_BYTES) {
        @Override
        protected int sizeOf(String key, Preview preview) {
            return preview.bitmap.getByteCount();
        }
    };
    private boolean fading;

    /** @param onLoaded called whenever another picture is there */
    MapPreviews(Runnable onLoaded) {
        this.onLoaded = onLoaded;
    }

    /** To be called before the first {@link #draw} of a frame. */
    void startFrame() {
        wanted.clear();
        fading = false;
    }

    /** True when the frame has to be drawn again because a picture is still fading in. */
    boolean isFading() {
        return fading;
    }

    /** Fills a rounded block with the picture of a file, cropped to its shape. False if it is not there yet. */
    boolean draw(Canvas canvas, Node file, float left, float top, float right, float bottom, float radius) {
        String path = file.path();
        if (path == null) return false;
        float width = right - left;
        float height = bottom - top;
        Preview preview = null;
        if (Math.max(width, height) > SMALL * 1.4f) preview = find(file, path, LARGE);
        if (preview == null) preview = find(file, path, SMALL);
        if (preview == null) return false;

        float scale = Math.max(width / preview.bitmap.getWidth(), height / preview.bitmap.getHeight());
        matrix.setScale(scale, scale);
        matrix.postTranslate(left + (width - preview.bitmap.getWidth() * scale) / 2,
                top + (height - preview.bitmap.getHeight() * scale) / 2);
        preview.shader.setLocalMatrix(matrix);
        long now = SystemClock.uptimeMillis();
        if (preview.firstDrawn == 0) preview.firstDrawn = now;
        float shown = Math.min(1, (now - preview.firstDrawn) / (float) FADE);
        if (shown < 1) fading = true;
        paint.setShader(preview.shader);
        paint.setAlpha(Math.round(255 * shown));
        canvas.drawRoundRect(left, top, right, bottom, radius, radius, paint);
        return true;
    }

    private Preview find(Node file, String path, int side) {
        String key = side + path;
        Preview known = cache.get(key);
        if (known != null || failed.contains(key)) return known;
        wanted.add(key);
        if (pending.add(key)) load(key, path, file.type, side);
        return null;
    }

    private void load(String key, String path, FileType type, int side) {
        POOL.execute(() -> {
            boolean needed = wanted.contains(key);
            Bitmap bitmap = needed ? Thumbnails.create(new File(path), type, side) : null;
            main.post(() -> {
                pending.remove(key);
                if (!needed) {
                    // It may have come back on screen since, or a new frame was just being drawn.
                    if (wanted.contains(key) && pending.add(key)) load(key, path, type, side);
                    return;
                }
                if (bitmap == null) {
                    failed.add(key);
                } else {
                    Preview preview = new Preview(bitmap);
                    // A sharper version of what is there already should not flash.
                    if (side == LARGE && cache.get(SMALL + path) != null) preview.firstDrawn = 1;
                    cache.put(key, preview);
                }
                onLoaded.run();
            });
        });
    }
}
