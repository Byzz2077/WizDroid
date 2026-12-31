package io.github.byzz2077.wizdroid.scan;

import android.Manifest;
import android.app.Activity;
import android.app.AppOpsManager;
import android.app.usage.StorageStats;
import android.app.usage.StorageStatsManager;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.os.Build;
import android.os.Environment;
import android.os.Process;
import android.os.StatFs;
import android.os.storage.StorageManager;
import android.provider.Settings;
import io.github.byzz2077.wizdroid.core.StorageTree;
import java.io.IOException;

/** What the app asks Android for: the two permissions, and the figures they unlock. */
public final class Platform {
    /** Size of one app, in bytes. */
    public static final class AppSize {
        public final long code;
        /** Everything the app has stored, cache included. */
        public final long data;
        public final long cache;

        AppSize(long code, long data, long cache) {
            this.code = code;
            this.data = data;
            this.cache = cache;
        }
    }

    private Platform() {}

    public static boolean canReadFiles() {
        return Environment.isExternalStorageManager();
    }

    public static Intent readFilesSettings(Context context) {
        return new Intent(Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION, self(context));
    }

    public static boolean canReadAppSizes(Context context) {
        int mode = context.getSystemService(AppOpsManager.class).unsafeCheckOpNoThrow(
                AppOpsManager.OPSTR_GET_USAGE_STATS, Process.myUid(), context.getPackageName());
        return mode == AppOpsManager.MODE_ALLOWED;
    }

    public static Intent appSizesSettings(Context context) {
        Intent direct = new Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS, self(context));
        return direct.resolveActivity(context.getPackageManager()) != null
                ? direct : new Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS);
    }

    /**
     * Android's own dialog for clearing the cache of every app at once, to be started for a result.
     * Null on devices that do not have it.
     */
    public static Intent clearAllCaches(Context context) {
        Intent intent = new Intent(StorageManager.ACTION_CLEAR_APP_CACHE);
        return intent.resolveActivity(context.getPackageManager()) == null ? null : intent;
    }

    /** Notifications need the user's permission since Android 13. */
    public static void askForNotifications(Activity activity) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return;
        String permission = Manifest.permission.POST_NOTIFICATIONS;
        if (activity.checkSelfPermission(permission) != PackageManager.PERMISSION_GRANTED) {
            activity.requestPermissions(new String[] {permission}, 0);
        }
    }

    private static Uri self(Context context) {
        return Uri.fromParts("package", context.getPackageName(), null);
    }

    public static StorageTree.Capacity capacity(Context context) {
        StatFs data = new StatFs(Environment.getDataDirectory().getPath());
        long device = data.getTotalBytes();
        try {
            device = context.getSystemService(StorageStatsManager.class)
                    .getTotalBytes(StorageManager.UUID_DEFAULT);
        } catch (IOException ignored) {
            // The data partition alone is a usable lower bound.
        }
        return new StorageTree.Capacity(device, data.getTotalBytes(), data.getAvailableBytes());
    }

    /** Returns null when the app is gone or its size is not available. */
    public static AppSize appSize(Context context, String packageName) {
        try {
            StorageStats stats = context.getSystemService(StorageStatsManager.class).queryStatsForPackage(
                    StorageManager.UUID_DEFAULT, packageName, Process.myUserHandle());
            return new AppSize(stats.getAppBytes(), stats.getDataBytes(), stats.getCacheBytes());
        } catch (PackageManager.NameNotFoundException | IOException | SecurityException e) {
            return null;
        }
    }
}
