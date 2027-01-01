package io.github.byzz2077.wizdroid.ui;

import android.widget.LinearLayout;
import android.widget.TextView;
import io.github.byzz2077.wizdroid.R;
import io.github.byzz2077.wizdroid.core.Duplicates;
import io.github.byzz2077.wizdroid.core.FileQuery;
import io.github.byzz2077.wizdroid.core.FileType;
import io.github.byzz2077.wizdroid.core.Node;
import io.github.byzz2077.wizdroid.core.Sizes;
import io.github.byzz2077.wizdroid.core.StorageTree;
import io.github.byzz2077.wizdroid.core.Trash;
import io.github.byzz2077.wizdroid.scan.DiskReader;
import io.github.byzz2077.wizdroid.scan.Platform;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Set;

/** Suggests what could go: caches, copies, large files nobody has touched, trash and installers. */
final class CleanPage {
    private enum Kind {
        CACHES(R.id.clean_caches, R.string.app_caches, 0xFFD8733A, R.drawable.ic_bolt),
        DUPLICATES(R.id.clean_duplicates, R.string.duplicates, 0xFF8A5CD0, R.drawable.ic_copy),
        FORGOTTEN(R.id.clean_forgotten, R.string.forgotten, 0xFFCF4A50, R.drawable.ic_clock),
        TRASH(R.id.clean_trash, R.string.trash, 0xFF6B7280, R.drawable.ic_trash),
        INSTALLERS(R.id.clean_installers, R.string.installers, 0xFF2E9A68, R.drawable.ic_box);

        final int id;
        final int title;
        final int color;
        final int symbol;

        Kind(int id, int title, int color, int symbol) {
            this.id = id;
            this.title = title;
            this.color = color;
            this.symbol = symbol;
        }
    }

    private static final long BIG = 500_000_000;
    private static final long YEAR_SECONDS = 365L * 24 * 60 * 60;

    private final MainActivity host;
    final ListScreen screen;
    /** The list that is open, or null for the overview. */
    private Kind open;

    private Duplicates search;
    private StorageTree searchedTree;
    /** Null while the search is still running. */
    private List<Duplicates.Group> groups;
    private boolean keepNewest;
    /** Copies the user wants to keep although they would be deleted. */
    private final Set<Node> spared = Collections.newSetFromMap(new IdentityHashMap<>());

    CleanPage(MainActivity host) {
        this.host = host;
        screen = new ListScreen(host);
        screen.bar.button(R.id.menu, R.drawable.ic_more, R.string.menu, host::showMenu);
    }

    boolean goUp() {
        if (open == null) return false;
        open = null;
        spared.clear();
        host.clearPicked();
        show(false);
        return true;
    }

    boolean canGoUp() {
        return open != null;
    }

    void reset() {
        open = null;
        spared.clear();
    }

    void show(boolean keepPosition) {
        findDuplicates();
        if (open == null) showOverview(keepPosition); else showKind(keepPosition);
        host.positionChanged();
    }

    // What there is

    private List<Node> find(Kind kind) {
        StorageTree tree = host.tree();
        switch (kind) {
            case CACHES: return caches(tree);
            case DUPLICATES: return copies();
            case TRASH: return Trash.files(tree.files);
            case INSTALLERS:
                FileQuery packages = new FileQuery();
                packages.types.add(FileType.PACKAGE);
                return packages.run(tree.files);
            default:
                FileQuery old = new FileQuery();
                old.minSize = BIG;
                old.modifiedBefore = System.currentTimeMillis() / 1000 - YEAR_SECONDS;
                List<Node> found = old.run(tree.files);
                found.removeAll(new HashSet<>(copies()));
                return found;
        }
    }

    private static List<Node> caches(StorageTree tree) {
        List<Node> caches = new ArrayList<>();
        for (int i = 0; i < tree.root.childCount(); i++) {
            Node group = tree.root.child(i);
            for (int j = 0; j < group.childCount(); j++) {
                if (group.child(j).kind != Node.Kind.APP) break;
                Node cache = Sheets.cacheOf(group.child(j));
                if (cache != null) caches.add(cache);
            }
        }
        caches.sort((a, b) -> Long.compare(b.size, a.size));
        return caches;
    }

    // Duplicates take a while, because files have to be read. The search starts with the first visit.

    private void findDuplicates() {
        StorageTree tree = host.tree();
        if (searchedTree == tree) return;
        if (search != null) search.cancel();
        searchedTree = tree;
        groups = null;
        spared.clear();
        // Files that belong to an app are left alone, since the app expects them to be there.
        Duplicates current = new Duplicates(new DiskReader(), new FileQuery().run(tree.files));
        search = current;
        new Thread(() -> {
            List<Duplicates.Group> found = current.find();
            host.runOnUiThread(() -> {
                if (search != current || found == null || host.isDestroyed()) return;
                groups = found;
                if (host.isCleanShown()) show(true);
            });
        }, "duplicates").start();
    }

    /** The groups with everything that has been deleted since taken out. */
    private List<Duplicates.Group> groups() {
        List<Duplicates.Group> current = new ArrayList<>();
        if (groups == null) return current;
        for (Duplicates.Group group : groups) if (present(group).size() > 1) current.add(group);
        return current;
    }

    /** The copies that still exist, the one to keep first. */
    private List<Node> present(Duplicates.Group group) {
        List<Node> files = new ArrayList<>();
        for (Node file : group.files) if (file.isInside(host.tree().root)) files.add(file);
        if (keepNewest) Collections.reverse(files);
        return files;
    }

    private List<Node> copies() {
        List<Node> copies = new ArrayList<>();
        for (Duplicates.Group group : groups()) {
            List<Node> files = present(group);
            copies.addAll(files.subList(1, files.size()));
        }
        return copies;
    }

    // Overview

    private void showOverview(boolean keepPosition) {
        screen.controls.removeAllViews();
        screen.bar.set(host.getString(R.string.clean_up), host.getString(R.string.clean_up_text), null);
        Kind[] kinds = Kind.values();
        int[] colors = new int[kinds.length];
        long[] sizes = new long[kinds.length];
        List<Row> rows = new ArrayList<>();
        long total = 0;
        for (Kind kind : kinds) {
            List<Node> found = find(kind);
            long size = FileQuery.totalSize(found);
            colors[kind.ordinal()] = kind.color;
            sizes[kind.ordinal()] = size;
            total += size;
            boolean busy = kind == Kind.DUPLICATES && groups == null;
            rows.add(Row.of(kind.symbol, kind.color, host.getString(kind.title), describe(kind, found),
                    busy ? "…" : Sizes.format(size)).click(() -> {
                        open = kind;
                        show(false);
                    }));
        }
        LinearLayout card = Ui.card(host);
        TextView label = Ui.text(host, 15, Ui.DIM, Ui.REGULAR);
        label.setText(R.string.could_free);
        card.addView(label, Ui.wide());
        TextView amount = Ui.text(host, 42, Ui.INK, Ui.BOLD);
        amount.setIncludeFontPadding(false);
        amount.setText(Sizes.format(total));
        card.addView(amount, Ui.wide(host, 2));
        SplitBar bar = new SplitBar(host);
        bar.set(colors, sizes);
        LinearLayout.LayoutParams params =
                new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, Ui.dp(host, 12));
        params.topMargin = Ui.dp(host, 18);
        card.addView(bar, params);

        List<Object> contents = new ArrayList<>();
        contents.add(ListScreen.spaced(card, 0, 12));
        contents.addAll(Row.card(rows));
        screen.show(contents, keepPosition);
    }

    private String describe(Kind kind, List<Node> found) {
        if (kind == Kind.DUPLICATES && groups == null) return host.getString(R.string.comparing);
        if (found.isEmpty()) return host.getString(R.string.all_clear);
        switch (kind) {
            case CACHES: return host.getResources().getQuantityString(R.plurals.apps_with_cache,
                    found.size(), found.size(), found.get(0).parent.name);
            case DUPLICATES: return host.getResources().getQuantityString(
                    R.plurals.copies, found.size(), found.size());
            case FORGOTTEN: return host.getString(R.string.forgotten_text, Sizes.format(BIG));
            default: return Text.files(host, found.size());
        }
    }

    // One kind

    private void showKind(boolean keepPosition) {
        List<Node> found = find(open);
        screen.controls.removeAllViews();
        screen.bar.set(host.getString(open.title),
                found.isEmpty() ? null : Sizes.format(FileQuery.totalSize(found)), this::goUp);
        List<Object> contents = new ArrayList<>();
        if (open == Kind.DUPLICATES && groups == null) {
            contents.add(ListScreen.empty(host, R.string.comparing_text));
        } else if (found.isEmpty()) {
            contents.add(ListScreen.empty(host, R.string.nothing_left));
        } else if (open == Kind.CACHES) {
            addCaches(contents, found);
        } else if (open == Kind.DUPLICATES) {
            addDuplicates(contents);
        } else {
            List<Row> rows = new ArrayList<>();
            for (Node file : found.subList(0, Math.min(500, found.size()))) rows.add(host.fileRow(file));
            contents.addAll(Row.card(rows));
            if (open == Kind.TRASH || open == Kind.INSTALLERS) {
                contents.add(deleteButton(host.getString(R.string.delete_all, Sizes.format(
                        FileQuery.totalSize(found))), found));
            }
        }
        screen.show(contents, keepPosition);
    }

    private void addCaches(List<Object> contents, List<Node> caches) {
        android.content.Intent clearAll = Platform.clearAllCaches(host);
        contents.add(ListScreen.note(host, host.getString(
                clearAll == null ? R.string.caches_text : R.string.caches_text_all)));
        List<Row> rows = new ArrayList<>();
        for (Node cache : caches) {
            Node app = cache.parent;
            rows.add(Row.of(app, host.getString(R.string.of_the_app, Sizes.percent(cache.size, app.size)),
                    Sizes.format(cache.size))
                    .click(() -> host.openAppSettings(app, R.string.clear_cache_hint)));
        }
        if (clearAll != null) {
            TextView button = Ui.button(host, host.getString(R.string.clear_all_caches), Ui.BLUE, Ui.ON_BLUE,
                    () -> host.clearAllCaches(clearAll));
            button.setId(R.id.clear_all_caches);
            contents.add(ListScreen.spaced(button, 0, 12));
        }
        contents.addAll(Row.card(rows));
    }

    private void addDuplicates(List<Object> contents) {
        LinearLayout pills = Ui.row(host);
        pills.setPadding(Ui.dp(host, 16), 0, Ui.dp(host, 16), Ui.dp(host, 12));
        for (boolean newest : new boolean[] {false, true}) {
            TextView pill = Ui.pill(host,
                    host.getString(newest ? R.string.keep_newest : R.string.keep_oldest), () -> {
                        keepNewest = newest;
                        spared.clear();
                        show(true);
                    });
            Ui.choose(pill, keepNewest == newest, Ui.RAISED);
            LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
            params.rightMargin = Ui.dp(host, 8);
            pills.addView(pill, params);
        }
        screen.controls.addView(pills, Ui.wide());

        List<Node> doomed = new ArrayList<>();
        List<Object> cards = new ArrayList<>();
        for (Duplicates.Group group : groups()) {
            List<Node> files = present(group);
            List<Row> rows = new ArrayList<>();
            rows.add(Row.of(files.get(0), host.getString(R.string.identical, files.size()),
                    Sizes.format(files.get(0).size)).click(() -> host.showDetails(files.get(0), true, null)));
            for (int i = 0; i < files.size(); i++) {
                Node file = files.get(i);
                boolean delete = i > 0 && !spared.contains(file);
                if (delete) doomed.add(file);
                Row row = new Row();
                row.sub = true;
                row.title = file.name.equals(files.get(0).name) ? Text.location(host, file)
                        : host.getString(R.string.two_facts, file.name, Text.location(host, file));
                row.titleColor = delete ? Ui.DIM : Ui.INK;
                row.value = host.getString(delete ? R.string.delete : R.string.keep);
                row.valueColor = delete ? Ui.RED : Ui.DOWN;
                row.check = delete ? Row.Check.ON : Row.Check.OFF;
                if (i > 0) {
                    row.onClick = () -> {
                        if (!spared.remove(file)) spared.add(file);
                        show(true);
                    };
                }
                rows.add(row);
            }
            cards.addAll(Row.card(rows));
            cards.add(ListScreen.gap(host, 12));
        }
        contents.add(ListScreen.note(host, host.getString(R.string.duplicates_text)));
        contents.addAll(cards);
        if (!doomed.isEmpty()) {
            contents.add(deleteButton(host.getResources().getQuantityString(R.plurals.delete_copies,
                    doomed.size(), doomed.size(), Sizes.format(FileQuery.totalSize(doomed))), doomed));
        }
    }

    private android.view.View deleteButton(String label, List<Node> files) {
        TextView button = Ui.button(host, label, Ui.RED, Ui.ON_RED, () -> host.confirmDelete(files));
        button.setId(R.id.delete_all);
        return ListScreen.spaced(button, 12, 0);
    }
}
