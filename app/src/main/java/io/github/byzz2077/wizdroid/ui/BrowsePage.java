package io.github.byzz2077.wizdroid.ui;

import android.content.Context;
import android.text.Editable;
import android.text.InputType;
import android.text.TextWatcher;
import android.view.View;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.InputMethodManager;
import android.widget.EditText;
import android.widget.HorizontalScrollView;
import android.widget.LinearLayout;
import android.widget.TextView;
import io.github.byzz2077.wizdroid.R;
import io.github.byzz2077.wizdroid.core.FileQuery;
import io.github.byzz2077.wizdroid.core.FileType;
import io.github.byzz2077.wizdroid.core.Node;
import io.github.byzz2077.wizdroid.core.Sizes;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/** The same tree as lists: by folder, by file with filters, and by type. */
final class BrowsePage {
    private static final int FOLDERS = 0;
    private static final int FILES = 1;
    private static final int TYPES = 2;
    private static final int[] TITLES = {R.string.folders, R.string.files_tab, R.string.types};
    private static final int[] IDS = {R.id.browse_folders, R.id.browse_files, R.id.browse_types};
    private static final int[] ORDERS = {R.string.largest_first, R.string.oldest_first, R.string.newest_first};
    /** Longer lists help nobody, and the filters are one tap away. */
    private static final int MAX_ROWS = 500;

    private final MainActivity host;
    final ListScreen screen;
    private final TextView[] choices = new TextView[TITLES.length];
    private final EditText search;
    private final LinearLayout chips;
    private final View chipScroll;
    private final LinearLayout crumbs;
    private final HorizontalScrollView crumbScroll;
    private final Filter filter = new Filter();
    private Node folder;
    private int page = FILES;
    private int query;

    BrowsePage(MainActivity host) {
        this.host = host;
        screen = new ListScreen(host);
        screen.bar.button(R.id.filter, R.drawable.ic_filter, R.string.filter, this::showFilter)
                .button(R.id.menu, R.drawable.ic_more, R.string.menu, host::showMenu);
        screen.bar.set(host.getString(R.string.browse), null, null);

        LinearLayout pills = Ui.row(host);
        for (int i = 0; i < TITLES.length; i++) {
            int index = i;
            choices[i] = Ui.pill(host, host.getString(TITLES[i]), () -> open(index));
            choices[i].setId(IDS[i]);
            pills.addView(choices[i], chipParams());
        }
        pills.setPadding(dp(16), 0, dp(16), dp(12));
        screen.controls.addView(pills, Ui.wide());

        search = new EditText(host);
        search.setId(R.id.search);
        search.setHint(R.string.search);
        search.setTextSize(16);
        search.setTextColor(Ui.INK);
        search.setHintTextColor(Ui.DIM);
        search.setBackground(Ui.round(Ui.CARD, dp(25)));
        search.setPadding(dp(20), 0, dp(20), 0);
        search.setSingleLine(true);
        search.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        search.setImeOptions(EditorInfo.IME_ACTION_DONE);
        search.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence text, int start, int count, int after) {}

            @Override
            public void onTextChanged(CharSequence text, int start, int before, int count) {}

            @Override
            public void afterTextChanged(Editable text) {
                if (text.toString().equals(filter.query.name)) return;
                filter.query.name = text.toString();
                if (page == FILES) showFiles(true);
            }
        });
        LinearLayout.LayoutParams searchParams =
                new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(50));
        searchParams.setMargins(dp(10), 0, dp(10), dp(12));
        screen.controls.addView(search, searchParams);

        chips = Ui.row(host);
        chips.setPadding(dp(16), 0, dp(8), dp(12));
        chipScroll = scroller(chips);
        screen.controls.addView(chipScroll, Ui.wide());
        crumbs = Ui.row(host);
        crumbs.setPadding(dp(16), 0, dp(16), dp(6));
        crumbScroll = scroller(crumbs);
        screen.controls.addView(crumbScroll, Ui.wide());
    }

    private int dp(float value) {
        return Ui.dp(host, value);
    }

    private HorizontalScrollView scroller(View contents) {
        HorizontalScrollView scroll = new HorizontalScrollView(host);
        scroll.setHorizontalScrollBarEnabled(false);
        scroll.addView(contents);
        return scroll;
    }

    private LinearLayout.LayoutParams chipParams() {
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        params.rightMargin = dp(8);
        return params;
    }

    void startSearch() {
        open(FILES);
        search.requestFocus();
        search.post(() -> ((InputMethodManager) host.getSystemService(Context.INPUT_METHOD_SERVICE))
                .showSoftInput(search, 0));
    }

    /** One step out of the folder. Returns false at the top. */
    boolean goUp() {
        if (page != FOLDERS || folder == null || folder.parent == null) return false;
        folder = folder.parent;
        show(false);
        return true;
    }

    boolean canGoUp() {
        return page == FOLDERS && folder != null && folder.parent != null;
    }

    /** Leaves a node that is about to disappear. */
    void leave(Node node) {
        if (folder != null && folder.isInside(node)) folder = node.parent;
    }

    private void open(int next) {
        page = next;
        host.clearPicked();
        show(false);
    }

    private void showFilter() {
        host.sheet().show(new FilterSheet(host, filter, () -> open(FILES)), true, null);
    }

    void show(boolean keepPosition) {
        if (folder == null || !folder.isInside(host.tree().root)) folder = host.tree().root;
        for (int i = 0; i < choices.length; i++) Ui.choose(choices[i], i == page, Ui.RAISED);
        Ui.show(search, page == FILES);
        Ui.show(chipScroll, page == FILES);
        Ui.show(crumbScroll, page == FOLDERS);
        if (page == FOLDERS) showFolder(keepPosition);
        if (page == FILES) showFiles(keepPosition);
        if (page == TYPES) showTypes(keepPosition);
        host.positionChanged();
    }

    private void showFolder(boolean keepPosition) {
        crumbs.removeAllViews();
        for (Node node = folder; node != null; node = node.parent) {
            Node target = node;
            TextView crumb = Ui.text(host, 15, node == folder ? Ui.INK : Ui.DIM,
                    node == folder ? Ui.BOLD : Ui.REGULAR);
            crumb.setText(node.name);
            crumb.setMinHeight(dp(40));
            crumb.setGravity(android.view.Gravity.CENTER_VERTICAL);
            crumb.setPadding(dp(6), 0, dp(6), 0);
            crumb.setOnClickListener(view -> {
                folder = target;
                show(false);
            });
            if (node != folder) {
                TextView arrow = Ui.text(host, 15, Ui.DIM, Ui.REGULAR);
                arrow.setText("›");
                crumbs.addView(arrow, 0);
            }
            crumbs.addView(crumb, 0);
        }
        crumbScroll.post(() -> crumbScroll.fullScroll(View.FOCUS_RIGHT));

        List<Row> rows = new ArrayList<>();
        long largest = folder.childCount() == 0 ? 1 : Math.max(1, folder.child(0).size);
        for (int i = 0; i < Math.min(MAX_ROWS, folder.childCount()); i++) {
            Node node = folder.child(i);
            String share = Sizes.percent(node.size, folder.size);
            Row row = Row.of(node, node.isContainer() && node.fileCount > 0 && node.kind != Node.Kind.APP
                    ? host.getString(R.string.two_facts, share, Text.files(host, node.fileCount)) : share,
                    Sizes.format(node.size));
            row.share = (float) node.size / largest;
            row.shareColor = node.isContainer() ? Ui.BLUE : NodeIcon.color(node.type);
            boolean enter = node.childCount() > 0 && node.kind != Node.Kind.APP;
            pickable(row, node, enter ? () -> {
                folder = node;
                show(false);
            } : () -> host.showDetails(node, true, null));
            rows.add(row);
        }
        List<Object> contents = new ArrayList<>(Row.card(rows));
        if (rows.isEmpty()) contents.add(ListScreen.empty(host, R.string.empty_folder));
        screen.show(contents, keepPosition);
    }

    /** Lets a row be selected by holding it, and by a tap while others are selected. */
    private void pickable(Row row, Node node, Runnable open) {
        row.selected = host.isPicked(node);
        row.onClick = () -> {
            if (host.isSelecting() && host.tree().isDeletable(node)) host.togglePicked(node); else open.run();
        };
        if (host.tree().isDeletable(node)) row.onHold = () -> host.togglePicked(node);
    }

    /** A file with a circle to select it. */
    Row fileRow(Node file) {
        Row row = Row.of(file, Text.fileDetail(host, file), Sizes.format(file.size));
        pickable(row, file, () -> host.showDetails(file, true, null));
        row.check = host.isPicked(file) ? Row.Check.ON : Row.Check.OFF;
        row.onCheck = () -> host.togglePicked(file);
        return row;
    }

    private void showFiles(boolean keepPosition) {
        if (!search.getText().toString().equals(filter.query.name)) search.setText(filter.query.name);
        showChips();
        int current = ++query;
        FileQuery wanted = filter.query().copy();
        host.query(wanted, found -> {
            if (current != query || page != FILES) return;
            List<Object> contents = new ArrayList<>();
            if (found.isEmpty()) {
                contents.add(ListScreen.empty(host, R.string.no_matches));
            } else {
                contents.add(ListScreen.note(host, host.getString(R.string.two_facts,
                        Text.files(host, found.size()), Sizes.format(FileQuery.totalSize(found)))));
                List<Row> rows = new ArrayList<>();
                for (Node file : found.subList(0, Math.min(MAX_ROWS, found.size()))) rows.add(fileRow(file));
                contents.addAll(Row.card(rows));
            }
            screen.show(contents, keepPosition);
        });
    }

    private void showChips() {
        chips.removeAllViews();
        for (FileType type : filter.query.types) {
            chip(Text.type(host, type), () -> filter.query.types.remove(type));
        }
        if (filter.size > 0) {
            chip(host.getString(R.string.over, Sizes.format(Filter.SIZES[filter.size])), () -> filter.size = 0);
        }
        if (filter.age > 0) {
            chip(host.getString(R.string.older_than_value, host.getString(Filter.AGE_NAMES[filter.age])),
                    () -> filter.age = 0);
        }
        int order = filter.query.order.ordinal();
        TextView sort = Ui.pill(host, host.getString(ORDERS[order]), () -> {
            filter.query.order = FileQuery.Order.values()[(order + 1) % ORDERS.length];
            showFiles(false);
        });
        sort.setId(R.id.sort);
        chips.addView(sort, chipParams());
    }

    /** An active condition that a tap removes. */
    private void chip(String label, Runnable remove) {
        TextView chip = Ui.pill(host, label + "  \u2715", () -> {
            remove.run();
            showFiles(false);
        });
        Ui.colorPill(chip, 0xFF1D3357, 0xFFA9CAFF);
        chips.addView(chip, chipParams());
    }

    private void showTypes(boolean keepPosition) {
        long[] sizes = host.tree().sizeByType();
        List<FileType> types = new ArrayList<>();
        for (FileType type : FileType.values()) if (sizes[type.ordinal()] > 0) types.add(type);
        types.sort((a, b) -> Long.compare(sizes[b.ordinal()], sizes[a.ordinal()]));
        List<Row> rows = new ArrayList<>();
        for (FileType type : types) {
            long size = sizes[type.ordinal()];
            Row row = Row.of(NodeIcon.symbol(type), NodeIcon.color(type), Text.type(host, type),
                    Sizes.percent(size, host.tree().root.size), Sizes.format(size));
            row.share = (float) size / sizes[types.get(0).ordinal()];
            row.shareColor = NodeIcon.color(type);
            if (type.isFile()) {
                row.onClick = () -> {
                    filter.clear();
                    filter.query.types.addAll(Collections.singleton(type));
                    open(FILES);
                };
            }
            rows.add(row);
        }
        screen.show(new ArrayList<>(Row.card(rows)), keepPosition);
    }
}
