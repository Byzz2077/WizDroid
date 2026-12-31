package io.github.byzz2077.wizdroid.core;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertTrue;

import java.util.List;
import java.util.Random;
import org.junit.Test;

public class TreemapTest {
    private static final Treemap.Viewport WHOLE = new Treemap.Viewport(0, 0, 1);

    static Node randomTree(long seed, int depth, int width) {
        Random random = new Random(seed);
        Node root = Node.mount("root", "/root");
        fill(root, random, depth, width);
        root.finish();
        return root;
    }

    private static void fill(Node folder, Random random, int depth, int width) {
        String[] extensions = {"mp4", "jpg", "mp3", "pdf", "zip", "bin"};
        for (int i = 0; i < width; i++) {
            long size = (long) Math.exp(random.nextDouble() * 14);
            folder.add(Node.file("file" + i + "." + extensions[random.nextInt(extensions.length)], size));
        }
        if (depth == 0) return;
        for (int i = 0; i < 6; i++) {
            Node child = Node.folder("folder" + i);
            folder.add(child);
            fill(child, random, depth - 1, width);
        }
    }

    @Test
    public void areasMatchSizesAndFillTheRectangle() {
        Node root = randomTree(1, 0, 200);
        double[] area = new double[1];
        Squarify.layout(root, 0, 0, 1000, 1700, (child, l, t, r, b) -> {
            assertTrue(l >= 0 && t >= 0 && r <= 1000 + 1e-6 && b <= 1700 + 1e-6);
            double part = (r - l) * (b - t);
            assertEquals((double) child.size / root.size, part / (1000 * 1700), 1e-6);
            area[0] += part;
            return true;
        });
        assertEquals(1000 * 1700, area[0], 1);
    }

    @Test
    public void emptyFoldersAndEmptyFilesAreHarmless() {
        Node root = Node.mount("root", "/root");
        root.add(Node.file("empty", 0));
        root.add(Node.folder("nothing"));
        root.finish();
        Treemap map = new Treemap(root, 100, 100, new Treemap.Style());
        map.paint(map.scene(WHOLE), new int[100 * 100]);
        assertTrue(map.hit(50, 50).isEmpty());
    }

    @Test
    public void everyPixelBelongsToExactlyOneBlock() {
        Node root = randomTree(2, 3, 30);
        Treemap.Style style = new Treemap.Style();
        style.minHeaderWidth = Double.MAX_VALUE;
        Treemap map = new Treemap(root, 400, 600, style);
        long covered = 0;
        for (Treemap.Block block : map.scene(WHOLE).blocks) {
            long columns = (long) Math.ceil(block.right - 0.5) - (long) Math.ceil(block.left - 0.5);
            long rows = (long) Math.ceil(block.bottom - 0.5) - (long) Math.ceil(block.top - 0.5);
            covered += columns * rows;
        }
        assertEquals(400 * 600, covered);
    }

    @Test
    public void hitAndLocateAgree() {
        Node root = randomTree(3, 3, 20);
        Treemap map = new Treemap(root, 1080, 1700, new Treemap.Style());
        for (Treemap.Block block : map.scene(WHOLE).blocks) {
            if (block.node.childCount() > 0) continue;
            List<Treemap.Block> trail =
                    map.hit((block.left + block.right) / 2, (block.top + block.bottom) / 2);
            assertSame(block.node, trail.get(trail.size() - 1).node);
            Treemap.Block located = map.locate(block.node);
            assertEquals(block.left, located.left, 1e-6);
            assertEquals(block.bottom, located.bottom, 1e-6);
        }
    }

    @Test
    public void zoomingKeepsThingsInPlace() {
        Node root = randomTree(4, 3, 20);
        Treemap map = new Treemap(root, 500, 800, new Treemap.Style());
        Treemap.Scene zoomed = map.scene(new Treemap.Viewport(100, 200, 5));
        for (Treemap.Block block : zoomed.blocks) {
            assertTrue(block.right > 100 && block.left < 200 && block.bottom > 200 && block.top < 360);
        }
        map.paint(zoomed, new int[500 * 800]);
    }
}
