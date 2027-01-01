package io.github.byzz2077.wizdroid.ui;

import android.content.Context;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.VelocityTracker;
import android.view.View;
import android.view.ViewConfiguration;
import android.view.ViewTreeObserver;
import android.view.animation.PathInterpolator;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import io.github.byzz2077.wizdroid.R;

/** A panel that slides up from the bottom and can be pulled down again. */
final class BottomSheet extends FrameLayout {
    private static final int DURATION = 320;

    private final View scrim;
    private final Panel panel;
    private final LinearLayout contents;
    private final ScrollView scroll;
    private final Runnable onChanged;
    private Runnable onClosed;
    private boolean open;
    private boolean modal;

    /** @param onChanged called whenever the sheet opens or closes */
    BottomSheet(Context context, Runnable onChanged) {
        super(context);
        this.onChanged = onChanged;
        scrim = new View(context);
        scrim.setBackgroundColor(0xAA000000);
        scrim.setAlpha(0);
        scrim.setOnClickListener(view -> close());
        scrim.setVisibility(GONE);
        addView(scrim);

        panel = new Panel(context);
        panel.setId(R.id.sheet);
        panel.setBackground(Ui.round(Ui.SHEET, Ui.dp(context, 32)));
        panel.setClickable(true);
        panel.setVisibility(GONE);
        contents = Ui.column(context);
        int side = Ui.dp(context, 18);
        contents.setPadding(side, Ui.dp(context, 10), side, side);
        scroll = new ScrollView(context);
        scroll.setVerticalScrollBarEnabled(false);
        scroll.setOverScrollMode(OVER_SCROLL_NEVER);
        scroll.addView(contents);
        panel.addView(scroll);
        LayoutParams params = new LayoutParams(
                LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT, Gravity.BOTTOM);
        int margin = Ui.dp(context, 10);
        params.setMargins(margin, Ui.dp(context, 60), margin, margin);
        addView(panel, params);
    }

    boolean isOpen() {
        return open;
    }

    /** Height of the part of the screen that is covered, once the sheet has been laid out. */
    int coveredHeight() {
        return panel.getHeight() + Ui.dp(getContext(), 10);
    }

    /**
     * @param modal darkens the rest of the screen and closes the sheet on a tap there
     * @param onClosed called when this sheet is closed or replaced, or null
     */
    void show(View view, boolean modal, Runnable onClosed) {
        Runnable replaced = this.onClosed;
        this.onClosed = onClosed;
        this.modal = modal;
        if (replaced != null) replaced.run();
        contents.removeAllViews();
        View handle = new View(getContext());
        handle.setBackground(Ui.round(0xFF5A5A65, Ui.dp(getContext(), 3)));
        LinearLayout.LayoutParams params =
                new LinearLayout.LayoutParams(Ui.dp(getContext(), 38), Ui.dp(getContext(), 5));
        params.gravity = Gravity.CENTER_HORIZONTAL;
        params.bottomMargin = Ui.dp(getContext(), 14);
        contents.addView(handle, params);
        contents.addView(view, Ui.wide());
        scroll.scrollTo(0, 0);
        boolean wasOpen = open;
        open = true;
        if (modal) scrim.setVisibility(VISIBLE);
        scrim.setClickable(modal);
        scrim.animate().alpha(modal ? 1 : 0).setDuration(220).withEndAction(null);
        panel.animate().cancel();
        panel.setVisibility(VISIBLE);
        if (!wasOpen) {
            // Starts below the screen.
            panel.setTranslationY(getHeight());
            whenLaidOut(() -> {
                panel.setTranslationY(panel.getHeight() + Ui.dp(getContext(), 30));
                settle();
            });
        } else {
            settle();
        }
        onChanged.run();
    }

    /** Runs once the height of the current contents is known, unless the sheet is closed by then. */
    void whenLaidOut(Runnable action) {
        ViewTreeObserver observer = panel.getViewTreeObserver();
        observer.addOnPreDrawListener(new ViewTreeObserver.OnPreDrawListener() {
            @Override
            public boolean onPreDraw() {
                panel.getViewTreeObserver().removeOnPreDrawListener(this);
                if (open) action.run();
                return true;
            }
        });
        panel.requestLayout();
    }

    private void settle() {
        panel.animate().translationY(0).setDuration(DURATION)
                .setInterpolator(new PathInterpolator(0.22f, 1, 0.36f, 1)).withEndAction(null);
    }

    void close() {
        if (!open) return;
        open = false;
        Runnable closed = onClosed;
        onClosed = null;
        scrim.animate().alpha(0).setDuration(200).withEndAction(() -> scrim.setVisibility(GONE));
        panel.animate().translationY(panel.getHeight() + Ui.dp(getContext(), 30)).setDuration(240)
                .setInterpolator(new PathInterpolator(0.4f, 0, 1, 1))
                .withEndAction(() -> {
                    panel.setVisibility(GONE);
                    contents.removeAllViews();
                });
        if (closed != null) closed.run();
        onChanged.run();
    }

    /** Follows a finger that pulls down while the contents are at the top. */
    private final class Panel extends FrameLayout {
        private final int slop = ViewConfiguration.get(getContext()).getScaledTouchSlop();
        private VelocityTracker velocity;
        private float startX;
        private float startY;
        private boolean pulling;

        Panel(Context context) {
            super(context);
        }

        @Override
        public boolean onInterceptTouchEvent(MotionEvent event) {
            if (event.getActionMasked() == MotionEvent.ACTION_DOWN) {
                startX = event.getRawX();
                startY = event.getRawY();
                pulling = false;
            } else if (event.getActionMasked() == MotionEvent.ACTION_MOVE) {
                float down = event.getRawY() - startY;
                if (down > slop && down > Math.abs(event.getRawX() - startX) && scroll.getScrollY() == 0) {
                    pulling = true;
                    startY = event.getRawY();
                    velocity = VelocityTracker.obtain();
                }
            }
            return pulling;
        }

        @Override
        public boolean onTouchEvent(MotionEvent event) {
            if (!pulling) {
                if (event.getActionMasked() == MotionEvent.ACTION_MOVE) return onInterceptTouchEvent(event);
                return true;
            }
            float offset = Math.max(0, event.getRawY() - startY);
            MotionEvent copy = MotionEvent.obtain(event);
            copy.setLocation(event.getRawX(), event.getRawY());
            velocity.addMovement(copy);
            copy.recycle();
            switch (event.getActionMasked()) {
                case MotionEvent.ACTION_MOVE:
                    setTranslationY(offset);
                    if (modal) scrim.setAlpha(1 - offset / getHeight());
                    break;
                case MotionEvent.ACTION_UP:
                case MotionEvent.ACTION_CANCEL:
                    velocity.computeCurrentVelocity(1000);
                    boolean flung = velocity.getYVelocity() > Ui.dp(getContext(), 700);
                    velocity.recycle();
                    pulling = false;
                    if (flung || offset > getHeight() / 3f) {
                        close();
                    } else {
                        if (modal) scrim.setAlpha(1);
                        settle();
                    }
                    break;
                default:
            }
            return true;
        }
    }
}
