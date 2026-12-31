package io.github.byzz2077.wizdroid.ui;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.text.TextPaint;
import android.text.TextUtils;
import android.view.GestureDetector;
import android.view.HapticFeedbackConstants;
import android.view.MotionEvent;
import android.view.ScaleGestureDetector;
import android.view.View;
import android.view.animation.PathInterpolator;
import android.widget.OverScroller;
import io.github.byzz2077.wizdroid.core.Node;
import io.github.byzz2077.wizdroid.core.Sizes;
import io.github.byzz2077.wizdroid.core.Treemap;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;

/** Shows a folder as a treemap that can be tapped, pinched and dragged. */
final class TreemapView extends View {
    interface Listener {
        /** The finger went up on a block. */
        void onTouched(Node node);

        /** It was not the start of a double tap. */
        void onSelect(Node node);

        void onOpen(Node folder);

        void onHold(Node node);

        /** The user has started to zoom or drag. */
        void onMoved();
    }

    private static final double MAX_ZOOM = 60;
    private static final int[] FRAMES = {0xFF202025, 0xFF2C2C33, 0xFF383840, 0xFF44444D};

    /** A block that is only there during a transition, with where it goes. */
    private static final class Ghost {
        final Treemap.Cell cell;
        final int color;
        final double[] from;
        final double[] to;

        Ghost(Treemap.Cell cell, int color, double[] from, double[] to) {
            this.cell = cell;
            this.color = color;
            this.from = from;
            this.to = to;
        }
    }

    private final float dp = getResources().getDisplayMetrics().density;
    private final Treemap.Style style = new Treemap.Style();
    private final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint outline = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final TextPaint nameText = new TextPaint(Paint.ANTI_ALIAS_FLAG);
    private final TextPaint sizeText = new TextPaint(Paint.ANTI_ALIAS_FLAG);
    private final GestureDetector taps;
    private final ScaleGestureDetector pinch;
    private final OverScroller scroller;
    private final double[] box = new double[4];

    private Listener listener;
    private Node root;
    private Node selected;
    private Collection<Node> picked = Collections.emptyList();
    private MapColors colors = new MapColors(MapColors.Mode.TYPE, null);
    private MapColors oldColors;
    private Treemap map;
    private Treemap.Layout layout;
    private Treemap.Viewport view = Treemap.Viewport.WHOLE;

    private Map<Node, double[]> starts = Collections.emptyMap();
    private List<Ghost> ghosts = Collections.emptyList();
    private ValueAnimator movement;
    private ValueAnimator recolouring;

    TreemapView(Context context) {
        super(context);
        style.header = 21 * dp;
        style.border = 3 * dp;
        style.minFrameWidth = 60 * dp;
        style.minFrameHeight = 48 * dp;
        style.margin = 4 * dp;
        outline.setStyle(Paint.Style.STROKE);
        android.graphics.Typeface font = Ui.text(context, 12, Ui.INK, Ui.REGULAR).getTypeface();
        float size = 12 * getResources().getDisplayMetrics().scaledDensity;
        nameText.setTypeface(Fonts.of(font, Ui.BOLD));
        nameText.setTextSize(size);
        nameText.setColor(0xFFFFFFFF);
        sizeText.setTypeface(font);
        sizeText.setTextSize(size);
        scroller = new OverScroller(context);

        taps = new GestureDetector(context, new GestureDetector.SimpleOnGestureListener() {
            @Override
            public boolean onDown(MotionEvent event) {
                scroller.forceFinished(true);
                return true;
            }

            @Override
            public boolean onSingleTapUp(MotionEvent event) {
                Node node = nodeAt(event);
                if (node != null) listener.onTouched(node);
                return true;
            }

            @Override
            public boolean onSingleTapConfirmed(MotionEvent event) {
                Node node = nodeAt(event);
                if (node != null) {
                    performClick();
                    listener.onSelect(node);
                }
                return true;
            }

            @Override
            public boolean onDoubleTap(MotionEvent event) {
                Node folder = folderAt(event);
                if (folder != null) listener.onOpen(folder);
                return true;
            }

            @Override
            public void onLongPress(MotionEvent event) {
                Node node = nodeAt(event);
                if (node == null || pinch.isInProgress()) return;
                performHapticFeedback(HapticFeedbackConstants.LONG_PRESS);
                listener.onHold(node);
            }

            @Override
            public boolean onScroll(MotionEvent down, MotionEvent move, float dx, float dy) {
                listener.onMoved();
                if (view.zoom > 1) moveTo(view.left + dx / view.zoom, view.top + dy / view.zoom, view.zoom);
                return true;
            }

            @Override
            public boolean onFling(MotionEvent down, MotionEvent up, float vx, float vy) {
                if (view.zoom <= 1) return false;
                scroller.fling((int) (view.left * view.zoom), (int) (view.top * view.zoom),
                        (int) -vx, (int) -vy, 0, (int) (map.width * (view.zoom - 1)),
                        0, (int) (map.height * (view.zoom - 1)));
                postInvalidateOnAnimation();
                return true;
            }
        });
        pinch = new ScaleGestureDetector(context, new ScaleGestureDetector.SimpleOnScaleGestureListener() {
            @Override
            public boolean onScale(ScaleGestureDetector detector) {
                listener.onMoved();
                zoomTo(view.zoom * detector.getScaleFactor(), detector.getFocusX(), detector.getFocusY());
                return true;
            }
        });
        // Otherwise a double tap that turns into a drag would zoom instead of opening the folder.
        pinch.setQuickScaleEnabled(false);
    }

    void setListener(Listener listener) {
        this.listener = listener;
    }

    /** Shows another folder, or the same one again after the tree has changed. */
    void show(Node folder, boolean animate) {
        Node before = root;
        root = folder;
        if (getWidth() == 0 || getHeight() == 0) return;
        Treemap.Layout old = animate && map != null ? layout : null;
        Treemap.Viewport oldView = view;
        endMovement();
        if (before != folder) view = Treemap.Viewport.WHOLE;
        map = new Treemap(folder, getWidth(), getHeight(), style);
        layout = map.layout(view);
        if (old != null) startMovement(before, old, oldView);
        invalidate();
    }

    void setColors(MapColors next) {
        if (recolouring != null) recolouring.cancel();
        oldColors = colors;
        colors = next;
        recolouring = ValueAnimator.ofFloat(0, 1);
        recolouring.setDuration(300);
        recolouring.addUpdateListener(animation -> {
            if (animation.getAnimatedFraction() >= 1) oldColors = null;
            invalidate();
        });
        recolouring.start();
    }

    void select(Node node) {
        selected = node;
        invalidate();
    }

    /** Marks several nodes at once. The collection is read again on every draw. */
    void setPicked(Collection<Node> nodes) {
        picked = nodes;
        invalidate();
    }

    /** Lower edge of a node on screen, limited to its name when it is tall. */
    float bottomOf(Node node) {
        Treemap.Cell cell = layout == null ? null : layout.all.get(node);
        if (cell == null) return 0;
        toScreen(cell, box);
        return (float) (box[1] + Math.min(box[3], 120 * dp));
    }

    // Moving

    private void zoomTo(double zoom, double x, double y) {
        if (map == null) return;
        endMovement();
        zoom = Math.max(1, Math.min(MAX_ZOOM, zoom));
        double worldX = view.left + x / view.zoom;
        double worldY = view.top + y / view.zoom;
        // Frames keep their size on screen, so blocks shift a little while zooming. Holding on to the
        // block under the fingers hides that.
        Treemap.Cell held = layout.at(worldX, worldY);
        double partX = held == null ? 0 : (worldX - held.left) / held.width;
        double partY = held == null ? 0 : (worldY - held.top) / held.height;
        setView(worldX - x / zoom, worldY - y / zoom, zoom);
        Treemap.Cell now = held == null ? null : layout.all.get(held.node);
        if (now != null) {
            setView(now.left + partX * now.width - x / zoom, now.top + partY * now.height - y / zoom, zoom);
        }
        invalidate();
    }

    private void moveTo(double left, double top, double zoom) {
        if (map == null) return;
        endMovement();
        setView(left, top, zoom);
        invalidate();
    }

    private void setView(double left, double top, double zoom) {
        view = new Treemap.Viewport(
                Math.max(0, Math.min(map.width - map.width / zoom, left)),
                Math.max(0, Math.min(map.height - map.height / zoom, top)), zoom);
        layout = map.layout(view);
    }

    @Override
    public void computeScroll() {
        if (scroller.computeScrollOffset()) {
            moveTo(scroller.getCurrX() / view.zoom, scroller.getCurrY() / view.zoom, view.zoom);
            postInvalidateOnAnimation();
        }
    }

    @Override
    protected void onSizeChanged(int width, int height, int oldWidth, int oldHeight) {
        view = Treemap.Viewport.WHOLE;
        if (root != null) show(root, false);
    }

    // Transitions. Every block moves from where it was to where it belongs. When a folder is opened or
    // closed, blocks that have just appeared start at their place inside the smaller version of it.

    private void startMovement(Node before, Treemap.Layout old, Treemap.Viewport oldView) {
        double[] full = {0, 0, map.width, map.height};
        double[] small = null;
        boolean opening = root.isInside(before);
        if (root != before) {
            Treemap.Cell anchor = opening ? old.all.get(root)
                    : before.isInside(root) ? layout.all.get(before) : null;
            if (anchor != null) small = toScreen(anchor, opening ? oldView : view, new double[4]);
        }
        Map<Node, double[]> places = new IdentityHashMap<>();
        for (Treemap.Cell cell : layout.cells) {
            double[] end = toScreen(cell, view, new double[4]);
            Treemap.Cell was = old.all.get(cell.node);
            if (was != null) places.put(cell.node, toScreen(was, oldView, new double[4]));
            else if (small == null) places.put(cell.node, centre(end));
            else places.put(cell.node, opening ? map(end, full, small) : map(end, small, full));
        }
        List<Ghost> leaving = new ArrayList<>();
        for (Treemap.Cell cell : old.cells) {
            if (layout.all.containsKey(cell.node)) continue;
            double[] start = toScreen(cell, oldView, new double[4]);
            double[] end = small == null ? centre(start)
                    : opening ? map(start, small, full) : map(start, full, small);
            leaving.add(new Ghost(cell, colors.of(cell.node), start, end));
        }
        starts = places;
        ghosts = leaving;
        movement = ValueAnimator.ofFloat(0, 1);
        movement.setDuration(440);
        movement.setInterpolator(new PathInterpolator(0.22f, 1, 0.36f, 1));
        movement.addUpdateListener(animation -> {
            if (animation.getAnimatedFraction() >= 1) endMovement();
            invalidate();
        });
        movement.start();
    }

    private void endMovement() {
        if (movement != null) {
            ValueAnimator ended = movement;
            movement = null;
            ended.cancel();
        }
        starts = Collections.emptyMap();
        ghosts = Collections.emptyList();
    }

    /** Moves a rectangle along with the change of another one from {@code a} to {@code b}. */
    private static double[] map(double[] rect, double[] a, double[] b) {
        double scaleX = b[2] / a[2];
        double scaleY = b[3] / a[3];
        return new double[] {b[0] + (rect[0] - a[0]) * scaleX, b[1] + (rect[1] - a[1]) * scaleY,
            rect[2] * scaleX, rect[3] * scaleY};
    }

    private static double[] centre(double[] rect) {
        return new double[] {rect[0] + rect[2] / 2, rect[1] + rect[3] / 2, 0, 0};
    }

    private static double[] toScreen(Treemap.Cell cell, Treemap.Viewport view, double[] out) {
        out[0] = (cell.left - view.left) * view.zoom;
        out[1] = (cell.top - view.top) * view.zoom;
        out[2] = cell.width * view.zoom;
        out[3] = cell.height * view.zoom;
        return out;
    }

    /** Where a cell is right now, transitions included. */
    private double[] toScreen(Treemap.Cell cell, double[] out) {
        toScreen(cell, view, out);
        double[] start = movement == null ? null : starts.get(cell.node);
        if (start != null) blend(start, out, (float) movement.getAnimatedValue(), out);
        return out;
    }

    private static void blend(double[] from, double[] to, float share, double[] out) {
        for (int i = 0; i < 4; i++) out[i] = from[i] + (to[i] - from[i]) * share;
    }

    // Drawing

    @Override
    protected void onDraw(Canvas canvas) {
        if (layout == null) return;
        float moved = movement == null ? 1 : (float) movement.getAnimatedValue();
        for (Ghost ghost : ghosts) {
            blend(ghost.from, ghost.to, moved, box);
            drawCell(canvas, ghost.cell, box, ghost.color, (int) (255 * (1 - moved)));
        }
        float recoloured = oldColors == null ? 1 : (float) recolouring.getAnimatedValue();
        for (Treemap.Cell cell : layout.cells) {
            int color = 0;
            if (!cell.framed) {
                color = colors.of(cell.node);
                if (recoloured < 1) color = Ui.mix(oldColors.of(cell.node), color, recoloured);
            }
            drawCell(canvas, cell, toScreen(cell, box), color, 255);
        }
        int alpha = (int) (255 * Math.max(0, moved * 2 - 1));
        if (alpha > 0) {
            for (Treemap.Cell cell : layout.cells) {
                if (cell.framed || cell.node.kind == Node.Kind.FILE || cell.node.kind == Node.Kind.SPACE) {
                    drawName(canvas, cell, alpha);
                }
            }
            for (Treemap.Cell cell : layout.plainApps) drawName(canvas, cell, alpha);
        }
        for (Node node : picked) drawOutline(canvas, node, Ui.SKY);
        if (selected != null && selected != root) drawOutline(canvas, selected, 0xFFFFFFFF);
    }

    private void drawCell(Canvas canvas, Treemap.Cell cell, double[] at, int color, int alpha) {
        float x = (float) at[0];
        float y = (float) at[1];
        float right = x + (float) at[2];
        float bottom = y + (float) at[3];
        if (right < 0 || bottom < 0 || x > getWidth() || y > getHeight()) return;
        float side = (float) Math.min(at[2], at[3]);
        if (cell.framed) {
            fill.setColor(FRAMES[Math.min(FRAMES.length - 1, cell.depth)]);
            fill.setAlpha(alpha);
            float radius = Math.max(5, 13 - cell.depth * 3) * dp;
            float gap = 0.7f * dp;
            canvas.drawRoundRect(x + gap, y + gap, right - gap, bottom - gap, radius, radius, fill);
            return;
        }
        fill.setColor(color);
        fill.setAlpha(alpha);
        float gap = side > 9 * dp ? dp : side > 3 * dp ? dp / 2 : side > dp ? dp / 5 : 0;
        if (side < 4 * dp) {
            canvas.drawRect(x + gap, y + gap, right - gap, bottom - gap, fill);
        } else {
            float radius = Math.min(side * 0.28f, 10 * dp);
            canvas.drawRoundRect(x + gap, y + gap, right - gap, bottom - gap, radius, radius, fill);
        }
    }

    private void drawName(Canvas canvas, Treemap.Cell cell, int alpha) {
        toScreen(cell, box);
        float x = (float) box[0];
        float y = (float) box[1];
        float right = x + (float) box[2];
        float bottom = y + (float) box[3];
        boolean framed = cell.framed;
        if (right < 0 || bottom < 0 || x > getWidth() || y > getHeight()) return;
        if (box[2] < (framed || cell.node.kind == Node.Kind.APP ? 38 : 56) * dp) return;
        if (box[3] < (framed ? 17 : 22) * dp) return;
        // Names stay readable while their folder is partly off screen.
        float left = Math.max(x, 0) + (framed ? 9 : 7) * dp;
        float room = right - left - 6 * dp;
        String name = TextUtils.ellipsize(cell.node.name, nameText, room, TextUtils.TruncateAt.END).toString();
        if (name.length() < Math.min(3, cell.node.name.length())) return;
        float baseline = y + (framed ? 15 : 16) * dp;
        nameText.setAlpha(alpha);
        if (framed) nameText.clearShadowLayer(); else nameText.setShadowLayer(3 * dp, 0, dp / 2, 0x99000000);
        canvas.drawText(name, left, baseline, nameText);
        String size = Sizes.format(cell.node.size);
        float width = sizeText.measureText(size);
        sizeText.setColor(framed ? 0xFFB4B4BE : 0xD8FFFFFF);
        sizeText.setAlpha(sizeText.getAlpha() * alpha / 255);
        if (framed) {
            float after = left + nameText.measureText(name) + 7 * dp;
            if (after + width <= right - 6 * dp) canvas.drawText(size, after, baseline, sizeText);
        } else if (box[3] > 37 * dp && width <= room) {
            canvas.drawText(size, left, baseline + 15 * dp, sizeText);
        }
    }

    private void drawOutline(Canvas canvas, Node node, int color) {
        Treemap.Cell cell = node.isInside(root) ? layout.all.get(node) : null;
        if (cell == null) return;
        toScreen(cell, box);
        // A block of a few pixels still gets a marker that can be seen.
        float growX = Math.max(0, 12 * dp - (float) box[2]) / 2;
        float growY = Math.max(0, 12 * dp - (float) box[3]) / 2;
        float x = (float) box[0] - growX;
        float y = (float) box[1] - growY;
        float right = (float) (box[0] + box[2]) + growX;
        float bottom = (float) (box[1] + box[3]) + growY;
        float radius = Math.min(12 * dp, Math.min(right - x, bottom - y) * 0.3f);
        outline.setColor(0xFF000000);
        outline.setStrokeWidth(5 * dp);
        canvas.drawRoundRect(x, y, right, bottom, radius, radius, outline);
        outline.setColor(color);
        outline.setStrokeWidth(2.6f * dp);
        canvas.drawRoundRect(x, y, right, bottom, radius, radius, outline);
    }

    // Touch

    private Node nodeAt(MotionEvent event) {
        if (layout == null) return null;
        Treemap.Cell cell = layout.at(
                view.left + event.getX() / view.zoom, view.top + event.getY() / view.zoom);
        return cell == null ? null : cell.node;
    }

    private Node folderAt(MotionEvent event) {
        if (layout == null) return null;
        Treemap.Cell frame = layout.frameAt(
                view.left + event.getX() / view.zoom, view.top + event.getY() / view.zoom);
        if (frame != null) return frame.node;
        // Too small for a frame: open the outermost folder at this point.
        for (Node node = nodeAt(event); node != null; node = node.parent) {
            if (node.parent == root) return node.childCount() > 0 ? node : null;
        }
        return null;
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
