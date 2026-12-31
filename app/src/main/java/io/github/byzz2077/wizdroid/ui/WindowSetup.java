package io.github.byzz2077.wizdroid.ui;

import android.graphics.Insets;
import android.view.View;
import android.view.Window;
import android.view.WindowInsets;
import java.util.function.Consumer;

/** Lets the background run under the system bars while the content stays clear of them. */
final class WindowSetup {
    private WindowSetup() {}

    /** @param onKeyboard told whether the keyboard is open */
    static void drawBehindSystemBars(Window window, View root, Consumer<Boolean> onKeyboard) {
        window.setDecorFitsSystemWindows(false);
        root.setOnApplyWindowInsetsListener((view, insets) -> {
            Insets bars = insets.getInsets(WindowInsets.Type.systemBars()
                    | WindowInsets.Type.displayCutout() | WindowInsets.Type.ime());
            view.setPadding(bars.left, bars.top, bars.right, bars.bottom);
            onKeyboard.accept(insets.isVisible(WindowInsets.Type.ime()));
            return WindowInsets.CONSUMED;
        });
    }
}
