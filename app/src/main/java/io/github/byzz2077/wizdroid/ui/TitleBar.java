package io.github.byzz2077.wizdroid.ui;

import android.content.Context;
import android.view.Gravity;
import android.view.View;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import io.github.byzz2077.wizdroid.R;

/** A large title with a line below it, a way back, and buttons on the right. */
final class TitleBar extends LinearLayout {
    private final ImageView back;
    private final TextView title;
    private final TextView detail;
    private Runnable onBack;

    TitleBar(Context context) {
        super(context);
        setGravity(Gravity.CENTER_VERTICAL);
        setMinimumHeight(Ui.dp(context, 82));
        back = Ui.iconButton(context, R.drawable.ic_back, R.string.back, () -> onBack.run());
        back.setId(R.id.back);
        addView(back);
        LinearLayout texts = Ui.column(context);
        title = Ui.text(context, 30, Ui.INK, Ui.BOLD);
        title.setId(R.id.title);
        title.setLetterSpacing(-0.015f);
        title.setIncludeFontPadding(false);
        detail = Ui.text(context, 14, Ui.DIM, Ui.REGULAR);
        detail.setId(R.id.subtitle);
        texts.addView(title, Ui.wide());
        texts.addView(detail, Ui.wide(context, 3));
        addView(texts, Ui.stretch());
    }

    TitleBar button(int id, int icon, int description, Runnable action) {
        View button = Ui.iconButton(getContext(), icon, description, action);
        button.setId(id);
        addView(button);
        return this;
    }

    /** @param onBack null when there is nothing to go back to */
    void set(CharSequence title, CharSequence detail, Runnable onBack) {
        this.title.setText(title);
        this.detail.setText(detail);
        Ui.show(this.detail, detail != null && detail.length() > 0);
        this.onBack = onBack;
        Ui.show(back, onBack != null);
        setPadding(Ui.dp(getContext(), onBack == null ? 24 : 8), 0, Ui.dp(getContext(), 8), 0);
    }
}
