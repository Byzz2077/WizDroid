package io.github.byzz2077.wizdroid.ui;

import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.drawable.GradientDrawable;
import android.view.Gravity;
import android.view.View;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import io.github.byzz2077.wizdroid.R;

/** Draws a {@link Row}. */
final class RowView extends LinearLayout {
    private final NodeIcon icon;
    private final LinearLayout texts;
    private final TextView title;
    private final TextView detail;
    private final TextView value;
    private final Meter meter;
    private final ImageView check;
    private final Paint line = new Paint();
    private final int base;
    private boolean divided;

    /** @param base colour of the card, which differs between a screen and a sheet */
    RowView(Context context, int base) {
        super(context);
        this.base = base;
        setGravity(Gravity.CENTER_VERTICAL);
        setWillNotDraw(false);
        line.setColor(Ui.LINE);
        icon = new NodeIcon(context);
        addView(icon, new LayoutParams(dp(44), dp(44)));
        texts = Ui.column(context);
        title = Ui.text(context, 16, Ui.INK, Ui.MEDIUM);
        title.setId(R.id.name);
        detail = Ui.text(context, 13, Ui.DIM, Ui.REGULAR);
        meter = new Meter(context);
        texts.addView(title, Ui.wide());
        texts.addView(detail, Ui.wide());
        LayoutParams bar = new LayoutParams(LayoutParams.MATCH_PARENT, dp(4));
        bar.topMargin = dp(6);
        texts.addView(meter, bar);
        LayoutParams middle = Ui.stretch();
        middle.leftMargin = dp(14);
        addView(texts, middle);
        value = Ui.text(context, 15, Ui.SKY, Ui.BOLD);
        LayoutParams right = new LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT);
        right.leftMargin = dp(12);
        addView(value, right);
        check = Ui.icon(context, R.drawable.ic_check, 0xFFFFFFFF);
        check.setPadding(dp(16), dp(13), dp(16), dp(13));
        addView(check, new LayoutParams(dp(58), dp(52)));
    }

    private int dp(float value) {
        return Ui.dp(getContext(), value);
    }

    void bind(Row row) {
        Ui.show(icon, !row.sub);
        if (row.node != null && !row.sub) icon.show(row.node);
        else if (row.symbol != 0) icon.show(row.symbol, row.symbolColor);
        title.setText(row.title);
        title.setTextColor(row.titleColor);
        title.setTextSize(row.sub ? 14 : 16);
        detail.setText(row.detail);
        Ui.show(detail, row.detail != null && row.detail.length() > 0);
        value.setText(row.value);
        value.setTextColor(row.valueColor);
        value.setTextSize(row.sub ? 13 : 15);
        Ui.show(value, row.value != null);
        Ui.show(meter, row.share >= 0);
        meter.set(row.share, row.shareColor);
        bindCheck(row);
        boolean circle = row.check != Row.Check.NONE;
        setPadding(dp(row.sub ? 60 : 16), dp(row.sub ? 0 : 11), circle ? 0 : dp(18), dp(row.sub ? 0 : 11));
        setMinimumHeight(dp(row.sub ? 50 : 66));
        divided = !row.first;
        setBackground(background(row));
        setSelected(row.selected);
        setOnClickListener(row.onClick == null ? null : view -> row.onClick.run());
        setClickable(row.onClick != null);
        setOnLongClickListener(row.onHold == null ? null : view -> {
            row.onHold.run();
            return true;
        });
        setLongClickable(row.onHold != null);
    }

    private void bindCheck(Row row) {
        Ui.show(check, row.check != Row.Check.NONE);
        if (row.check == Row.Check.NONE) return;
        boolean on = row.check == Row.Check.ON;
        GradientDrawable circle = Ui.round(on ? Ui.BLUE : 0, dp(13));
        if (!on) circle.setStroke(dp(2), 0xFF55555F);
        android.graphics.drawable.InsetDrawable centred =
                new android.graphics.drawable.InsetDrawable(circle, dp(16), dp(13), dp(16), dp(13));
        check.setBackground(centred);
        int padding = dp(5);
        check.setPadding(dp(16) + padding, dp(13) + padding, dp(16) + padding, dp(13) + padding);
        check.setImageTintList(ColorStateList.valueOf(on ? 0xFFFFFFFF : 0));
        check.setContentDescription(getContext().getString(on ? R.string.selected : R.string.not_selected));
        Runnable action = row.onCheck;
        check.setOnClickListener(action == null ? null : view -> action.run());
        check.setClickable(action != null);
    }

    private android.graphics.drawable.Drawable background(Row row) {
        float radius = dp(26);
        float top = row.first ? radius : 0;
        float bottom = row.last ? radius : 0;
        GradientDrawable shape = Ui.round(row.selected ? 0xFF14233D : base, 0);
        shape.setCornerRadii(new float[] {top, top, top, top, bottom, bottom, bottom, bottom});
        return row.onClick == null && row.onHold == null ? shape : Ui.touchable(shape);
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        if (divided) canvas.drawRect(dp(74), 0, getWidth() - dp(18), Math.max(1, dp(0.8f)), line);
    }

    /** The thin bar under the text. */
    private static final class Meter extends View {
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private float share;
        private int color;

        Meter(Context context) {
            super(context);
        }

        void set(float share, int color) {
            this.share = Math.min(1, share);
            this.color = color;
            invalidate();
        }

        @Override
        protected void onDraw(Canvas canvas) {
            float radius = getHeight() / 2f;
            paint.setColor(Ui.RAISED);
            canvas.drawRoundRect(0, 0, getWidth(), getHeight(), radius, radius, paint);
            if (share <= 0) return;
            paint.setColor(color);
            canvas.drawRoundRect(0, 0, Math.max(getHeight(), getWidth() * share), getHeight(), radius, radius, paint);
        }
    }
}
