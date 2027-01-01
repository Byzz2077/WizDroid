package io.github.byzz2077.wizdroid.core;

import java.util.Locale;

/** Formats sizes in decimal units, the way Android's own storage settings do. */
public final class Sizes {
    private static final String[] UNITS = {"B", "kB", "MB", "GB", "TB"};

    private Sizes() {}

    public static String format(long bytes) {
        return format(bytes, Locale.getDefault());
    }

    static String format(long bytes, Locale locale) {
        double value = bytes;
        int unit = 0;
        while (value >= 999.5 && unit < UNITS.length - 1) {
            value /= 1000;
            unit++;
        }
        boolean whole = unit == 0 || value >= 99.95;
        return String.format(locale, whole ? "%.0f %s" : "%.1f %s", value, UNITS[unit]);
    }

    /** With a sign, for something that grew or shrank. */
    public static String change(long bytes) {
        return (bytes < 0 ? "\u2212" : "+") + format(Math.abs(bytes));
    }

    public static String percent(long part, long whole) {
        double value = whole <= 0 ? 0 : 100.0 * part / whole;
        if (part > 0 && value < 0.1) return String.format(Locale.getDefault(), "< %.1f %%", 0.1);
        return String.format(Locale.getDefault(), "%.1f %%", value);
    }
}
