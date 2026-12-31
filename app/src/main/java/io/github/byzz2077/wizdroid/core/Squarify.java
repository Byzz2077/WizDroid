package io.github.byzz2077.wizdroid.core;

/** Squarified treemap layout (Bruls, Huizing and van Wijk): splits a rectangle by size, keeping parts near square. */
public final class Squarify {
    /** Receives one part. Return false to stop. */
    public interface Sink {
        boolean place(Node child, double left, double top, double right, double bottom);
    }

    private Squarify() {}

    /** Splits the rectangle between the children of a node, which must be sorted largest first. */
    public static void layout(Node node, double left, double top, double right, double bottom, Sink sink) {
        double remaining = 0;
        int count = node.childCount();
        for (int i = 0; i < count; i++) remaining += Math.max(0, node.child(i).size);
        int start = 0;
        while (start < count && remaining > 0 && node.child(start).size > 0) {
            double width = right - left;
            double height = bottom - top;
            if (width <= 0 || height <= 0) return;
            boolean column = width >= height;
            double side = column ? height : width;
            double scale = width * height / remaining;

            double largest = node.child(start).size * scale;
            double sum = 0;
            double worst = Double.MAX_VALUE;
            int end = start;
            while (end < count) {
                double area = node.child(end).size * scale;
                if (area <= 0) break;
                double nextSum = sum + area;
                double nextWorst = Math.max(
                        side * side * largest / (nextSum * nextSum),
                        nextSum * nextSum / (side * side * area));
                if (nextWorst > worst) break;
                worst = nextWorst;
                sum = nextSum;
                end++;
            }

            boolean last = end == count || node.child(end).size <= 0;
            double thickness = last ? (column ? width : height) : sum / side;
            double position = column ? top : left;
            double farEdge = column ? bottom : right;
            for (int i = start; i < end; i++) {
                double length = node.child(i).size * scale / sum * side;
                double next = i == end - 1 ? farEdge : Math.min(farEdge, position + length);
                boolean goOn = column
                        ? sink.place(node.child(i), left, position, left + thickness, next)
                        : sink.place(node.child(i), position, top, next, top + thickness);
                if (!goOn) return;
                position = next;
            }
            for (int i = start; i < end; i++) remaining -= node.child(i).size;
            if (column) left += thickness; else top += thickness;
            start = end;
        }
    }
}
