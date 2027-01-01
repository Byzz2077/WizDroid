package io.github.byzz2077.wizdroid.ui;

import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.TextView;
import io.github.byzz2077.wizdroid.BuildConfig;
import io.github.byzz2077.wizdroid.R;
import io.github.byzz2077.wizdroid.core.FileQuery;
import io.github.byzz2077.wizdroid.core.FileType;
import io.github.byzz2077.wizdroid.core.Growth;
import io.github.byzz2077.wizdroid.core.Node;
import io.github.byzz2077.wizdroid.core.Sizes;
import java.util.Collection;
import java.util.Collections;

/** The contents of the smaller bottom sheets. */
final class Sheets {
    private Sheets() {}

    static TextView heading(Context context, CharSequence text) {
        TextView heading = Ui.text(context, 21, Ui.INK, Ui.BOLD);
        heading.setSingleLine(false);
        heading.setText(text);
        return heading;
    }

    /** Buttons next to each other that share the width according to the length of their labels. */
    static LinearLayout buttons(Context context, TextView... buttons) {
        LinearLayout row = Ui.row(context);
        for (TextView button : buttons) {
            button.measure(View.MeasureSpec.UNSPECIFIED, View.MeasureSpec.UNSPECIFIED);
            LinearLayout.LayoutParams params =
                    new LinearLayout.LayoutParams(0, Ui.dp(context, 52), button.getMeasuredWidth());
            if (row.getChildCount() > 0) params.leftMargin = Ui.dp(context, 9);
            row.addView(button, params);
            Fonts.shrinkToFit(button);
        }
        return row;
    }

    private static TextView action(Context context, int id, int label, int background, int color, Runnable run) {
        TextView button = Ui.button(context, context.getString(label), background, color, run);
        button.setTextSize(15);
        button.setId(id);
        return button;
    }

    /** Name, size, what it is made of, and what can be done with it. */
    static View details(MainActivity host, Node node) {
        Node app = node.owningApp();
        // Parts of an app are shown as the app, while its media files are files of their own.
        Node shown = node.kind == Node.Kind.APP_PART ? app : node;
        LinearLayout view = Ui.column(host);
        LinearLayout top = Ui.row(host);
        NodeIcon icon = new NodeIcon(host);
        icon.show(shown);
        top.addView(icon, new LinearLayout.LayoutParams(Ui.dp(host, 48), Ui.dp(host, 48)));
        LinearLayout texts = Ui.column(host);
        TextView name = Ui.text(host, 18, Ui.INK, Ui.BOLD);
        name.setId(R.id.detail_name);
        name.setText(shown.name);
        name.setSelected(true);
        texts.addView(name, Ui.wide());
        TextView detail = Ui.text(host, 14, 0xFFB6B6C0, Ui.REGULAR);
        detail.setText(shown.kind == Node.Kind.FILE ? Text.fileDetail(host, shown)
                : Text.shareAndCount(host, shown, host.tree().capacity.device));
        texts.addView(detail, Ui.wide());
        LinearLayout.LayoutParams middle = Ui.stretch();
        middle.setMargins(Ui.dp(host, 13), 0, Ui.dp(host, 10), 0);
        top.addView(texts, middle);
        TextView size = Ui.text(host, 20, Ui.SKY, Ui.BOLD);
        size.setText(Sizes.format(shown.size));
        top.addView(size);
        view.addView(top, Ui.wide());

        if (shown.kind == Node.Kind.APP) addParts(host, view, shown);
        String about = Text.about(host, shown);
        if (about != null) {
            TextView text = Ui.paragraph(host, 0);
            text.setText(about);
            view.addView(text, Ui.wide(host, 12));
        }
        Growth growth = host.growth();
        long change = growth == null || shown.kind == Node.Kind.FILE || shown.type == FileType.FREE
                ? 0 : growth.of(shown);
        if (Math.abs(change) >= 5_000_000) {
            TextView text = Ui.text(host, 14, change > 0 ? Ui.UP : Ui.DOWN, Ui.REGULAR);
            text.setText(host.getString(change > 0 ? R.string.grew_by : R.string.shrank_by,
                    Sizes.format(Math.abs(change)), Dates.since(host, growth.before.time)));
            view.addView(text, Ui.wide(host, 12));
        }
        LinearLayout actions = actions(host, shown);
        if (actions.getChildCount() > 0) view.addView(actions, Ui.wide(host, 16));
        return view;
    }

    private static void addParts(Context context, LinearLayout view, Node app) {
        int count = app.childCount();
        int[] colors = new int[count];
        long[] sizes = new long[count];
        FlowLayout keys = new FlowLayout(context, Ui.dp(context, 14));
        for (int i = 0; i < count; i++) {
            Node part = app.child(i);
            colors[i] = part.isContainer() ? FileType.IMAGE.color : part.type.color;
            sizes[i] = part.size;
            TextView key = Ui.text(context, 13, 0xFFC6C6CF, Ui.REGULAR);
            key.setText(context.getString(R.string.name_and_size, part.name, Sizes.format(part.size)));
            android.graphics.drawable.GradientDrawable dot = Ui.round(colors[i], Ui.dp(context, 4));
            dot.setSize(Ui.dp(context, 10), Ui.dp(context, 10));
            key.setCompoundDrawablesWithIntrinsicBounds(dot, null, null, null);
            key.setCompoundDrawablePadding(Ui.dp(context, 6));
            keys.addView(key);
        }
        SplitBar bar = new SplitBar(context);
        LinearLayout.LayoutParams params =
                new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, Ui.dp(context, 12));
        params.topMargin = Ui.dp(context, 16);
        view.addView(bar, params);
        bar.set(colors, sizes);
        view.addView(keys, Ui.wide(context, 10));
    }

    private static LinearLayout actions(MainActivity host, Node node) {
        java.util.List<TextView> buttons = new java.util.ArrayList<>();
        Node cache = node.kind == Node.Kind.APP ? cacheOf(node) : null;
        if (cache != null) {
            buttons.add(action(host, R.id.action_clear_cache, R.string.clear_cache, Ui.BLUE, Ui.ON_BLUE,
                    () -> host.openAppSettings(node, R.string.clear_cache_hint)));
        }
        if (node.childCount() > 0 && node != host.mapFolder()) {
            boolean main = cache == null;
            buttons.add(action(host, R.id.action_go_in, R.string.go_in, main ? Ui.BLUE : Ui.CONTROL,
                    main ? Ui.ON_BLUE : Ui.INK, () -> host.openOnMap(node)));
        }
        if (node.kind == Node.Kind.FILE) {
            buttons.add(action(host, R.id.action_open, R.string.open, Ui.CONTROL, Ui.INK, () -> host.openFile(node)));
            if (host.isMapShown()) {
                if (node.parent != host.mapFolder()) {
                    buttons.add(action(host, R.id.action_parent, R.string.folder, Ui.CONTROL, Ui.INK,
                            () -> host.showOnMap(node.parent)));
                }
            } else {
                buttons.add(action(host, R.id.action_show, R.string.on_map, Ui.CONTROL, Ui.INK,
                        () -> host.showOnMap(node)));
            }
        }
        if (node.kind == Node.Kind.APP && !host.isSystemApp(node)
                && !node.packageName.equals(host.getPackageName())) {
            buttons.add(action(host, R.id.action_uninstall, R.string.uninstall, Ui.CONTROL, Ui.RED,
                    () -> host.uninstall(node)));
        } else if (node.kind == Node.Kind.APP && cache == null) {
            buttons.add(action(host, R.id.action_app_info, R.string.app_info, Ui.CONTROL, Ui.INK,
                    () -> host.openAppSettings(node, 0)));
        }
        if (host.tree().isDeletable(node)) {
            buttons.add(action(host, R.id.action_delete, R.string.delete, Ui.CONTROL, Ui.RED,
                    () -> host.confirmDelete(Collections.singletonList(node))));
        }
        return buttons(host, buttons.toArray(new TextView[0]));
    }

    static Node cacheOf(Node app) {
        for (int i = 0; i < app.childCount(); i++) {
            if (app.child(i).type == FileType.APP_CACHE && app.child(i).size >= 1_000_000) return app.child(i);
        }
        return null;
    }

    static View confirmDelete(MainActivity host, Collection<Node> nodes) {
        int count = 0;
        for (Node node : nodes) count += Math.max(1, node.fileCount);
        LinearLayout view = Ui.column(host);
        view.addView(heading(host, nodes.size() == 1
                ? host.getString(R.string.delete_one, nodes.iterator().next().name)
                : host.getResources().getQuantityString(R.plurals.delete_many, nodes.size(), nodes.size())),
                Ui.wide());
        TextView text = Ui.paragraph(host, 0);
        text.setText(host.getString(R.string.delete_text, Sizes.format(FileQuery.totalSize(nodes)),
                Text.files(host, count)));
        view.addView(text, Ui.wide(host, 6));
        TextView cancel = action(host, R.id.cancel, R.string.cancel, Ui.CONTROL, Ui.INK, host.sheet()::close);
        TextView delete = action(host, R.id.confirm, R.string.delete, Ui.RED, Ui.ON_RED, () -> host.delete(nodes));
        view.addView(buttons(host, cancel, delete), Ui.wide(host, 18));
        return view;
    }

    static View menu(MainActivity host) {
        LinearLayout view = Ui.column(host);
        view.addView(heading(host, host.getString(R.string.app_name)), Ui.wide());
        LinearLayout rows = Ui.column(host);
        add(host, rows, true, false, R.id.rescan, R.drawable.ic_clock, 0xFF3F74CC, R.string.rescan,
                host.lastScan(), null, host::rescan);
        add(host, rows, false, false, R.id.settings, R.drawable.ic_settings, 0xFF55555F, R.string.settings,
                null, null, host::showSettings);
        add(host, rows, false, true, R.id.about, R.drawable.ic_info, 0xFF8A5CD0, R.string.about,
                host.getString(R.string.version, BuildConfig.VERSION_NAME), null,
                () -> host.sheet().show(about(host), true, null));
        view.addView(rows, Ui.wide(host, 12));
        return view;
    }

    static View settings(MainActivity host) {
        LinearLayout view = Ui.column(host);
        view.addView(heading(host, host.getString(R.string.settings)), Ui.wide());
        LinearLayout rows = Ui.column(host);
        add(host, rows, true, false, R.id.previews, R.drawable.ic_image, FileType.IMAGE.color,
                R.string.previews, host.getString(R.string.previews_text), host.showsPreviews(), () -> {
                    host.togglePreviews();
                    host.showSettings();
                });
        add(host, rows, false, false, R.id.show_free, R.drawable.ic_box, 0xFF55555F, R.string.show_free,
                host.getString(R.string.show_free_text), host.showsFree(), () -> {
                    host.toggleFree();
                    host.showSettings();
                });
        add(host, rows, false, true, R.id.daily, R.drawable.ic_growth, 0xFF2E9A68, R.string.daily_scan,
                host.getString(R.string.daily_scan_text), host.scansDaily(), () -> {
                    host.toggleDaily();
                    host.showSettings();
                });
        view.addView(rows, Ui.wide(host, 12));
        return view;
    }

    private static void add(Context context, LinearLayout rows, boolean first, boolean last, int id,
            int symbol, int color, int title, String detail, Boolean on, Runnable action) {
        Row row = Row.of(symbol, color, context.getString(title), detail, null).click(action);
        row.first = first;
        row.last = last;
        if (on != null) row.check = on ? Row.Check.ON : Row.Check.OFF;
        RowView view = new RowView(context, 0xFF2E2E35);
        view.bind(row);
        view.setId(id);
        rows.addView(view, Ui.wide());
    }

    private static View about(MainActivity host) {
        LinearLayout view = Ui.column(host);
        view.addView(heading(host, host.getString(R.string.about_title, BuildConfig.VERSION_NAME)), Ui.wide());
        view.addView(Ui.paragraph(host, R.string.about_text), Ui.wide(host, 8));
        view.addView(buttons(host,
                action(host, R.id.cancel, R.string.close, Ui.CONTROL, Ui.INK, host.sheet()::close),
                action(host, R.id.source, R.string.source_code, Ui.BLUE, Ui.ON_BLUE, () -> host.startActivity(
                        new Intent(Intent.ACTION_VIEW, Uri.parse(host.getString(R.string.source_url)))))),
                Ui.wide(host, 18));
        return view;
    }
}
