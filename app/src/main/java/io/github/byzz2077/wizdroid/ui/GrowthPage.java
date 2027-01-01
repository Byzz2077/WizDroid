package io.github.byzz2077.wizdroid.ui;

import android.content.Context;
import android.view.Gravity;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;
import io.github.byzz2077.wizdroid.R;
import io.github.byzz2077.wizdroid.core.Growth;
import io.github.byzz2077.wizdroid.core.Node;
import io.github.byzz2077.wizdroid.core.Sizes;
import io.github.byzz2077.wizdroid.core.Snapshot;
import java.util.ArrayList;
import java.util.List;

/** Shows what has changed since an earlier scan. */
final class GrowthPage {
    private static final int[] RANGES = {R.string.last_scan, R.string.days_7, R.string.days_30};
    private static final int[] RANGE_IDS = {R.id.range_last, R.id.range_7, R.id.range_30};
    private static final int[] RANGE_DAYS = {0, 7, 30};
    private static final int MAX_BARS = 7;
    private static final int MAX_ROWS = 100;
    private static final long DAY = 24 * 60 * 60;

    private final MainActivity host;
    final ListScreen screen;
    private final TextView[] pills = new TextView[RANGES.length];
    private int range = 1;
    /** The bar whose value is shown, or -1 for the latest. */
    private int bar = -1;
    private Growth growth;

    GrowthPage(MainActivity host) {
        this.host = host;
        screen = new ListScreen(host);
        screen.bar.button(R.id.menu, R.drawable.ic_more, R.string.menu, host::showMenu);
        LinearLayout row = Ui.row(host);
        row.setPadding(Ui.dp(host, 16), 0, Ui.dp(host, 16), Ui.dp(host, 12));
        for (int i = 0; i < RANGES.length; i++) {
            int index = i;
            pills[i] = Ui.pill(host, host.getString(RANGES[i]), () -> {
                range = index;
                bar = -1;
                changed();
                host.rangeChanged();
                show(false);
            });
            pills[i].setId(RANGE_IDS[i]);
            LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
            params.rightMargin = Ui.dp(host, 8);
            row.addView(pills[i], params);
        }
        screen.controls.addView(row, Ui.wide());
    }

    /** The tree or the range has changed, so the comparison has to be made again. */
    void changed() {
        growth = null;
    }

    /** The comparison for the chosen range, or null after the very first scan. */
    Growth growth() {
        if (growth == null) {
            Snapshot before = before();
            if (before != null) growth = new Growth(before, host.tree());
        }
        return growth;
    }

    /** The scan to compare with: the last one from before the range, or else the oldest there is. */
    private Snapshot before() {
        List<Snapshot> history = host.history();
        int earlier = history.size() - 1;
        if (earlier < 1) return null;
        if (range == 0) return history.get(earlier - 1);
        long start = history.get(earlier).time - RANGE_DAYS[range] * DAY;
        Snapshot best = history.get(0);
        for (int i = 0; i < earlier; i++) if (history.get(i).time <= start) best = history.get(i);
        return best;
    }

    void show(boolean keepPosition) {
        for (int i = 0; i < pills.length; i++) Ui.choose(pills[i], i == range, Ui.RAISED);
        Growth growth = growth();
        List<Object> contents = new ArrayList<>();
        if (growth == null) {
            screen.bar.set(host.getString(R.string.what_grew), null, null);
            contents.add(ListScreen.empty(host, R.string.no_history));
            screen.show(contents, keepPosition);
            return;
        }
        screen.bar.set(host.getString(R.string.what_grew), host.getString(R.string.since,
                Dates.since(host, growth.before.time)), null);
        contents.add(ListScreen.spaced(chart(growth), 0, 14));
        List<Row> rows = new ArrayList<>();
        // The list has what shrank at its end, so a long one keeps both ends.
        int count = growth.changes.size();
        for (int i = 0; i < count; i++) {
            if (count > MAX_ROWS && i >= MAX_ROWS - 20 && i < count - 20) continue;
            rows.add(row(growth.changes.get(i)));
        }
        if (rows.isEmpty()) {
            contents.add(ListScreen.empty(host, R.string.nothing_changed));
        } else {
            contents.add(ListScreen.note(host, host.getString(R.string.growth_hint)));
            contents.addAll(Row.card(rows));
        }
        screen.show(contents, keepPosition);
    }

    private Row row(Growth.Change change) {
        Node node = change.node;
        String detail = node.kind == Node.Kind.APP
                ? host.getString(R.string.in_total, Sizes.format(node.size))
                : node.kind == Node.Kind.FOLDER ? Text.location(host, node) : host.getString(R.string.not_visible);
        Row row = Row.of(node, detail, Sizes.change(change.bytes)).click(() -> host.showGrowth(node));
        row.valueColor = change.bytes > 0 ? Ui.UP : Ui.DOWN;
        return row;
    }

    private View chart(Growth growth) {
        List<long[]> points = points(growth);
        int chosen = bar < 0 || bar >= points.size() ? points.size() - 1 : bar;
        LinearLayout card = Ui.card(host);
        TextView total = Ui.text(host, 42, Ui.INK, Ui.BOLD);
        total.setIncludeFontPadding(false);
        total.setText(Sizes.change(growth.total));
        card.addView(total, Ui.wide());
        TextView value = Ui.text(host, 14, Ui.DIM, Ui.REGULAR);
        value.setText(host.getString(R.string.used_on, chosen == points.size() - 1
                ? host.getString(R.string.now) : Dates.since(host, points.get(chosen)[0]),
                Sizes.format(points.get(chosen)[1])));
        card.addView(value, Ui.wide(host, 4));

        long low = Long.MAX_VALUE;
        long high = Long.MIN_VALUE;
        for (long[] point : points) {
            low = Math.min(low, point[1]);
            high = Math.max(high, point[1]);
        }
        // Not from zero, or a week would look the same every day.
        double floor = low - Math.max(1, high - low) * 0.35;
        boolean sameDay = points.get(points.size() - 1)[0] - points.get(0)[0] < DAY;
        LinearLayout bars = Ui.row(host);
        for (int i = 0; i < points.size(); i++) {
            int index = i;
            double height = high == low ? 0.6 : (points.get(i)[1] - floor) / (high - floor);
            boolean last = i == points.size() - 1;
            View view = bar(host, (float) (24 + 92 * height), i == chosen,
                    last ? host.getString(R.string.now) : Dates.axis(host, points.get(i)[0], sameDay));
            view.setOnClickListener(tapped -> {
                bar = index;
                show(true);
            });
            bars.addView(view, new LinearLayout.LayoutParams(0, Ui.dp(host, 158), 1));
        }
        card.addView(bars, Ui.wide(host, 8));
        return card;
    }

    /** Time and used space of a few scans, spread over the range, ending with the present. */
    private List<long[]> points(Growth growth) {
        List<long[]> all = new ArrayList<>();
        List<Snapshot> history = host.history();
        for (int i = 0; i < history.size() - 1; i++) {
            Snapshot snapshot = history.get(i);
            if (snapshot.time >= growth.before.time) all.add(new long[] {snapshot.time, snapshot.used});
        }
        all.add(new long[] {history.get(history.size() - 1).time, host.tree().used()});
        if (all.size() <= MAX_BARS) return all;
        List<long[]> some = new ArrayList<>();
        for (int i = 0; i < MAX_BARS; i++) some.add(all.get(i * (all.size() - 1) / (MAX_BARS - 1)));
        return some;
    }

    private static View bar(Context context, float height, boolean chosen, String label) {
        LinearLayout column = Ui.column(context);
        column.setGravity(Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL);
        View bar = new View(context);
        bar.setBackground(Ui.round(chosen ? Ui.BLUE : Ui.CONTROL, Ui.dp(context, 9)));
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(
                Ui.dp(context, 34), Ui.dp(context, height));
        params.setMargins(Ui.dp(context, 3), 0, Ui.dp(context, 3), Ui.dp(context, 8));
        column.addView(bar, params);
        TextView text = Ui.text(context, 12, chosen ? Ui.INK : Ui.DIM, Ui.REGULAR);
        text.setText(label);
        column.addView(text, new LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT));
        return column;
    }
}
