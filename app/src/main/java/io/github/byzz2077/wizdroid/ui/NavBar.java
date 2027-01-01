package io.github.byzz2077.wizdroid.ui;

import android.content.Context;
import android.content.res.ColorStateList;
import android.view.Gravity;
import android.view.View;
import android.view.animation.PathInterpolator;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import io.github.byzz2077.wizdroid.R;
import java.util.function.IntConsumer;

/** The floating bar that switches between the main screens. */
final class NavBar extends FrameLayout {
    private static final int[] IDS = {R.id.tab_map, R.id.tab_browse, R.id.tab_clean, R.id.tab_growth};
    private static final int[] NAMES = {R.string.map, R.string.browse, R.string.clean_up, R.string.growth};
    private static final int[] SYMBOLS =
            {R.drawable.ic_map, R.drawable.ic_folder, R.drawable.ic_spark, R.drawable.ic_growth};

    private final View marker;
    private final ImageView[] icons = new ImageView[IDS.length];
    private final TextView[] names = new TextView[IDS.length];
    private final LinearLayout tabs;
    private int current;

    NavBar(Context context, IntConsumer onChoose) {
        super(context);
        setBackground(Ui.round(Ui.BAR, Ui.dp(context, 33)));
        setElevation(Ui.dp(context, 8));
        int padding = Ui.dp(context, 6);
        setPadding(padding, padding, padding, padding);
        marker = new View(context);
        marker.setBackground(Ui.round(0xFF4C4C56, Ui.dp(context, 27)));
        addView(marker, new LayoutParams(0, LayoutParams.MATCH_PARENT));
        tabs = Ui.row(context);
        for (int i = 0; i < IDS.length; i++) {
            int index = i;
            LinearLayout tab = Ui.column(context);
            tab.setId(IDS[i]);
            tab.setGravity(Gravity.CENTER);
            tab.setOnClickListener(view -> onChoose.accept(index));
            icons[i] = Ui.icon(context, SYMBOLS[i], Ui.INK);
            tab.addView(icons[i], new LinearLayout.LayoutParams(Ui.dp(context, 22), Ui.dp(context, 22)));
            names[i] = Ui.text(context, 12, Ui.INK, Ui.MEDIUM);
            names[i].setText(NAMES[i]);
            tab.addView(names[i], new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT));
            tabs.addView(tab, new LinearLayout.LayoutParams(0, LayoutParams.MATCH_PARENT, 1));
        }
        addView(tabs, new LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT));
    }

    void choose(int index) {
        current = index;
        for (int i = 0; i < icons.length; i++) {
            int color = i == index ? 0xFFFFFFFF : 0xFFBDBDC7;
            icons[i].setImageTintList(ColorStateList.valueOf(color));
            names[i].setTextColor(color);
            tabs.getChildAt(i).setSelected(i == index);
        }
        marker.animate().translationX(index * tabWidth()).setDuration(360)
                .setInterpolator(new PathInterpolator(0.22f, 1, 0.36f, 1));
    }

    private float tabWidth() {
        return (getWidth() - getPaddingLeft() - getPaddingRight()) / (float) icons.length;
    }

    @Override
    protected void onSizeChanged(int width, int height, int oldWidth, int oldHeight) {
        super.onSizeChanged(width, height, oldWidth, oldHeight);
        post(() -> {
            marker.getLayoutParams().width = Math.round(tabWidth());
            marker.requestLayout();
            marker.animate().cancel();
            marker.setTranslationX(current * tabWidth());
        });
    }
}
