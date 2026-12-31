package io.github.byzz2077.wizdroid.scan;

import android.content.Context;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;
import io.github.byzz2077.wizdroid.core.StorageTree;

/**
 * Holds the latest scan for as long as the process lives, so that leaving the app and coming back
 * does not start over. Main thread only, except where noted.
 */
public final class ScanStore {
    private static final String TAG = "WizDroid";
    private static final ScanStore INSTANCE = new ScanStore();

    private final Handler main = new Handler(Looper.getMainLooper());
    private StorageTree tree;
    private PhoneScanner running;
    private boolean failed;
    private Runnable listener;

    private ScanStore() {}

    public static ScanStore get() {
        return INSTANCE;
    }

    /** Changes to the tree and reads from other threads must both hold the tree's own lock. */
    public StorageTree tree() {
        return tree;
    }

    public boolean isScanning() {
        return running != null;
    }

    public boolean hasFailed() {
        return failed;
    }

    public long filesSoFar() {
        return running == null ? 0 : running.files.files.get();
    }

    public long bytesSoFar() {
        return running == null ? 0 : running.files.bytes.get();
    }

    /** Called whenever a scan starts or ends. A new listener takes the place of the one before. */
    public void setListener(Runnable listener) {
        this.listener = listener;
    }

    /** Does nothing when another listener has taken over already. */
    public void removeListener(Runnable listener) {
        if (this.listener == listener) this.listener = null;
    }

    public void start(Context context) {
        if (running != null) return;
        PhoneScanner scanner = new PhoneScanner(context);
        running = scanner;
        failed = false;
        notifyListener();
        new Thread(() -> {
            StorageTree result = null;
            long started = System.nanoTime();
            try {
                result = scanner.scan();
                Log.i(TAG, "Scanned " + scanner.files.files.get() + " files in "
                        + (System.nanoTime() - started) / 1_000_000 + " ms");
            } catch (InterruptedException | RuntimeException e) {
                Log.e(TAG, "Scan failed", e);
            }
            StorageTree finished = result;
            main.post(() -> {
                running = null;
                failed = finished == null;
                if (finished != null) tree = finished;
                notifyListener();
            });
        }, "scan").start();
    }

    private void notifyListener() {
        if (listener != null) listener.run();
    }
}
