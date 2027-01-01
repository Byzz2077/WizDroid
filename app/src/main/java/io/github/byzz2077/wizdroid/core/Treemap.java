package io.github.byzz2077.wizdroid.core;

import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;

/**
 * Lays a folder out as a map: every file is a block whose area is its size, and folders that are large
 * enough on screen get a frame with their name.
 *
 * <p>Positions are in "world" units, one per pixel at zoom 1. Frames keep their size on screen, so
 * zooming in makes room for the names of ever smaller folders.
 */
public final class Treemap {
    /** Sizes on screen, in pixels. */
    public static final class Style {
        /** Height of the strip that carries a folder's name. */
        public double header = 21;
        /** Gap around the contents of a named folder. */
        public double border = 3;
        /** Folders smaller than this get no frame. */
        public double minFrameWidth = 60;
        public double minFrameHeight = 48;
        /** Free margin around the whole map. */
        public double margin = 4;
    }

    /** The part of the world that is on screen. */
    public static final class Viewport {
        public static final Viewport WHOLE = new Viewport(0, 0, 1);

        public final double left;
        public final double top;
        public final double zoom;

        public Viewport(double left, double top, double zoom) {
            this.left = left;
            this.top = top;
            this.zoom = zoom;
        }
    }

    /** The rectangle of a node, in world units. */
    public static final class Cell {
        public final Node node;
        public final double left;
        public final double top;
        public final double width;
        public final double height;
        /** True for a folder drawn as a frame around its contents. */
        public final boolean framed;
        /** How many frames are around this one. */
        public final int depth;

        Cell(Node node, double left, double top, double width, double height, boolean framed, int depth) {
            this.node = node;
            this.left = left;
            this.top = top;
            this.width = width;
            this.height = height;
            this.framed = framed;
            this.depth = depth;
        }

        public boolean contains(double x, double y) {
            return x >= left && x < left + width && y >= top && y < top + height;
        }
    }

    /** What to draw for one viewport. */
    public static final class Layout {
        /** Frames and blocks in drawing order, so that whatever is inside comes after what is around it. */
        public final List<Cell> cells = new ArrayList<>();
        /** Apps without a frame, whose name goes on top of their blocks. */
        public final List<Cell> plainApps = new ArrayList<>();
        /** Every node that was laid out, drawn or not. */
        public final Map<Node, Cell> all = new IdentityHashMap<>();

        /** The smallest thing drawn at a point, or null. */
        public Cell at(double x, double y) {
            for (int i = cells.size() - 1; i >= 0; i--) if (cells.get(i).contains(x, y)) return cells.get(i);
            return null;
        }

        /** The innermost frame around a point, or null. */
        public Cell frameAt(double x, double y) {
            for (int i = cells.size() - 1; i >= 0; i--) {
                if (cells.get(i).framed && cells.get(i).contains(x, y)) return cells.get(i);
            }
            return null;
        }
    }

    public final Node root;
    public final double width;
    public final double height;
    private final Style style;

    public Treemap(Node root, double width, double height, Style style) {
        this.root = root;
        this.width = width;
        this.height = height;
        this.style = style;
    }

    public Layout layout(Viewport view) {
        Layout layout = new Layout();
        double margin = style.margin;
        place(root, margin, margin, width - 2 * margin, height - 2 * margin, 0, view, layout);
        return layout;
    }

    private void place(
            Node node, double left, double top, double w, double h, int depth, Viewport view, Layout layout) {
        double screenWidth = w * view.zoom;
        double screenHeight = h * view.zoom;
        boolean framed = node != root && node.childCount() > 0
                && screenWidth >= style.minFrameWidth && screenHeight >= style.minFrameHeight;
        Cell cell = new Cell(node, left, top, w, h, framed, depth);
        layout.all.put(node, cell);
        if (screenWidth < 0.8 || screenHeight < 0.8) return;
        if (left > view.left + width / view.zoom || top > view.top + height / view.zoom
                || left + w < view.left || top + h < view.top) {
            return;
        }
        if (node.childCount() == 0 || screenWidth * screenHeight < 14) {
            if (node != root) layout.cells.add(cell);
            return;
        }
        if (framed) {
            layout.cells.add(cell);
            double border = style.border / view.zoom;
            double header = style.header / view.zoom;
            left += border;
            top += header;
            w -= 2 * border;
            h -= header + border;
        } else if (node.kind == Node.Kind.APP && node != root) {
            layout.plainApps.add(cell);
        }
        int inside = framed ? depth + 1 : depth;
        Squarify.layout(node, left, top, left + w, top + h, (child, l, t, r, b) -> {
            place(child, l, t, r - l, b - t, inside, view, layout);
            return true;
        });
    }
}
