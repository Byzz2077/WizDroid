package io.github.byzz2077.wizdroid.ui;

import android.content.res.ColorStateList;
import android.widget.LinearLayout;
import android.widget.SeekBar;
import android.widget.TextView;
import io.github.byzz2077.wizdroid.R;
import io.github.byzz2077.wizdroid.core.FileQuery;
import io.github.byzz2077.wizdroid.core.FileType;
import io.github.byzz2077.wizdroid.core.Node;
import io.github.byzz2077.wizdroid.core.Sizes;
import io.github.byzz2077.wizdroid.scan.Watch;
import java.util.List;
import java.util.function.IntConsumer;
import java.util.function.IntFunction;

/** Lets the user combine conditions and shows at once how many files meet them. */
final class FilterSheet extends LinearLayout {
    private final MainActivity host;
    private final Filter filter;
    private final TextView show;
    private final RowView watch;
    private int query;

    FilterSheet(MainActivity host, Filter filter, Runnable onShow) {
        super(host);
        this.host = host;
        this.filter = filter;
        setOrientation(VERTICAL);
        addView(Sheets.heading(host, host.getString(R.string.filter_files)), Ui.wide());

        FlowLayout types = new FlowLayout(host, Ui.dp(host, 8));
        for (FileType type : FileType.values()) {
            if (!type.isFile()) continue;
            TextView[] pill = new TextView[1];
            pill[0] = Ui.pill(host, Text.type(host, type), () -> {
                boolean on = !filter.query.types.contains(type);
                if (on) filter.query.types.add(type); else filter.query.types.remove(type);
                Ui.choose(pill[0], on, Ui.CONTROL);
                count();
            });
            Ui.choose(pill[0], filter.query.types.contains(type), Ui.CONTROL);
            types.addView(pill[0]);
        }
        addView(types, Ui.wide(host, 12));

        addSlider(R.id.size_slider, R.string.larger_than, Filter.SIZES.length, filter.size, step -> step == 0
                ? host.getString(R.string.any_size) : Sizes.format(Filter.SIZES[step]), step -> filter.size = step);
        addSlider(R.id.age_slider, R.string.older_than, Filter.DAYS.length, filter.age,
                step -> host.getString(Filter.AGE_NAMES[step]), step -> filter.age = step);

        watch = new RowView(host, Ui.SHEET);
        watch.setId(R.id.watch);
        bindWatch();
        addView(watch, Ui.wide(host, 6));

        TextView reset = Ui.button(host, host.getString(R.string.reset), Ui.CONTROL, Ui.INK, () -> {
            filter.clear();
            host.sheet().show(new FilterSheet(host, filter, onShow), true, null);
        });
        // Buttons get their width from their label, so this one starts with about the longest it can have.
        String widest = host.getString(R.string.show_matches, 9999, Sizes.format(99_900_000_000L));
        show = Ui.button(host, widest, Ui.BLUE, Ui.ON_BLUE, () -> {
            host.sheet().close();
            onShow.run();
        });
        show.setId(R.id.show_matches);
        addView(Sheets.buttons(host, reset, show), Ui.wide(host, 12));
        count();
    }

    private void addSlider(int id, int label, int steps, int step, IntFunction<String> name, IntConsumer set) {
        LinearLayout head = Ui.row(host);
        TextView title = Ui.text(host, 15, Ui.INK, Ui.BOLD);
        title.setText(label);
        head.addView(title, Ui.stretch());
        TextView value = Ui.text(host, 15, Ui.SKY, Ui.BOLD);
        value.setText(name.apply(step));
        head.addView(value);
        addView(head, Ui.wide(host, 18));

        SeekBar slider = new SeekBar(host);
        slider.setId(id);
        slider.setContentDescription(host.getString(label));
        slider.setMax(steps - 1);
        slider.setProgress(step);
        slider.setThumbTintList(ColorStateList.valueOf(0xFFFFFFFF));
        slider.setProgressTintList(ColorStateList.valueOf(Ui.BLUE));
        slider.setProgressBackgroundTintList(ColorStateList.valueOf(0xFF77777F));
        slider.setMinimumHeight(Ui.dp(host, 44));
        slider.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override
            public void onProgressChanged(SeekBar bar, int progress, boolean byUser) {
                set.accept(progress);
                value.setText(name.apply(progress));
                count();
            }

            @Override
            public void onStartTrackingTouch(SeekBar bar) {}

            @Override
            public void onStopTrackingTouch(SeekBar bar) {}
        });
        addView(slider, Ui.wide());
    }

    private void bindWatch() {
        boolean on = Watch.isOn(host);
        Row row = Row.of(R.drawable.ic_bell, 0xFF3F74CC, host.getString(R.string.watch),
                host.getString(R.string.watch_detail, Sizes.format(Watch.LIMIT)), null).click(() -> {
                    if (on) Watch.turnOff(host); else host.startWatching(filter);
                    bindWatch();
                });
        row.first = true;
        row.last = true;
        row.check = on ? Row.Check.ON : Row.Check.OFF;
        watch.bind(row);
    }

    private void count() {
        FileQuery wanted = filter.query().copy();
        int current = ++query;
        host.query(wanted, (List<Node> found) -> {
            if (current != query) return;
            show.setText(host.getString(R.string.show_matches, found.size(),
                    Sizes.format(FileQuery.totalSize(found))));
        });
    }
}
