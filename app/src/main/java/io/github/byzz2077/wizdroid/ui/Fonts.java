package io.github.byzz2077.wizdroid.ui;

import android.graphics.Typeface;
import android.util.TypedValue;
import android.widget.TextView;

final class Fonts {
    private Fonts() {}

    /** The phone's own font in another weight. */
    static Typeface of(Typeface base, int weight) {
        return Typeface.create(base == null ? Typeface.DEFAULT : base, weight, false);
    }

    /** Lets a label of fixed size use smaller text instead of losing its end. */
    static void shrinkToFit(TextView view) {
        view.setAutoSizeTextTypeUniformWithConfiguration(10,
                Math.round(view.getTextSize() / view.getResources().getDisplayMetrics().scaledDensity), 1,
                TypedValue.COMPLEX_UNIT_SP);
    }
}
