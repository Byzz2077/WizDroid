package io.github.byzz2077.wizdroid.ui;

import android.app.Activity;
import android.os.Build;
import android.window.OnBackInvokedCallback;
import android.window.OnBackInvokedDispatcher;

/**
 * Takes over the back gesture while there is somewhere to go back to inside the app. The rest of the
 * time Android handles it, which keeps the preview of the home screen working.
 */
final class BackHandler {
    private final Activity activity;
    private final Runnable action;
    private Object callback;

    BackHandler(Activity activity, Runnable action) {
        this.activity = activity;
        this.action = action;
    }

    void setEnabled(boolean enabled) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU || enabled == (callback != null)) return;
        OnBackInvokedDispatcher dispatcher = activity.getOnBackInvokedDispatcher();
        if (enabled) {
            OnBackInvokedCallback added = action::run;
            dispatcher.registerOnBackInvokedCallback(OnBackInvokedDispatcher.PRIORITY_DEFAULT, added);
            callback = added;
        } else {
            dispatcher.unregisterOnBackInvokedCallback((OnBackInvokedCallback) callback);
            callback = null;
        }
    }
}
