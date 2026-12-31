package io.github.byzz2077.wizdroid.ui;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.view.View;
import android.view.animation.DecelerateInterpolator;

/** A bar that is divided in proportion to a few sizes. */
final class SplitBar extends View {
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path clip = new Path();
    private final int gap;
    private int[] colors = {};
    private float[] shares = {};
    private float[] from = {};
    private float progress = 1;

    SplitBar(Context context) {
        super(context);
        gap = Ui.dp(context, 3);
        setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
    }

    /** Moves the borders to their new places when the number of parts stays the same. */
    void set(int[] colors, long[] sizes) {
        double total = 0;
        for (long size : sizes) total += size;
        float[] next = new float[sizes.length];
        for (int i = 0; i < next.length; i++) next[i] = total == 0 ? 0 : (float) (sizes[i] / total);
        this.colors = colors;
        from = shares.length == next.length ? shares : next;
        shares = next;
        ValueAnimator animator = ValueAnimator.ofFloat(0, 1);
        animator.setDuration(500);
        animator.setInterpolator(new DecelerateInterpolator(2));
        animator.addUpdateListener(animation -> {
            progress = (float) animation.getAnimatedValue();
            invalidate();
        });
        animator.start();
    }

    @Override
    protected void onDraw(Canvas canvas) {
        int parts = 0;
        for (float share : shares) if (share > 0) parts++;
        float width = getWidth() - gap * Math.max(0, parts - 1);
        clip.reset();
        clip.addRoundRect(0, 0, getWidth(), getHeight(), getHeight() / 2f, getHeight() / 2f, Path.Direction.CW);
        canvas.clipPath(clip);
        float x = 0;
        for (int i = 0; i < shares.length; i++) {
            if (shares[i] <= 0) continue;
            float part = width * (from[i] + (shares[i] - from[i]) * progress);
            paint.setColor(colors[i]);
            canvas.drawRect(x, 0, x + part, getHeight(), paint);
            x += part + gap;
        }
    }
}
