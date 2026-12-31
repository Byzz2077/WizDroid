package io.github.byzz2077.wizdroid.ui;

import android.graphics.Typeface;

final class Fonts {
    private Fonts() {}

    /** The phone's own font in another weight. */
    static Typeface of(Typeface base, int weight) {
        return Typeface.create(base == null ? Typeface.DEFAULT : base, weight, false);
    }
}
