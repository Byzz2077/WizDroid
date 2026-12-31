package io.github.byzz2077.wizdroid.ui;

import io.github.byzz2077.wizdroid.core.FileType;
import io.github.byzz2077.wizdroid.core.Growth;
import io.github.byzz2077.wizdroid.core.Node;

/** Decides the colour of a block on the map. */
final class MapColors {
    enum Mode { TYPE, AGE, GROWTH }

    static final int NEW = 0xFF3F6FC9;
    static final int MIDDLE = 0xFF8F6FB0;
    static final int OLD = 0xFFF0A53C;
    static final int GREW = 0xFFFF8A4C;
    static final int SHRANK = 0xFF4FBF8A;
    static final int NOTHING = 0xFF33333A;
    private static final double OLD_SECONDS = 2.0 * 365 * 24 * 60 * 60;

    final Mode mode;
    private final Growth growth;
    private final long now = System.currentTimeMillis() / 1000;

    /** @param growth only needed for that mode */
    MapColors(Mode mode, Growth growth) {
        this.mode = mode;
        this.growth = growth;
    }

    int of(Node node) {
        Node leaf = node.largestLeaf();
        if (leaf.type == FileType.FREE) return leaf.type.color;
        switch (mode) {
            case AGE:
                if (leaf.kind != Node.Kind.FILE) return NOTHING;
                double age = Math.max(0, Math.min(1, (now - leaf.modified) / OLD_SECONDS));
                return age < 0.5 ? Ui.mix(NEW, MIDDLE, age * 2) : Ui.mix(MIDDLE, OLD, age * 2 - 1);
            case GROWTH:
                double share = growth == null ? 0 : growth.share(leaf);
                if (share < 0) return SHRANK;
                return Ui.mix(NOTHING, GREW, Math.min(1, Math.sqrt(share) * 1.35));
            default:
                return leaf.type.color;
        }
    }
}
