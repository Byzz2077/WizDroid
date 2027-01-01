package io.github.byzz2077.wizdroid.core;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertTrue;

import java.util.Random;
import org.junit.Test;

public class TreemapTest {
    private static Node randomTree(long seed, int depth, int width) {
        Node root = Node.mount("root", "/root");
        fill(root, new Random(seed), depth, width);
        root.finish();
        return root;
    }

    private static void fill(Node folder, Random random, int depth, int width) {
        for (int i = 0; i < width; i++) {
            long size = (long) Math.exp(random.nextDouble() * 14);
            folder.add(Node.file("file" + i, size, size, 0));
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
        root.add(Node.file("empty", 0, 0, 0));
        root.add(Node.folder("nothing"));
        root.finish();
        Treemap.Layout layout = new Treemap(root, 100, 100, new Treemap.Style())
                .layout(Treemap.Viewport.WHOLE);
        assertTrue(layout.cells.isEmpty());
        assertNull(layout.at(50, 50));
    }

    @Test
    public void everythingIsInsideTheFrameAroundIt() {
        Treemap.Layout layout = new Treemap(randomTree(2, 3, 30), 1080, 1700, new Treemap.Style())
                .layout(Treemap.Viewport.WHOLE);
        int frames = 0;
        for (Treemap.Cell cell : layout.cells) {
            Treemap.Cell around = layout.all.get(cell.node.parent);
            assertTrue(cell.left >= around.left - 1e-6 && cell.top >= around.top - 1e-6);
            assertTrue(cell.left + cell.width <= around.left + around.width + 1e-6);
            if (around.framed) assertTrue(cell.top >= around.top + 21 - 1e-6);
            if (cell.framed) frames++;
        }
        assertTrue(frames > 5);
    }

    @Test
    public void aTapFindsTheBlockUnderIt() {
        Treemap.Layout layout = new Treemap(randomTree(3, 3, 20), 1080, 1700, new Treemap.Style())
                .layout(Treemap.Viewport.WHOLE);
        for (Treemap.Cell cell : layout.cells) {
            if (cell.framed) {
                assertSame(cell, layout.at(cell.left + 1, cell.top + 1));
                assertSame(cell, layout.frameAt(cell.left + 1, cell.top + 1));
            } else {
                assertSame(cell, layout.at(cell.left + cell.width / 2, cell.top + cell.height / 2));
            }
        }
    }

    @Test
    public void zoomingInRevealsMoreFramesAndSkipsWhatIsOffScreen() {
        Node root = randomTree(4, 3, 20);
        Treemap map = new Treemap(root, 500, 800, new Treemap.Style());
        Treemap.Layout zoomed = map.layout(new Treemap.Viewport(100, 200, 5));
        int near = 0;
        for (Treemap.Cell cell : zoomed.cells) {
            assertTrue(cell.left <= 200 && cell.left + cell.width >= 100);
            assertTrue(cell.top <= 360 && cell.top + cell.height >= 200);
            if (cell.framed) near++;
        }
        int far = 0;
        for (Treemap.Cell cell : map.layout(Treemap.Viewport.WHOLE).cells) {
            if (cell.framed && cell.left <= 200 && cell.left + cell.width >= 100
                    && cell.top <= 360 && cell.top + cell.height >= 200) far++;
        }
        assertTrue(near + " frames after zooming in, " + far + " before", near > far);
        assertFalse(zoomed.cells.isEmpty());
    }
}
