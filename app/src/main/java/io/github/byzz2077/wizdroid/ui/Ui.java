package io.github.byzz2077.wizdroid.ui;

import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

/** Colours, sizes and the small building blocks that every screen is made of. */
final class Ui {
    static final int BLACK = 0xFF000000;
    static final int CARD = 0xFF17171A;
    static final int RAISED = 0xFF26262B;
    static final int SHEET = 0xFF232328;
    static final int CONTROL = 0xFF3A3A42;
    static final int BAR = 0xFF2A2A30;
    static final int LINE = 0xFF2C2C32;
    static final int INK = 0xFFF4F4F7;
    static final int DIM = 0xFFA6A6B0;
    static final int BLUE = 0xFF3E82F0;
    static final int ON_BLUE = 0xFF04122A;
    static final int SKY = 0xFF76ABFF;
    static final int UP = 0xFFFFB48A;
    static final int DOWN = 0xFF7FE0AE;
    static final int RED = 0xFFFF7A7E;
    static final int ON_RED = 0xFF33080A;
    static final int NEUTRAL = 0xFF4A4A54;

    static final int REGULAR = 400;
    static final int MEDIUM = 500;
    static final int BOLD = 600;

    private Ui() {}

    static int dp(Context context, float value) {
        return Math.round(value * context.getResources().getDisplayMetrics().density);
    }

    /** One line that ends in dots when it does not fit. */
    static TextView text(Context context, float sp, int color, int weight) {
        TextView view = new TextView(context);
        view.setTextSize(sp);
        view.setTextColor(color);
        view.setTypeface(Fonts.of(view.getTypeface(), weight));
        view.setSingleLine(true);
        view.setEllipsize(TextUtils.TruncateAt.END);
        return view;
    }

    /** Text that may take several lines. */
    static TextView paragraph(Context context, int text) {
        TextView view = text(context, 14, 0xFFB6B6C0, REGULAR);
        view.setSingleLine(false);
        view.setEllipsize(null);
        view.setLineSpacing(0, 1.15f);
        if (text != 0) view.setText(text);
        return view;
    }

    static GradientDrawable round(int color, float radius) {
        GradientDrawable shape = new GradientDrawable();
        shape.setColor(color);
        shape.setCornerRadius(radius);
        return shape;
    }

    /** Adds a touch highlight that stays within the shape. */
    static Drawable touchable(Drawable shape) {
        return new RippleDrawable(ColorStateList.valueOf(0x22FFFFFF), shape, null);
    }

    static TextView pill(Context context, CharSequence label, Runnable action) {
        TextView pill = text(context, 14, INK, BOLD);
        pill.setText(label);
        pill.setGravity(Gravity.CENTER);
        pill.setPadding(dp(context, 17), 0, dp(context, 17), 0);
        pill.setMinHeight(dp(context, 42));
        pill.setOnClickListener(view -> action.run());
        colorPill(pill, RAISED, INK);
        return pill;
    }

    static void colorPill(TextView pill, int background, int text) {
        pill.setBackground(touchable(round(background, dp(pill.getContext(), 21))));
        pill.setTextColor(text);
    }

    /** One of a row of choices. */
    static void choose(TextView pill, boolean chosen, int idle) {
        pill.setSelected(chosen);
        colorPill(pill, chosen ? INK : idle, chosen ? 0xFF101014 : INK);
    }

    static TextView button(Context context, CharSequence label, int background, int color, Runnable action) {
        TextView button = text(context, 16, color, BOLD);
        button.setText(label);
        button.setGravity(Gravity.CENTER);
        button.setBackground(touchable(round(background, dp(context, 27))));
        button.setMinHeight(dp(context, 52));
        button.setPadding(dp(context, 12), 0, dp(context, 12), 0);
        button.setOnClickListener(view -> action.run());
        return button;
    }

    static ImageView iconButton(Context context, int icon, int description, Runnable action) {
        ImageView button = icon(context, icon, INK);
        int padding = dp(context, 11);
        button.setPadding(padding, padding, padding, padding);
        button.setContentDescription(context.getString(description));
        button.setBackground(new RippleDrawable(ColorStateList.valueOf(0x33FFFFFF), null,
                round(INK, dp(context, 23))));
        button.setOnClickListener(view -> action.run());
        button.setLayoutParams(new LinearLayout.LayoutParams(dp(context, 46), dp(context, 46)));
        return button;
    }

    static ImageView icon(Context context, int icon, int color) {
        ImageView view = new ImageView(context);
        view.setImageResource(icon);
        view.setImageTintList(ColorStateList.valueOf(color));
        return view;
    }

    static LinearLayout row(Context context) {
        LinearLayout row = new LinearLayout(context);
        row.setGravity(Gravity.CENTER_VERTICAL);
        return row;
    }

    static LinearLayout column(Context context) {
        LinearLayout column = new LinearLayout(context);
        column.setOrientation(LinearLayout.VERTICAL);
        return column;
    }

    static LinearLayout card(Context context) {
        LinearLayout card = column(context);
        card.setBackground(round(CARD, dp(context, 26)));
        card.setPadding(dp(context, 20), dp(context, 20), dp(context, 20), dp(context, 20));
        return card;
    }

    static LinearLayout.LayoutParams wide() {
        return new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT);
    }

    static LinearLayout.LayoutParams wide(Context context, float top) {
        LinearLayout.LayoutParams params = wide();
        params.topMargin = dp(context, top);
        return params;
    }

    /** Takes the space that is left in a row. */
    static LinearLayout.LayoutParams stretch() {
        return new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1);
    }

    static void show(View view, boolean visible) {
        view.setVisibility(visible ? View.VISIBLE : View.GONE);
    }

    static int mix(int from, int to, double share) {
        int result = 0xFF;
        for (int shift = 16; shift >= 0; shift -= 8) {
            int a = from >> shift & 0xFF;
            int b = to >> shift & 0xFF;
            result = result << 8 | (int) Math.round(a + (b - a) * share);
        }
        return result;
    }
}
