package io.github.byzz2077.wizdroid.ui;

import android.content.Context;
import android.text.format.DateUtils;

/** Formats moments in the past, given in seconds since 1970. */
final class Dates {
    private Dates() {}

    /** The time for today, otherwise the day. */
    static String since(Context context, long seconds) {
        long time = seconds * 1000;
        return DateUtils.formatDateTime(context, time, DateUtils.isToday(time) ? DateUtils.FORMAT_SHOW_TIME
                : DateUtils.FORMAT_SHOW_DATE | DateUtils.FORMAT_ABBREV_MONTH | DateUtils.FORMAT_NO_YEAR);
    }

    /** As short as possible, for the axis of a chart. */
    static String axis(Context context, long seconds, boolean sameDay) {
        return sameDay ? DateUtils.formatDateTime(context, seconds * 1000, DateUtils.FORMAT_SHOW_TIME)
                : DateUtils.formatDateTime(context, seconds * 1000, DateUtils.FORMAT_SHOW_DATE
                        | DateUtils.FORMAT_NUMERIC_DATE | DateUtils.FORMAT_NO_YEAR);
    }
}
