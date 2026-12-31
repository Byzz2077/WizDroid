package io.github.byzz2077.wizdroid.scan;

import android.content.Context;
import android.content.SharedPreferences;
import io.github.byzz2077.wizdroid.core.FileQuery;
import io.github.byzz2077.wizdroid.core.FileType;

/** The saved filter that the daily scan checks. */
public final class Watch {
    /** Tell the user once the matching files take more than this. */
    public static final long LIMIT = 5_000_000_000L;
    private static final long DAY = 24 * 60 * 60;

    private Watch() {}

    private static SharedPreferences preferences(Context context) {
        return context.getSharedPreferences("watch", Context.MODE_PRIVATE);
    }

    public static boolean isOn(Context context) {
        return preferences(context).getBoolean("on", false);
    }

    /** @param maxAgeDays how old files have to be, in days, because a fixed date would go stale */
    public static void save(Context context, FileQuery query, int maxAgeDays) {
        StringBuilder types = new StringBuilder();
        for (FileType type : query.types) types.append(type.name()).append(' ');
        preferences(context).edit().putBoolean("on", true).putString("types", types.toString())
                .putLong("size", query.minSize).putInt("days", maxAgeDays).apply();
    }

    public static void turnOff(Context context) {
        preferences(context).edit().putBoolean("on", false).apply();
    }

    static FileQuery load(Context context, long now) {
        SharedPreferences saved = preferences(context);
        FileQuery query = new FileQuery();
        for (FileType type : FileType.values()) {
            if ((" " + saved.getString("types", "")).contains(" " + type.name() + " ")) query.types.add(type);
        }
        query.minSize = saved.getLong("size", 0);
        int days = saved.getInt("days", 0);
        query.modifiedBefore = days == 0 ? 0 : now - days * DAY;
        return query;
    }
}
