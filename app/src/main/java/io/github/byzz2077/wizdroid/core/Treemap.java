package io.github.byzz2077.wizdroid.core;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * A folder drawn as a map: every file is a block whose area is its size, shaded like a cushion
 * (van Wijk and van de Wetering, "Cushion Treemaps") so that folders stand out as raised shapes.
 *
 * <p>The layout lives in "world" units, one per pixel at zoom 1, and does not depend on the zoom.
 * Zooming in only reveals detail that was too small to draw.
 */
public final class Treemap {
    public static final class Style {
        /** Height of the strip that carries a folder's name. */
        public double header = 16;
        /** Gap around the contents of a named folder. */
        public double border = 1;
        /** Folders smaller than this get no name strip. */
        public double minHeaderWidth = 56;
        public double minHeaderHeight = 48;
        public int background = 0xFF0E1014;
        public int frame = 0xFF2A2F3A;
    }

    /** The part of the world that is on screen. */
    public static final class Viewport {
        public final double left;
        public final double top;
        public final double zoom;

        public Viewport(double left, double top, double zoom) {
            this.left = left;
            this.top = top;
            this.zoom = zoom;
        }
    }

    /** A rectangle in world units that belongs to a node. */
    public static final class Block {
        public final Node node;
        public final double left;
        public final double top;
        public final double right;
        public final double bottom;
        /** True for a folder with a name strip. */
        public final boolean named;
        private int color;
        private double x1;
        private double x2;
        private double y1;
        private double y2;

        Block(Node node, double left, double top, double right, double bottom, boolean named) {
            this.node = node;
            this.left = left;
            this.top = top;
            this.right = right;
            this.bottom = bottom;
            this.named = named;
        }
    }

    private static final double RIDGE = 0.42;
    private static final double RIDGE_FALLOFF = 0.8;
    private static final double AMBIENT = 0.18;
    private static final double LIGHT_X = -0.0958;
    private static final double LIGHT_Y = -0.0958;
    private static final double LIGHT_Z = 0.9908;

    public final Node root;
    public final int width;
    public final int height;
    private final Style style;

    public Treemap(Node root, int width, int height, Style style) {
        this.root = root;
        this.width = width;
        this.height = height;
        this.style = style;
    }

    private boolean isNamed(Node node, double width, double height) {
        return node != root && node.childCount() > 0
                && width >= style.minHeaderWidth && height >= style.minHeaderHeight;
    }

    private void layoutInside(Block block, Squarify.Sink sink) {
        if (block.named) {
            Squarify.layout(block.node, block.left + style.border, block.top + style.header,
                    block.right - style.border, block.bottom - style.border, sink);
        } else {
            Squarify.layout(block.node, block.left, block.top, block.right, block.bottom, sink);
        }
    }

    private Block rootBlock() {
        return new Block(root, 0, 0, width, height, false);
    }

    /** What is visible: name strips from the outside in, and the blocks to paint. */
    public static final class Scene {
        public final List<Block> folders = new ArrayList<>();
        /** Apps too small for a name strip of their own. */
        public final List<Block> apps = new ArrayList<>();
        public final List<Block> blocks = new ArrayList<>();
        public final Viewport viewport;

        Scene(Viewport viewport) {
            this.viewport = viewport;
        }
    }

    /** Reads the tree, so the tree must not change meanwhile. {@link #paint} does not read it. */
    public Scene scene(Viewport viewport) {
        Scene scene = new Scene(viewport);
        visit(rootBlock(), RIDGE, scene);
        return scene;
    }

    private void visit(Block block, double ridge, Scene scene) {
        Viewport view = scene.viewport;
        int left = firstPixel(block.left, view.left, view.zoom);
        int right = firstPixel(block.right, view.left, view.zoom);
        int top = firstPixel(block.top, view.top, view.zoom);
        int bottom = firstPixel(block.bottom, view.top, view.zoom);
        if (left >= right || top >= bottom || right <= 0 || bottom <= 0 || left >= width || top >= height) return;

        if (block.node.childCount() == 0 || (right - left) * (long) (bottom - top) <= 4) {
            block.color = colorOf(block.node);
            scene.blocks.add(block);
            return;
        }
        if (block.named) scene.folders.add(block);
        else if (block.node.kind == Node.Kind.APP) scene.apps.add(block);
        layoutInside(block, (child, l, t, r, b) -> {
            Block inner = new Block(child, l, t, r, b, isNamed(child, r - l, b - t));
            // Each named folder starts a fresh surface, so its contents are lit on their own.
            double height = block.named ? RIDGE : ridge;
            if (!block.named) {
                inner.x1 = block.x1;
                inner.x2 = block.x2;
                inner.y1 = block.y1;
                inner.y2 = block.y2;
            }
            inner.x1 += 4 * height * (r + l) / (r - l);
            inner.x2 -= 4 * height / (r - l);
            inner.y1 += 4 * height * (b + t) / (b - t);
            inner.y2 -= 4 * height / (b - t);
            visit(inner, height * RIDGE_FALLOFF, scene);
            return true;
        });
    }

    /** Index of the first pixel whose centre is at or after a world coordinate. */
    private static int firstPixel(double world, double offset, double zoom) {
        return (int) Math.ceil((world - offset) * zoom - 0.5);
    }

    /** Paints a scene into an ARGB buffer of width times height. */
    public void paint(Scene scene, int[] pixels) {
        Arrays.fill(pixels, style.background);
        for (Block folder : scene.folders) fill(folder, scene.viewport, pixels);
        scene.blocks.parallelStream().forEach(block -> shade(block, scene.viewport, pixels));
    }

    private void fill(Block block, Viewport view, int[] pixels) {
        int left = Math.max(0, firstPixel(block.left, view.left, view.zoom));
        int right = Math.min(width, firstPixel(block.right, view.left, view.zoom));
        int top = Math.max(0, firstPixel(block.top, view.top, view.zoom));
        int bottom = Math.min(height, firstPixel(block.bottom, view.top, view.zoom));
        for (int y = top; y < bottom; y++) {
            boolean edgeRow = y == top || y == bottom - 1;
            int row = y * width;
            for (int x = left; x < right; x++) {
                pixels[row + x] = edgeRow || x == left || x == right - 1 ? style.background : style.frame;
            }
        }
    }

    private void shade(Block block, Viewport view, int[] pixels) {
        int left = Math.max(0, firstPixel(block.left, view.left, view.zoom));
        int right = Math.min(width, firstPixel(block.right, view.left, view.zoom));
        int top = Math.max(0, firstPixel(block.top, view.top, view.zoom));
        int bottom = Math.min(height, firstPixel(block.bottom, view.top, view.zoom));
        int color = block.color;
        boolean flat = block.node.type == FileType.FREE;
        int red = color >> 16 & 0xFF;
        int green = color >> 8 & 0xFF;
        int blue = color & 0xFF;
        double step = 1 / view.zoom;
        double startX = view.left + (left + 0.5) * step;
        for (int y = top; y < bottom; y++) {
            int row = y * width;
            if (flat) {
                Arrays.fill(pixels, row + left, row + right, color);
                continue;
            }
            double worldY = view.top + (y + 0.5) * step;
            double ny = -(2 * block.y2 * worldY + block.y1);
            double worldX = startX;
            for (int x = left; x < right; x++, worldX += step) {
                double nx = -(2 * block.x2 * worldX + block.x1);
                double cosine = (nx * LIGHT_X + ny * LIGHT_Y + LIGHT_Z) / Math.sqrt(nx * nx + ny * ny + 1);
                double light = AMBIENT + (1 - AMBIENT) * Math.max(0, cosine);
                pixels[row + x] = 0xFF000000
                        | (int) (red * light) << 16 | (int) (green * light) << 8 | (int) (blue * light);
            }
        }
    }

    /** A folder too small to open is painted in the colour of its largest file. */
    private static int colorOf(Node node) {
        while (node.childCount() > 0) node = node.child(0);
        return node.type.color;
    }

    /**
     * The blocks under a point in world units, from the outermost folder down to the file. Empty when
     * the point is off the map.
     */
    public List<Block> hit(double x, double y) {
        List<Block> trail = new ArrayList<>();
        if (x < 0 || y < 0 || x >= width || y >= height) return trail;
        Block current = rootBlock();
        while (current != null && current.node.childCount() > 0) {
            Block[] found = new Block[1];
            layoutInside(current, (child, l, t, r, b) -> {
                if (x < l || x >= r || y < t || y >= b) return true;
                found[0] = new Block(child, l, t, r, b, isNamed(child, r - l, b - t));
                return false;
            });
            current = found[0];
            if (current == null) break;
            trail.add(current);
        }
        return trail;
    }

    /** Where a node is on the map, or null when it is not below the root. */
    public Block locate(Node target) {
        if (target == root) return rootBlock();
        if (target.parent == null) return null;
        Block above = locate(target.parent);
        if (above == null) return null;
        Block[] found = new Block[1];
        layoutInside(above, (child, l, t, r, b) -> {
            if (child != target) return true;
            found[0] = new Block(child, l, t, r, b, isNamed(child, r - l, b - t));
            return false;
        });
        return found[0];
    }
}
