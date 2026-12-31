package io.github.byzz2077.wizdroid.ui;

import android.annotation.SuppressLint;
import android.app.Activity;
import android.content.Intent;
import android.content.SharedPreferences;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.view.animation.PathInterpolator;
import android.view.inputmethod.InputMethodManager;
import android.widget.Button;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;
import io.github.byzz2077.wizdroid.R;
import io.github.byzz2077.wizdroid.core.FileQuery;
import io.github.byzz2077.wizdroid.core.Growth;
import io.github.byzz2077.wizdroid.core.Node;
import io.github.byzz2077.wizdroid.core.Sizes;
import io.github.byzz2077.wizdroid.core.Snapshot;
import io.github.byzz2077.wizdroid.core.StorageTree;
import io.github.byzz2077.wizdroid.scan.DailyScan;
import io.github.byzz2077.wizdroid.scan.PhoneScanner;
import io.github.byzz2077.wizdroid.scan.Platform;
import io.github.byzz2077.wizdroid.scan.ScanStore;
import io.github.byzz2077.wizdroid.scan.Watch;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.function.Consumer;

/** Holds the four screens together: which one is shown, what is selected, and everything that changes files. */
public final class MainActivity extends Activity {
    /** Shared by all instances, because work can outlive the one that asked for it. */
    static final ExecutorService BACKGROUND = Executors.newSingleThreadExecutor();

    private static final int MAP = 0;
    private static final int BROWSE = 1;
    private static final int CLEAN = 2;
    private static final int GROWTH = 3;
    private static final int CLEAR_CACHES = 1;
    private static final String PREVIEWS = "previews";
    private static final String SHOW_FREE = "show_free";
    private static final String SKIP_APP_SIZES = "skip_app_sizes";
    private static final String DAILY = "daily_scan";
    private static final String TIP_SEEN = "tip_seen";

    private final ScanStore store = ScanStore.get();
    private final Runnable scanListener = this::update;
    private final Set<Node> picked = new LinkedHashSet<>();
    private final Deletion deletion = new Deletion(this);

    private SharedPreferences preferences;
    private BackHandler back;
    private FrameLayout content;
    private MapScreen mapScreen;
    private BrowsePage browse;
    private CleanPage clean;
    private GrowthPage growthPage;
    private View[] screens;
    private NavBar nav;
    private LinearLayout selectionBar;
    private TextView selectionSize;
    private TextView selectionCount;
    private LinearLayout snack;
    private TextView snackText;
    private TextView snackAction;
    private final Runnable hideSnack = () -> slide(snack, false);
    private BottomSheet sheet;
    private boolean keyboardOpen;

    private StorageTree tree;
    private int tab = MAP;
    /** The app whose settings were opened, to be measured again on return. */
    private Node visitedApp;

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        setContentView(R.layout.activity_main);
        preferences = getPreferences(MODE_PRIVATE);
        back = new BackHandler(this, this::goBack);
        WindowSetup.drawBehindSystemBars(getWindow(), findViewById(R.id.root), open -> {
            keyboardOpen = open;
            if (nav != null) updateBars();
        });
        buildContent();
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
    }

    private void buildContent() {
        content = (FrameLayout) findViewById(R.id.content);
        mapScreen = new MapScreen(this);
        mapScreen.map.setPicked(picked);
        mapScreen.map.setPreviews(showsPreviews());
        browse = new BrowsePage(this);
        clean = new CleanPage(this);
        growthPage = new GrowthPage(this);
        screens = new View[] {mapScreen, browse.screen, clean.screen, growthPage.screen};
        for (View screen : screens) content.addView(screen);

        nav = new NavBar(this, this::chooseTab);
        content.addView(nav, floating(66, 16));
        buildSelectionBar();
        buildSnack();
        sheet = new BottomSheet(this, this::sheetChanged);
        content.addView(sheet);
        // Above the raised bars.
        sheet.setElevation(Ui.dp(this, 16));
        snack.setElevation(Ui.dp(this, 12));
        showTab(MAP);
    }

    private FrameLayout.LayoutParams floating(int height, int bottom) {
        FrameLayout.LayoutParams params = new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT, Ui.dp(this, height), Gravity.BOTTOM);
        params.setMargins(Ui.dp(this, 18), 0, Ui.dp(this, 18), Ui.dp(this, bottom));
        return params;
    }

    private void buildSelectionBar() {
        selectionBar = Ui.row(this);
        selectionBar.setBackground(Ui.round(Ui.BAR, Ui.dp(this, 33)));
        selectionBar.setElevation(Ui.dp(this, 8));
        selectionBar.setPadding(Ui.dp(this, 9), 0, Ui.dp(this, 9), 0);
        selectionBar.setClickable(true);
        View cancel = Ui.iconButton(this, R.drawable.ic_close, R.string.cancel_selection, this::clearPicked);
        cancel.setId(R.id.selection_cancel);
        selectionBar.addView(cancel);
        LinearLayout texts = Ui.column(this);
        selectionSize = Ui.text(this, 17, Ui.INK, Ui.BOLD);
        selectionCount = Ui.text(this, 13, Ui.DIM, Ui.REGULAR);
        texts.addView(selectionSize, Ui.wide());
        texts.addView(selectionCount, Ui.wide());
        selectionBar.addView(texts, Ui.stretch());
        selectionBar.addView(Ui.iconButton(this, R.drawable.ic_share, R.string.share, this::sharePicked));
        TextView delete = Ui.button(this, getString(R.string.delete), Ui.RED, Ui.ON_RED,
                () -> confirmDelete(new ArrayList<>(picked)));
        delete.setId(R.id.selection_delete);
        delete.setTextSize(15);
        delete.setPadding(Ui.dp(this, 22), 0, Ui.dp(this, 22), 0);
        delete.setMinHeight(Ui.dp(this, 48));
        selectionBar.addView(delete);
        selectionBar.setVisibility(View.GONE);
        content.addView(selectionBar, floating(66, 16));
    }

    private void buildSnack() {
        snack = Ui.row(this);
        snack.setBackground(Ui.round(0xFF34343C, Ui.dp(this, 27)));
        snack.setPadding(Ui.dp(this, 22), 0, Ui.dp(this, 8), 0);
        snackText = Ui.text(this, 15, Ui.INK, Ui.REGULAR);
        snackText.setSingleLine(false);
        snackText.setMaxLines(2);
        snackText.setId(R.id.snack_text);
        snack.addView(snackText, Ui.stretch());
        snackAction = Ui.pill(this, getString(R.string.undo), () -> {});
        Ui.colorPill(snackAction, 0, Ui.SKY);
        snackAction.setId(R.id.snack_action);
        snack.addView(snackAction);
        snack.setVisibility(View.GONE);
        content.addView(snack, floating(54, 94));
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

    @Override
    protected void onStop() {
        super.onStop();
        // Undo ends here, so that a deletion can never be forgotten halfway.
        deletion.commit(null);
        slide(snack, false);
    }

    @Override
    protected void onActivityResult(int request, int result, Intent data) {
        super.onActivityResult(request, result, data);
        if (request == CLEAR_CACHES && result == RESULT_OK) rescan();
    }

    /** Shows whatever fits the moment: setup, progress, a failure, or the result. */
    private void update() {
        boolean files = Platform.canReadFiles();
        boolean sizes = Platform.canReadAppSizes(this);
        boolean ready = files && (sizes || preferences.getBoolean(SKIP_APP_SIZES, false));
        if (ready) DailyScan.schedule(this, scansDaily());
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
        ((TextView) findViewById(R.id.progress_count)).setText(getString(R.string.count, store.filesSoFar()));
        ((TextView) findViewById(R.id.progress_text)).setText(
                getString(R.string.scanning_so_far, Sizes.format(store.bytesSoFar())));
        content.postDelayed(this::showProgress, 60);
    }

    private void showTree(StorageTree next) {
        List<String> names = new ArrayList<>();
        for (Node node = mapScreen.folder(); node != null && node.parent != null; node = node.parent) {
            names.add(0, node.name);
        }
        tree = next;
        synchronized (tree) {
            tree.showFree(showsFree());
        }
        Node target = tree.root;
        for (String name : names) {
            Node inside = target.find(name);
            if (inside == null || inside.childCount() == 0) break;
            target = inside;
        }
        visitedApp = null;
        picked.clear();
        sheet.close();
        growthPage.changed();
        mapScreen.open(target, false);
        treeChanged();
    }

    // What the screens need to know

    StorageTree tree() {
        return tree;
    }

    List<Snapshot> history() {
        return store.history();
    }

    /** What has changed since the scan chosen on the growth screen, or null after the first scan. */
    Growth growth() {
        return growthPage.growth();
    }

    BottomSheet sheet() {
        return sheet;
    }

    Node mapFolder() {
        return mapScreen.folder();
    }

    boolean isMapShown() {
        return tab == MAP;
    }

    boolean isCleanShown() {
        return tab == CLEAN;
    }

    boolean isSystemApp(Node app) {
        return app.parent != null && app.parent.name.equals(getString(R.string.system_apps));
    }

    long sizeOfGroup(int name) {
        Node group = tree.root.find(getString(name));
        return group == null ? 0 : group.size;
    }

    /** Runs a query in the background and hands the matches over on the main thread. */
    void query(FileQuery query, Consumer<List<Node>> action) {
        StorageTree source = tree;
        BACKGROUND.execute(() -> {
            List<Node> found;
            synchronized (source) {
                found = query.run(source.root);
            }
            onScreen(() -> {
                if (source == tree) action.accept(found);
            });
        });
    }

    /** The tree has changed. Everything on screen is drawn again. */
    void treeChanged() {
        picked.removeIf(node -> !node.isInside(tree.root));
        growthPage.changed();
        mapScreen.refresh();
        refreshList(true);
        updateBars();
    }

    void rangeChanged() {
        mapScreen.refresh();
    }

    private void refreshList(boolean keepPosition) {
        if (tree == null) return;
        if (tab == BROWSE) browse.show(keepPosition);
        if (tab == CLEAN) clean.show(keepPosition);
        if (tab == GROWTH) growthPage.show(keepPosition);
    }

    // Moving around

    private void chooseTab(int index) {
        if (index == tab) {
            if (index == MAP && mapFolder() != null && mapFolder().parent != null) mapScreen.open(tree.root, true);
            else if (index == CLEAN) clean.goUp();
            return;
        }
        clean.reset();
        picked.clear();
        showTab(index);
    }

    private void showTab(int index) {
        tab = index;
        sheet.close();
        closeKeyboard();
        for (int i = 0; i < screens.length; i++) {
            boolean shown = i == index;
            if (shown && screens[i].getVisibility() != View.VISIBLE) {
                screens[i].setAlpha(0);
                screens[i].animate().alpha(1).setDuration(180);
            }
            Ui.show(screens[i], shown);
        }
        nav.choose(index);
        refreshList(false);
        updateBars();
        positionChanged();
    }

    private void closeKeyboard() {
        ((InputMethodManager) getSystemService(INPUT_METHOD_SERVICE))
                .hideSoftInputFromWindow(content.getWindowToken(), 0);
    }

    void startSearch() {
        showTab(BROWSE);
        browse.startSearch();
    }

    void openOnMap(Node node) {
        sheet.close();
        if (tab != MAP) showTab(MAP);
        mapScreen.open(node, true);
    }

    /** Goes to the folder around a node and shows its details there. */
    void showOnMap(Node node) {
        if (tab != MAP) showTab(MAP);
        Node around = node.parent == null ? node : node.parent;
        // An app on its own fills the map, which says nothing about how large it is.
        while (around.kind == Node.Kind.APP || around.kind == Node.Kind.GROUP && around.parent != null) {
            around = around.parent;
        }
        if (mapFolder() != around) mapScreen.open(around, true);
        content.postDelayed(() -> {
            if (tab == MAP && node.isInside(mapFolder())) mapScreen.showDetails(node);
        }, 460);
    }

    void showGrowth(Node node) {
        mapScreen.setMode(MapColors.Mode.GROWTH);
        showOnMap(node);
    }

    void positionChanged() {
        if (back != null) back.setEnabled(canGoBack());
    }

    private boolean canGoBack() {
        return sheet != null && (sheet.isOpen() || !picked.isEmpty() || tab != MAP
                || (mapFolder() != null && mapFolder().parent != null));
    }

    private void goBack() {
        if (sheet.isOpen()) sheet.close();
        else if (!picked.isEmpty()) clearPicked();
        else if (tab == BROWSE && browse.goUp()) return;
        else if (tab == CLEAN && clean.goUp()) return;
        else if (tab != MAP) showTab(MAP);
        else if (mapFolder() != null && mapFolder().parent != null) mapScreen.open(mapFolder().parent, true);
        positionChanged();
    }

    /** Used before Android 13 only. Later versions go through {@link BackHandler}. */
    @Override
    @SuppressLint("GestureBackNavigation")
    @SuppressWarnings("deprecation")
    public void onBackPressed() {
        if (canGoBack()) goBack(); else super.onBackPressed();
    }

    // Selection

    boolean isSelecting() {
        return !picked.isEmpty();
    }

    boolean isPicked(Node node) {
        return picked.contains(node);
    }

    void togglePicked(Node node) {
        if (!tree.isDeletable(node)) return;
        sheet.close();
        if (!picked.remove(node)) picked.add(node);
        pickedChanged();
    }

    void clearPicked() {
        if (picked.isEmpty()) return;
        picked.clear();
        pickedChanged();
    }

    private void pickedChanged() {
        mapScreen.map.select(null);
        refreshList(true);
        updateBars();
        positionChanged();
    }

    private void sharePicked() {
        List<String> paths = new ArrayList<>();
        for (Node node : picked) if (node.kind == Node.Kind.FILE) paths.add(node.path());
        if (!FileActions.share(this, paths)) say(R.string.cannot_share);
    }

    Row fileRow(Node file) {
        return browse.fileRow(file);
    }

    // Sheets and messages

    void showDetails(Node node, boolean modal, Runnable onClosed) {
        sheet.show(Sheets.details(this, node), modal, onClosed);
    }

    void showMenu() {
        sheet.show(Sheets.menu(this), true, null);
    }

    void showSettings() {
        sheet.show(Sheets.settings(this), true, null);
    }

    private void sheetChanged() {
        if (sheet == null) return;
        if (!sheet.isOpen()) mapScreen.lift(0);
        updateBars();
        positionChanged();
    }

    /** Only one bar is there at a time: the sheet, the selection or the tabs. */
    private void updateBars() {
        boolean selecting = !picked.isEmpty();
        slide(nav, !selecting && !sheet.isOpen() && !keyboardOpen);
        slide(selectionBar, selecting && !sheet.isOpen());
        if (sheet.isOpen()) slide(snack, false);
        if (selecting) {
            selectionSize.setText(Sizes.format(FileQuery.totalSize(picked)));
            selectionCount.setText(getString(R.string.selected_count, picked.size()));
        }
    }

    /** Moves a bar in from below, or out again. */
    private void slide(View bar, boolean in) {
        // The tag remembers where the bar is headed, since animations take a moment.
        if (bar.getTag() == Boolean.valueOf(in) || bar.getTag() == null && !in) return;
        bar.setTag(in);
        float hidden = Ui.dp(this, 140);
        if (in) {
            if (bar.getVisibility() != View.VISIBLE) bar.setTranslationY(hidden);
            bar.setVisibility(View.VISIBLE);
            bar.animate().translationY(0).setDuration(340)
                    .setInterpolator(new PathInterpolator(0.22f, 1, 0.36f, 1)).withEndAction(null);
        } else {
            bar.animate().translationY(hidden).setDuration(220)
                    .setInterpolator(new PathInterpolator(0.4f, 0, 1, 1))
                    .withEndAction(() -> bar.setVisibility(View.GONE));
        }
    }

    void say(int message) {
        say(getString(message), 4000, null);
    }

    /** @param undo adds a button that runs this, or null */
    void say(String message, int duration, Runnable undo) {
        snackText.setText(message);
        Ui.show(snackAction, undo != null);
        snackAction.setOnClickListener(undo == null ? null : view -> {
            slide(snack, false);
            undo.run();
        });
        slide(snack, true);
        snack.removeCallbacks(hideSnack);
        snack.postDelayed(hideSnack, duration);
    }

    // Changing things

    void openFile(Node file) {
        if (!FileActions.open(this, file.path())) say(R.string.cannot_open);
    }

    void confirmDelete(Collection<Node> nodes) {
        sheet.show(Sheets.confirmDelete(this, nodes), true, null);
    }

    void delete(Collection<Node> nodes) {
        List<Node> chosen = new ArrayList<>(nodes);
        sheet.close();
        picked.clear();
        deletion.delete(chosen);
    }

    void deletionFailed() {
        if (isDestroyed()) return;
        say(R.string.delete_incomplete);
        store.start(this);
    }

    /** Moves every screen out of a node that is about to disappear. */
    void leave(Node node) {
        if (mapFolder().isInside(node)) mapScreen.open(node.parent, false);
        browse.leave(node);
        picked.remove(node);
        mapScreen.map.select(null);
    }

    void openAppSettings(Node app, int hint) {
        visitedApp = app;
        startActivity(FileActions.appInfo(app.packageName));
        if (hint != 0) Toast.makeText(this, hint, Toast.LENGTH_LONG).show();
    }

    void uninstall(Node app) {
        visitedApp = app;
        startActivity(FileActions.uninstall(app.packageName));
    }

    @SuppressWarnings("deprecation")
    void clearAllCaches(Intent dialog) {
        startActivityForResult(dialog, CLEAR_CACHES);
    }

    private void measureVisitedApp() {
        Node app = visitedApp;
        StorageTree source = tree;
        visitedApp = null;
        BACKGROUND.execute(() -> {
            Node fresh = new PhoneScanner(this).measure(app.packageName);
            onScreen(() -> {
                if (source != tree || !app.isInside(tree.root)) return;
                if (fresh != null && StorageTree.isUnchanged(app, fresh)) return;
                long before = app.size;
                sheet.close();
                leave(app);
                synchronized (tree) {
                    if (fresh == null) tree.removed(app); else tree.replaced(app, fresh);
                }
                treeChanged();
                long freed = before - (fresh == null ? 0 : fresh.size);
                if (freed > 0) say(getString(R.string.freed, Sizes.format(freed)), 4000, null);
            });
        });
    }

    // Menu and settings

    void rescan() {
        sheet.close();
        // Files on their way out must be gone before the scan sees them.
        deletion.commit(() -> store.start(this));
    }

    String lastScan() {
        List<Snapshot> history = history();
        return history.isEmpty() ? null
                : getString(R.string.last_scan_at, Dates.since(this, history.get(history.size() - 1).time));
    }

    boolean showsPreviews() {
        return preferences.getBoolean(PREVIEWS, true);
    }

    void togglePreviews() {
        boolean show = !showsPreviews();
        preferences.edit().putBoolean(PREVIEWS, show).apply();
        mapScreen.map.setPreviews(show);
    }

    boolean showsFree() {
        return preferences.getBoolean(SHOW_FREE, true);
    }

    void toggleFree() {
        boolean show = !showsFree();
        preferences.edit().putBoolean(SHOW_FREE, show).apply();
        synchronized (tree) {
            tree.showFree(show);
        }
        treeChanged();
    }

    boolean scansDaily() {
        return preferences.getBoolean(DAILY, true);
    }

    void toggleDaily() {
        boolean on = !scansDaily();
        preferences.edit().putBoolean(DAILY, on).apply();
        DailyScan.schedule(this, on);
        if (!on) Watch.turnOff(this);
    }

    /** Checks a filter with every daily scan from now on. */
    void startWatching(Filter filter) {
        Watch.save(this, filter.query(), Filter.DAYS[filter.age]);
        preferences.edit().putBoolean(DAILY, true).apply();
        DailyScan.schedule(this, true);
        Platform.askForNotifications(this);
    }

    boolean needsTip() {
        return !preferences.getBoolean(TIP_SEEN, false);
    }

    void tipSeen() {
        preferences.edit().putBoolean(TIP_SEEN, true).apply();
    }

    /** Runs on the main thread, unless this screen is gone by then. */
    private void onScreen(Runnable action) {
        runOnUiThread(() -> {
            if (!isDestroyed()) action.run();
        });
    }

    private void show(int id, boolean visible) {
        Ui.show(findViewById(id), visible);
    }
}
