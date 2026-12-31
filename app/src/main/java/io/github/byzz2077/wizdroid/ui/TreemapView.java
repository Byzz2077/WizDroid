package io.github.byzz2077.wizdroid.ui;

import android.animation.Animator;
import android.animation.AnimatorListenerAdapter;
import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.text.TextPaint;
import android.text.TextUtils;
import android.util.AttributeSet;
import android.view.GestureDetector;
import android.view.MotionEvent;
import android.view.ScaleGestureDetector;
import android.view.View;
import android.view.animation.DecelerateInterpolator;
import io.github.byzz2077.wizdroid.core.Node;
import io.github.byzz2077.wizdroid.core.Sizes;
import io.github.byzz2077.wizdroid.core.Treemap;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** Shows a folder as a treemap. Tap to select, double-tap to open a folder, pinch to zoom. */
public final class TreemapView extends View {
    public interface Listener {
        void onSelect(Node node);

        void onOpen(Node folder);
    }

    private static final double MAX_ZOOM = 60;
    private static final Treemap.Viewport WHOLE = new Treemap.Viewport(0, 0, 1);

    /** A painted map, with the names that go on top of it. */
    private static final class Frame {
        final Treemap map;
        final Treemap.Viewport view;
        final Bitmap bitmap;
        final List<Label> labels = new ArrayList<>();

        Frame(Treemap map, Treemap.Viewport view, Bitmap bitmap) {
            this.map = map;
            this.view = view;
            this.bitmap = bitmap;
        }
    }

    private static final class Label {
        final Treemap.Block block;
        final String title;
        final String detail;

        Label(Treemap.Block block, String title, String detail) {
            this.block = block;
            this.title = title;
            this.detail = detail;
        }
    }

    private final float dp = getResources().getDisplayMetrics().density;
    private final Treemap.Style style = new Treemap.Style();
    private final TextPaint text = new TextPaint(Paint.ANTI_ALIAS_FLAG);
    private final Paint image = new Paint(Paint.FILTER_BITMAP_FLAG);
    private final Paint outline = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF rect = new RectF();
    private final GestureDetector taps;
    private final ScaleGestureDetector pinch;

    private Listener listener;
    private Object treeLock = this;
    private Node root;
    private Node selected;
    private Treemap map;
    private Treemap.Viewport view = WHOLE;
    private Frame frame;

    private ExecutorService painter;
    private Treemap.Viewport requested;
    private boolean painting;
    private int[] pixels;

    private Frame previous;
    private Treemap.Block transition;
    private boolean opening;
    private float progress;
    private ValueAnimator animator;

    public TreemapView(Context context, AttributeSet attributes) {
        super(context, attributes);
        style.header = 17 * dp;
        style.border = 1.5 * dp;
        style.minHeaderWidth = 58 * dp;
        style.minHeaderHeight = 44 * dp;
        text.setColor(0xFFFFFFFF);
        text.setTextSize(11.5f * getResources().getDisplayMetrics().scaledDensity);
        text.setShadowLayer(2 * dp, 0, dp / 2, 0xCC000000);
        outline.setStyle(Paint.Style.STROKE);

        taps = new GestureDetector(context, new GestureDetector.SimpleOnGestureListener() {
            @Override
            public boolean onDown(MotionEvent event) {
                return true;
            }

            @Override
            public boolean onSingleTapUp(MotionEvent event) {
                List<Treemap.Block> trail = trailAt(event);
                if (!trail.isEmpty()) {
                    performClick();
                    if (listener != null) listener.onSelect(trail.get(trail.size() - 1).node);
                }
                return true;
            }

            @Override
            public boolean onDoubleTap(MotionEvent event) {
                Node folder = folderAt(trailAt(event));
                if (folder != null && listener != null) listener.onOpen(folder);
                return true;
            }

            @Override
            public boolean onScroll(MotionEvent down, MotionEvent move, float dx, float dy) {
                if (view.zoom <= 1) return false;
                moveTo(view.left + dx / view.zoom, view.top + dy / view.zoom, view.zoom);
                return true;
            }
        });
        pinch = new ScaleGestureDetector(context, new ScaleGestureDetector.SimpleOnScaleGestureListener() {
            @Override
            public boolean onScale(ScaleGestureDetector detector) {
                double zoom = Math.max(1, Math.min(MAX_ZOOM, view.zoom * detector.getScaleFactor()));
                double x = view.left + detector.getFocusX() / view.zoom;
                double y = view.top + detector.getFocusY() / view.zoom;
                moveTo(x - detector.getFocusX() / zoom, y - detector.getFocusY() / zoom, zoom);
                return true;
            }
        });
        // Otherwise a double-tap that turns into a drag would zoom instead of opening the folder.
        pinch.setQuickScaleEnabled(false);
    }

    public void setListener(Listener listener) {
        this.listener = listener;
    }

    /** Shows a folder. The tree is only read while holding the lock. */
    public void show(Node folder, Object lock) {
        treeLock = lock;
        boolean moved = root != null && folder != root;
        root = folder;
        endTransition();
        if (moved && frame != null) previous = frame;
        rebuild();
    }

    /** Redraws after the tree has changed, without moving the view. */
    public void refresh() {
        if (map == null) return;
        endTransition();
        map = new Treemap(root, map.width, map.height, style);
        requestFrame();
    }

    public void select(Node node) {
        selected = node;
        invalidate();
    }

    private void rebuild() {
        view = WHOLE;
        map = null;
        if (root == null || getWidth() == 0 || getHeight() == 0) return;
        map = new Treemap(root, getWidth(), getHeight(), style);
        requestFrame();
    }

    @Override
    protected void onSizeChanged(int width, int height, int oldWidth, int oldHeight) {
        previous = null;
        pixels = null;
        rebuild();
    }

    @Override
    protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        painter = Executors.newSingleThreadExecutor();
        painting = false;
        if (requested != null) requestFrame();
    }

    @Override
    protected void onDetachedFromWindow() {
        super.onDetachedFromWindow();
        endTransition();
        painter.shutdown();
        painter = null;
    }

    private void moveTo(double left, double top, double zoom) {
        if (map == null) return;
        endTransition();
        left = Math.max(0, Math.min(map.width - map.width / zoom, left));
        top = Math.max(0, Math.min(map.height - map.height / zoom, top));
        view = new Treemap.Viewport(left, top, zoom);
        requestFrame();
        invalidate();
    }

    /** Paints on a background thread. While one frame is being painted only the latest request is kept. */
    private void requestFrame() {
        requested = view;
        if (painting || painter == null || map == null) return;
        painting = true;
        requested = null;
        Treemap target = map;
        Treemap.Viewport viewport = view;
        Object lock = treeLock;
        painter.execute(() -> {
            Frame done = paint(target, viewport, lock);
            post(() -> {
                painting = false;
                if (requested != null) requestFrame();
                if (target == map) present(done);
            });
        });
    }

    private Frame paint(Treemap target, Treemap.Viewport viewport, Object lock) {
        Treemap.Scene scene;
        Frame result;
        int[] buffer = pixels;
        if (buffer == null || buffer.length != target.width * target.height) {
            buffer = new int[target.width * target.height];
            pixels = buffer;
        }
        synchronized (lock) {
            scene = target.scene(viewport);
            Bitmap bitmap = Bitmap.createBitmap(target.width, target.height, Bitmap.Config.ARGB_8888);
            result = new Frame(target, viewport, bitmap);
            for (Treemap.Block block : scene.folders) addStrip(result, block);
            for (Treemap.Block block : scene.apps) addName(result, block);
            for (Treemap.Block block : scene.blocks) {
                if (block.node.kind == Node.Kind.FILE || block.node.kind == Node.Kind.SPACE) addName(result, block);
            }
        }
        target.paint(scene, buffer);
        result.bitmap.setPixels(buffer, 0, target.width, 0, 0, target.width, target.height);
        return result;
    }

    private void addStrip(Frame target, Treemap.Block block) {
        double width = (block.right - block.left) * target.view.zoom - 8 * dp;
        String size = Sizes.format(block.node.size);
        String name = fit(block.node.name, width - text.measureText(size) - 8 * dp);
        if (name.length() < Math.min(4, block.node.name.length())) {
            name = fit(block.node.name, width);
            size = null;
        }
        if (!name.isEmpty()) target.labels.add(new Label(block, name, size));
    }

    private void addName(Frame target, Treemap.Block block) {
        double width = (block.right - block.left) * target.view.zoom - 6 * dp;
        double height = (block.bottom - block.top) * target.view.zoom;
        if (width < 34 * dp || height < 17 * dp) return;
        String name = fit(block.node.name, width);
        String size = Sizes.format(block.node.size);
        boolean room = height >= 34 * dp && text.measureText(size) <= width;
        if (!name.isEmpty()) target.labels.add(new Label(block, name, room ? size : null));
    }

    private String fit(String value, double width) {
        return width <= 0 ? "" : TextUtils.ellipsize(value, text, (float) width, TextUtils.TruncateAt.END).toString();
    }

    private void present(Frame done) {
        Frame old = previous;
        previous = null;
        frame = done;
        if (old != null && old.map.root != done.map.root && old.map.width == done.map.width
                && old.map.height == done.map.height) {
            startTransition(old, done);
        }
        invalidate();
    }

    /** Opening a folder grows its block to full size; going up shrinks it back into place. */
    private void startTransition(Frame old, Frame next) {
        opening = next.map.root.isInside(old.map.root);
        if (!opening && !old.map.root.isInside(next.map.root)) return;
        transition = opening ? old.map.locate(next.map.root) : next.map.locate(old.map.root);
        if (transition == null) return;
        previous = old;
        progress = 0;
        animator = ValueAnimator.ofFloat(0, 1);
        animator.setDuration(220);
        animator.setInterpolator(new DecelerateInterpolator());
        animator.addUpdateListener(animation -> {
            progress = (float) animation.getAnimatedValue();
            invalidate();
        });
        animator.addListener(new AnimatorListenerAdapter() {
            @Override
            public void onAnimationEnd(Animator animation) {
                if (animator != animation) return;
                animator = null;
                previous = null;
                invalidate();
            }
        });
        animator.start();
    }

    private void endTransition() {
        if (animator != null) animator.end();
    }

    @Override
    protected void onDraw(Canvas canvas) {
        canvas.drawColor(style.background);
        if (frame == null) return;
        if (animator != null) {
            drawTransition(canvas);
            return;
        }
        double scale = view.zoom / frame.view.zoom;
        float left = (float) ((frame.view.left - view.left) * view.zoom);
        float top = (float) ((frame.view.top - view.top) * view.zoom);
        rect.set(left, top, (float) (left + frame.map.width * scale), (float) (top + frame.map.height * scale));
        image.setAlpha(255);
        canvas.drawBitmap(frame.bitmap, null, rect, image);
        for (Label label : frame.labels) drawLabel(canvas, label);
        drawSelection(canvas);
    }

    private void drawTransition(Canvas canvas) {
        float width = frame.map.width;
        float height = frame.map.height;
        float t = opening ? progress : 1 - progress;
        double left = lerp(transition.left, 0, t);
        double top = lerp(transition.top, 0, t);
        double right = lerp(transition.right, width, t);
        double bottom = lerp(transition.bottom, height, t);
        double scaleX = (right - left) / (transition.right - transition.left);
        double scaleY = (bottom - top) / (transition.bottom - transition.top);

        Bitmap outside = opening ? previous.bitmap : frame.bitmap;
        Bitmap inside = opening ? frame.bitmap : previous.bitmap;
        rect.set((float) (left - transition.left * scaleX), (float) (top - transition.top * scaleY),
                (float) (left + (width - transition.left) * scaleX),
                (float) (top + (height - transition.top) * scaleY));
        image.setAlpha(255);
        canvas.drawBitmap(outside, null, rect, image);
        rect.set((float) left, (float) top, (float) right, (float) bottom);
        image.setAlpha((int) (255 * t));
        canvas.drawBitmap(inside, null, rect, image);
    }

    private static double lerp(double from, double to, float t) {
        return from + (to - from) * t;
    }

    private void drawLabel(Canvas canvas, Label label) {
        Treemap.Block block = label.block;
        float left = (float) ((block.left - view.left) * view.zoom);
        float top = (float) ((block.top - view.top) * view.zoom);
        float right = (float) ((block.right - view.left) * view.zoom);
        float bottom = (float) ((block.bottom - view.top) * view.zoom);
        if (right < 0 || bottom < 0 || left > getWidth() || top > getHeight()) return;
        // Names stay readable while their folder is partly off screen.
        float x = Math.max(left, 0) + (block.named ? 4 : 3) * dp;
        float lineHeight = text.getTextSize() * 1.25f;
        float ascent = text.getTextSize() * 0.95f;
        canvas.save();
        canvas.clipRect(left, top, right, bottom);
        if (block.named) {
            float strip = (float) (style.header * view.zoom);
            float y = top + (strip - text.getTextSize()) / 2 + text.getTextSize() * 0.86f;
            canvas.drawText(label.title, x, y, text);
            if (label.detail != null) {
                text.setAlpha(170);
                canvas.drawText(label.detail, x + text.measureText(label.title) + 7 * dp, y, text);
                text.setAlpha(255);
            }
        } else {
            canvas.drawText(label.title, x, top + 2 * dp + ascent, text);
            if (label.detail != null) canvas.drawText(label.detail, x, top + 2 * dp + ascent + lineHeight, text);
        }
        canvas.restore();
    }

    private void drawSelection(Canvas canvas) {
        if (selected == null || selected == root || map == null || !selected.isInside(root)) return;
        Treemap.Block block = map.locate(selected);
        if (block == null) return;
        rect.set((float) ((block.left - view.left) * view.zoom), (float) ((block.top - view.top) * view.zoom),
                (float) ((block.right - view.left) * view.zoom), (float) ((block.bottom - view.top) * view.zoom));
        // A block of a few pixels still gets a marker that can be seen.
        float padX = Math.max(0, 9 * dp - rect.width()) / 2;
        float padY = Math.max(0, 9 * dp - rect.height()) / 2;
        rect.inset(-padX, -padY);
        outline.setColor(0xFF000000);
        outline.setStrokeWidth(4 * dp);
        canvas.drawRect(rect, outline);
        outline.setColor(0xFFFFFFFF);
        outline.setStrokeWidth(2 * dp);
        canvas.drawRect(rect, outline);
    }

    private List<Treemap.Block> trailAt(MotionEvent event) {
        if (map == null || map.root != root) return new ArrayList<>();
        return map.hit(view.left + event.getX() / view.zoom, view.top + event.getY() / view.zoom);
    }

    /** The innermost folder with a name on it, or else the outermost one. */
    private static Node folderAt(List<Treemap.Block> trail) {
        for (int i = trail.size() - 1; i >= 0; i--) if (trail.get(i).named) return trail.get(i).node;
        return !trail.isEmpty() && trail.get(0).node.childCount() > 0 ? trail.get(0).node : null;
    }

    @Override
    public boolean onTouchEvent(MotionEvent event) {
        pinch.onTouchEvent(event);
        if (!pinch.isInProgress()) taps.onTouchEvent(event);
        return true;
    }

    @Override
    public boolean performClick() {
        return super.performClick();
    }
}
