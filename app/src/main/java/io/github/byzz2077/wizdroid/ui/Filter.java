package io.github.byzz2077.wizdroid.ui;

import io.github.byzz2077.wizdroid.R;
import io.github.byzz2077.wizdroid.core.FileQuery;

/** The conditions chosen on the filter sheet, as steps that a slider can be set to. */
final class Filter {
    static final long[] SIZES = {0, 10_000_000, 50_000_000, 100_000_000, 250_000_000, 500_000_000,
        1_000_000_000, 2_000_000_000};
    static final int[] DAYS = {0, 30, 90, 180, 365, 730};
    static final int[] AGE_NAMES = {R.string.any_age, R.string.age_1_month, R.string.age_3_months,
        R.string.age_6_months, R.string.age_1_year, R.string.age_2_years};

    final FileQuery query = new FileQuery();
    int size;
    int age;

    /** The query with the current steps applied. */
    FileQuery query() {
        query.minSize = SIZES[size];
        query.modifiedBefore = age == 0 ? 0
                : System.currentTimeMillis() / 1000 - DAYS[age] * 24L * 60 * 60;
        return query;
    }

    void clear() {
        query.types.clear();
        query.name = "";
        size = 0;
        age = 0;
    }
}
