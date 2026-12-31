package io.github.byzz2077.wizdroid.ui;

import android.annotation.SuppressLint;
import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.content.SharedPreferences;
import android.net.Uri;
import android.os.Bundle;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.Menu;
import android.view.View;
import android.widget.Button;
import android.widget.EditText;
import android.widget.HorizontalScrollView;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.PopupMenu;
import android.widget.TextView;
import android.widget.Toast;
import io.github.byzz2077.wizdroid.BuildConfig;
import io.github.byzz2077.wizdroid.R;
import io.github.byzz2077.wizdroid.core.FileType;
import io.github.byzz2077.wizdroid.core.Node;
import io.github.byzz2077.wizdroid.core.Sizes;
import io.github.byzz2077.wizdroid.core.StorageTree;
import io.github.byzz2077.wizdroid.scan.PhoneScanner;
import io.github.byzz2077.wizdroid.scan.Platform;
import io.github.byzz2077.wizdroid.scan.ScanStore;
import java.io.File;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** The whole app: one storage tree, seen as a map, as folders, as a list of files and by type. */
public final class MainActivity extends Activity implements TreemapView.Listener {
    private static final int MAP = 0;
    private static final int FOLDERS = 1;
    private static final int FILES = 2;
    private static final int TYPES = 3;
    private static final int[] TABS = {R.id.tab_map, R.id.tab_folders, R.id.tab_files, R.id.tab_types};
    private static final int[] PAGES = {R.id.map, R.id.folders, R.id.files_page, R.id.types};
    private static final int LARGEST_FILES = 500;
    private static final String SHOW_FREE = "show_free";
    private static final String SKIP_APP_SIZES = "skip_app_sizes";

    /** Shared by all instances, because work can outlive the one that asked for it. */
    private static final ExecutorService BACKGROUND = Executors.newSingleThreadExecutor();

    private final ScanStore store = ScanStore.get();
    private final Runnable scanListener = this::update;
    private final NodeAdapter folderRows = new NodeAdapter(false);
    private final NodeAdapter fileRows = new NodeAdapter(true);
    private final TypeAdapter typeRows = new TypeAdapter();

    private SharedPreferences preferences;
    private BackHandler back;
    private TreemapView map;
    private StorageTree tree;
    private Node folder;
    private Node selected;
    private int tab = MAP;
    private FileType typeFilter;
    private int fileQuery;
    /** The app whose settings were opened, to be measured again on return. */
    private Node visitedApp;

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        setContentView(R.layout.activity_main);
        preferences = getPreferences(MODE_PRIVATE);
        back = new BackHandler(this, this::goBack);
        WindowSetup.drawBehindSystemBars(getWindow(), findViewById(R.id.root));

        map = findViewById(R.id.map);
        map.setListener(this);
        ListView folders = findViewById(R.id.folders);
        folders.setAdapter(folderRows);
        folders.setOnItemClickListener((list, row, position, id) -> {
            Node node = folderRows.getItem(position);
            if (node.childCount() > 0) onOpen(node); else onSelect(node);
        });
        folders.setOnItemLongClickListener((list, row, position, id) -> {
            onSelect(folderRows.getItem(position));
            return true;
        });
        ListView files = findViewById(R.id.files);
        files.setAdapter(fileRows);
        files.setEmptyView(findViewById(R.id.no_files));
        files.setOnItemClickListener((list, row, position, id) -> onSelect(fileRows.getItem(position)));
        ListView types = findViewById(R.id.types);
        types.setAdapter(typeRows);
        types.setOnItemClickListener((list, row, position, id) -> {
            typeFilter = typeRows.getItem(position);
            showTab(FILES);
            loadFiles();
        });

        for (int i = 0; i < TABS.length; i++) {
            int index = i;
            findViewById(TABS[i]).setOnClickListener(view -> showTab(index));
        }
        findViewById(R.id.menu).setOnClickListener(this::showMenu);
        findViewById(R.id.type_filter).setOnClickListener(view -> {
            typeFilter = null;
            loadFiles();
        });
        ((EditText) findViewById(R.id.search)).addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence text, int start, int count, int after) {}

            @Override
            public void onTextChanged(CharSequence text, int start, int before, int count) {}

            @Override
            public void afterTextChanged(Editable text) {
                loadFiles();
            }
        });

        findViewById(R.id.allow_files).setOnClickListener(
                view -> startActivity(Platform.readFilesSettings(this)));
        findViewById(R.id.allow_sizes).setOnClickListener(
                view -> startActivity(Platform.appSizesSettings(this)));
        findViewById(R.id.own_app_info).setOnClickListener(
                view -> startActivity(FileActions.appInfo(getPackageName())));
        findViewById(R.id.skip_sizes).setOnClickListener(view -> {
            preferences.edit().putBoolean(SKIP_APP_SIZES, true).apply();
            update();
        });
        findViewById(R.id.retry).setOnClickListener(view -> store.start(this));
        showTab(MAP);
    }

    @Override
    protected void onResume() {
        super.onResume();
        store.setListener(scanListener);
        if (visitedApp != null && tree != null) measureVisitedApp();
        update();
    }

    @Override
    protected void onPause() {
        super.onPause();
        store.removeListener(scanListener);
    }

    /** Shows whatever fits the moment: setup, progress, a failure, or the result. */
    private void update() {
        boolean files = Platform.canReadFiles();
        boolean sizes = Platform.canReadAppSizes(this);
        boolean ready = files && (sizes || preferences.getBoolean(SKIP_APP_SIZES, false));
        if (ready && store.tree() == null && !store.isScanning() && !store.hasFailed()) {
            // Comes back here through the listener.
            store.start(this);
            return;
        }
        boolean failed = ready && store.hasFailed() && !store.isScanning();
        show(R.id.setup, !ready);
        show(R.id.progress, ready && store.isScanning());
        show(R.id.failure, failed);
        show(R.id.content, ready && !store.isScanning() && !failed);
        if (!ready) {
            findViewById(R.id.allow_files).setEnabled(!files);
            findViewById(R.id.allow_sizes).setEnabled(files && !sizes);
            ((Button) findViewById(R.id.allow_files)).setText(files ? R.string.allowed : R.string.allow);
            show(R.id.sizes_help, files && !sizes);
            show(R.id.skip_sizes, files && !sizes);
            show(R.id.own_app_info, files && !sizes);
        } else if (store.isScanning()) {
            showProgress();
        } else if (!failed && tree != store.tree()) {
            showTree(store.tree());
        }
    }

    private void showProgress() {
        if (!store.isScanning()) return;
        ((TextView) findViewById(R.id.progress_text)).setText(getString(R.string.scanning_so_far,
                store.filesSoFar(), Sizes.format(store.bytesSoFar())));
        map.postDelayed(this::showProgress, 100);
    }

    private void showTree(StorageTree next) {
        List<String> names = new ArrayList<>();
        for (Node node = folder; node != null && node.parent != null; node = node.parent) names.add(0, node.name);
        tree = next;
        synchronized (tree) {
            tree.showFree(preferences.getBoolean(SHOW_FREE, true));
        }
        Node target = tree.root;
        for (String name : names) {
            Node inside = target.find(name);
            if (inside == null || inside.childCount() == 0) break;
            target = inside;
        }
        visitedApp = null;
        openFolder(target);
        treeChanged();
    }

    // Moving around

    @Override
    public void onSelect(Node node) {
        selected = node;
        map.select(node);
        folderRows.select(node);
        fileRows.select(node);
        showDetails();
    }

    @Override
    public void onOpen(Node node) {
        openFolder(node);
    }

    private void openFolder(Node node) {
        folder = node;
        onSelect(null);
        map.show(folder, tree);
        listFolder();
        showCrumbs();
        ((ListView) findViewById(R.id.folders)).setSelection(0);
    }

    private void listFolder() {
        List<Node> inside = new ArrayList<>();
        for (int i = 0; i < folder.childCount(); i++) inside.add(folder.child(i));
        folderRows.set(inside, folder.size);
    }

    /** Refreshes everything that depends on sizes. */
    private void treeChanged() {
        listFolder();
        typeRows.set(tree);
        loadFiles();
        long used = tree.capacity.device - tree.free.size;
        ((TextView) findViewById(R.id.usage)).setText(getString(R.string.usage,
                Sizes.format(used), Sizes.format(tree.capacity.device), Sizes.format(tree.free.size)));
        showDetails();
    }

    private void showTab(int index) {
        tab = index;
        for (int i = 0; i < TABS.length; i++) {
            findViewById(TABS[i]).setSelected(i == index);
            show(PAGES[i], i == index);
        }
        show(R.id.crumbs_scroll, index == MAP || index == FOLDERS);
        TextView title = findViewById(R.id.title);
        title.setText(index == FILES ? R.string.largest_files : R.string.file_types);
        show(R.id.title, index == FILES || index == TYPES);
        updateBack();
    }

    private void showCrumbs() {
        LinearLayout crumbs = findViewById(R.id.crumbs);
        crumbs.removeAllViews();
        for (Node node = folder; node != null; node = node.parent) {
            Node target = node;
            TextView crumb = (TextView) getLayoutInflater().inflate(R.layout.crumb, crumbs, false);
            crumb.setText(node.name);
            crumb.setSelected(node == folder);
            crumb.setOnClickListener(view -> {
                if (target != folder) openFolder(target);
            });
            if (node != folder) crumbs.addView(getLayoutInflater().inflate(R.layout.crumb_arrow, crumbs, false), 0);
            crumbs.addView(crumb, 0);
        }
        HorizontalScrollView scroll = findViewById(R.id.crumbs_scroll);
        scroll.post(() -> scroll.fullScroll(View.FOCUS_RIGHT));
        updateBack();
    }

    private boolean canGoBack() {
        return selected != null || tab != MAP || (folder != null && folder.parent != null);
    }

    private void goBack() {
        if (selected != null) onSelect(null);
        else if (tab == FILES || tab == TYPES) showTab(MAP);
        else if (folder != null && folder.parent != null) openFolder(folder.parent);
        else showTab(MAP);
    }

    private void updateBack() {
        back.setEnabled(canGoBack());
    }

    /** Used before Android 13 only. Later versions go through {@link BackHandler}. */
    @Override
    @SuppressLint("GestureBackNavigation")
    @SuppressWarnings("deprecation")
    public void onBackPressed() {
        if (canGoBack()) goBack(); else super.onBackPressed();
    }

    // The panel at the bottom

    private void showDetails() {
        updateBack();
        if (tree == null) return;
        Node node = selected != null ? selected : folder;
        folderRows.bindIcon(findViewById(R.id.detail_icon), node);
        ((TextView) findViewById(R.id.detail_name)).setText(node.name);
        ((TextView) findViewById(R.id.detail_size)).setText(Sizes.format(node.size));
        String contents = Descriptions.contents(this, node, tree.root.size);
        ((TextView) findViewById(R.id.detail_text)).setText(selected == null ? contents
                : getString(R.string.two_facts, contents, Descriptions.about(this, node)));

        Node app = selected == null ? folder.owningApp() : selected.owningApp();
        boolean isFile = selected != null && selected.kind == Node.Kind.FILE;
        boolean userApp = app != null && app.parent != null
                && !app.parent.name.equals(getString(R.string.system_apps));
        show(R.id.hint, selected == null && app == null);
        action(R.id.action_open_folder, selected != null && selected.childCount() > 0,
                () -> openFolder(selected));
        action(R.id.action_open_file, isFile, () -> openFile(selected));
        action(R.id.action_parent, selected != null && selected.parent != null
                && selected.parent != folder && selected.isInside(folder), () -> onSelect(selected.parent));
        action(R.id.action_show, selected != null && !selected.isInside(folder), () -> showOnMap(selected));
        action(R.id.action_delete, selected != null && tree.isDeletable(selected), () -> confirmDelete(selected));
        boolean ownFile = selected != null && selected.path() != null;
        action(R.id.action_app_info, app != null && !ownFile, () -> leaveFor(app, FileActions.appInfo(app.packageName)));
        action(R.id.action_uninstall, userApp && !ownFile && !app.packageName.equals(getPackageName()),
                () -> leaveFor(app, FileActions.uninstall(app.packageName)));
    }

    private void action(int id, boolean available, Runnable run) {
        show(id, available);
        findViewById(id).setOnClickListener(available ? view -> run.run() : null);
    }

    private void showOnMap(Node node) {
        openFolder(node.parent);
        onSelect(node);
        showTab(MAP);
    }

    private void openFile(Node file) {
        if (!FileActions.open(this, file.path())) toast(R.string.cannot_open);
    }

    // Changing things

    private void confirmDelete(Node node) {
        String message = node.kind == Node.Kind.FOLDER
                ? getResources().getQuantityString(R.plurals.delete_folder_message, node.fileCount,
                        node.fileCount, Sizes.format(node.size), node.path())
                : getString(R.string.delete_file_message, Sizes.format(node.size), node.path());
        new AlertDialog.Builder(this)
                .setTitle(getString(R.string.delete_title, node.name))
                .setMessage(message)
                .setNegativeButton(R.string.cancel, null)
                .setPositiveButton(R.string.delete, (dialog, button) -> delete(node))
                .show();
    }

    private void delete(Node node) {
        StorageTree source = tree;
        File file = new File(node.path());
        BACKGROUND.execute(() -> {
            boolean gone = FileActions.delete(file);
            onScreen(() -> {
                if (source != tree) {
                    // A scan finished meanwhile and may have seen the file.
                    store.start(this);
                } else if (gone) {
                    leave(node);
                    synchronized (tree) {
                        tree.removed(node);
                    }
                    map.refresh();
                    treeChanged();
                    Toast.makeText(this, getString(R.string.freed, Sizes.format(node.size)), Toast.LENGTH_SHORT).show();
                } else {
                    toast(R.string.delete_incomplete);
                    store.start(this);
                }
            });
        });
    }

    /** Moves the view out of a node that is about to disappear. */
    private void leave(Node node) {
        Node above = node.parent;
        if (folder.isInside(node)) openFolder(above);
        if (selected != null && selected.isInside(node)) onSelect(null);
    }

    private void leaveFor(Node app, Intent intent) {
        visitedApp = app;
        startActivity(intent);
    }

    private void measureVisitedApp() {
        Node app = visitedApp;
        StorageTree source = tree;
        visitedApp = null;
        BACKGROUND.execute(() -> {
            Node fresh = new PhoneScanner(this).measure(app.packageName);
            onScreen(() -> {
                if (source != tree || app.parent == null) return;
                if (fresh != null && StorageTree.isUnchanged(app, fresh)) return;
                boolean wasSelected = selected != null && selected.isInside(app);
                boolean wasOpen = folder.isInside(app);
                leave(app);
                synchronized (tree) {
                    if (fresh == null) tree.removed(app); else tree.replaced(app, fresh);
                }
                if (fresh != null && wasOpen) openFolder(fresh);
                if (fresh != null && wasSelected) onSelect(fresh);
                map.refresh();
                treeChanged();
            });
        });
    }

    private void loadFiles() {
        if (tree == null) return;
        StorageTree source = tree;
        FileType type = typeFilter;
        String name = ((EditText) findViewById(R.id.search)).getText().toString();
        int query = ++fileQuery;
        Button filter = findViewById(R.id.type_filter);
        show(R.id.type_filter, type != null);
        if (type != null) filter.setText(getString(R.string.active_filter, TypeAdapter.name(this, type)));
        BACKGROUND.execute(() -> {
            List<Node> found;
            synchronized (source) {
                found = source.largestFiles(LARGEST_FILES, type, name);
            }
            onScreen(() -> {
                if (query == fileQuery) fileRows.set(found, found.isEmpty() ? 1 : found.get(0).size);
            });
        });
    }

    private void showMenu(View anchor) {
        PopupMenu popup = new PopupMenu(this, anchor);
        Menu menu = popup.getMenu();
        popup.getMenuInflater().inflate(R.menu.main, menu);
        menu.findItem(R.id.show_free).setChecked(preferences.getBoolean(SHOW_FREE, true));
        popup.setOnMenuItemClickListener(item -> {
            int id = item.getItemId();
            if (id == R.id.rescan) {
                store.start(this);
            } else if (id == R.id.show_free) {
                setShowFree(!item.isChecked());
            } else if (id == R.id.about) {
                showAbout();
            }
            return true;
        });
        popup.show();
    }

    private void setShowFree(boolean show) {
        preferences.edit().putBoolean(SHOW_FREE, show).apply();
        if (selected == tree.free) onSelect(null);
        synchronized (tree) {
            tree.showFree(show);
        }
        map.refresh();
        treeChanged();
    }

    private void showAbout() {
        new AlertDialog.Builder(this)
                .setTitle(getString(R.string.about_title, BuildConfig.VERSION_NAME))
                .setMessage(R.string.about_message)
                .setNegativeButton(R.string.close, null)
                .setPositiveButton(R.string.source_code, (dialog, button) -> startActivity(
                        new Intent(Intent.ACTION_VIEW, Uri.parse(getString(R.string.source_url)))))
                .show();
    }

    /** Runs on the main thread, unless this screen is gone by then. */
    private void onScreen(Runnable action) {
        runOnUiThread(() -> {
            if (!isDestroyed()) action.run();
        });
    }

    private void show(int id, boolean visible) {
        findViewById(id).setVisibility(visible ? View.VISIBLE : View.GONE);
    }

    private void toast(int message) {
        Toast.makeText(this, message, Toast.LENGTH_LONG).show();
    }
}
