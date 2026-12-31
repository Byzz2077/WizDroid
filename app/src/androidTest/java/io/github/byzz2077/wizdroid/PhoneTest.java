package io.github.byzz2077.wizdroid;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import android.content.Context;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.Color;
import android.graphics.Point;
import android.graphics.Rect;
import android.os.Environment;
import android.os.SystemClock;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;
import androidx.test.uiautomator.By;
import androidx.test.uiautomator.BySelector;
import androidx.test.uiautomator.StaleObjectException;
import androidx.test.uiautomator.UiDevice;
import androidx.test.uiautomator.UiObject2;
import androidx.test.uiautomator.Until;
import io.github.byzz2077.wizdroid.core.Node;
import io.github.byzz2077.wizdroid.core.StorageTree;
import io.github.byzz2077.wizdroid.scan.PhoneScanner;
import io.github.byzz2077.wizdroid.scan.Platform;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;

/** Runs on a device prepared by scripts/emulator-test.sh, which grants the permissions and adds files. */
@RunWith(AndroidJUnit4.class)
public class PhoneTest {
    private static final String PACKAGE = "io.github.byzz2077.wizdroid";
    private static final long TIMEOUT = 30_000;
    /** A colour that appears nowhere in the app. */
    private static final int PICTURE = 0xFFFF00FF;

    private final Context context = InstrumentationRegistry.getInstrumentation().getTargetContext();
    private final UiDevice device = UiDevice.getInstance(InstrumentationRegistry.getInstrumentation());
    private final File storage = Environment.getExternalStorageDirectory();
    private final File shots = new File(storage, "Android/media/" + context.getPackageName() + "/shots");

    @Before
    public void permissionsAreGranted() {
        assertTrue(Platform.canReadFiles());
        assertTrue(Platform.canReadAppSizes(context));
        assertTrue(shots.isDirectory() || shots.mkdirs());
    }

    private static BySelector id(String name) {
        return By.res(PACKAGE, name);
    }

    private UiObject2 find(BySelector selector) {
        UiObject2 found = device.wait(Until.findObject(selector), TIMEOUT);
        assertNotNull("Not on screen: " + selector, found);
        return found;
    }

    private void shot(String name) {
        device.waitForIdle();
        // Lets the background painter and the folder animation finish.
        SystemClock.sleep(900);
        device.takeScreenshot(new File(shots, name + ".png"));
    }

    private void launch() {
        context.startActivity(context.getPackageManager().getLaunchIntentForPackage(context.getPackageName())
                .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TASK));
        find(id("map"));
        device.waitForIdle();
    }

    private void write(File file, int megabytes) throws IOException {
        file.getParentFile().mkdirs();
        byte[] block = new byte[1 << 20];
        new java.util.Random(1).nextBytes(block);
        try (FileOutputStream out = new FileOutputStream(file)) {
            for (int i = 0; i < megabytes; i++) out.write(block);
            out.getFD().sync();
        }
    }

    @Test
    public void theScanAddsUpToTheWholePhone() throws Exception {
        StorageTree tree = new PhoneScanner(context).scan();
        StorageTree.Capacity capacity = Platform.capacity(context);
        assertEquals(capacity.device, tree.root.size, capacity.device * 0.02);
        Node movie = tree.files.find("Movies").find("Holiday.mp4");
        assertEquals(new File(movie.path()).length(), movie.size, 1 << 20);
        assertNotNull(tree.root.find(context.getString(R.string.system_apps)));
        assertNotNull(tree.root.find(context.getString(R.string.apps)));
    }

    /** An app's media files are shown one by one, on top of what Android reports for the app. */
    @Test
    public void mediaFilesAreNotPartOfTheReportedDataSize() throws Exception {
        long before = Platform.appSize(context, context.getPackageName()).data;
        File file = new File(storage, "Android/media/" + context.getPackageName() + "/probe.bin");
        write(file, 64);
        SystemClock.sleep(2000);
        long after = Platform.appSize(context, context.getPackageName()).data;
        assertTrue(file.delete());
        assertEquals("Growth of the data size", 0, after - before, 8 << 20);
    }

    private void click(String name) {
        tap(id(name));
    }

    /** Lists are filled again when results come in, which can happen between finding a row and tapping it. */
    private void tap(BySelector selector) {
        for (int attempt = 0; ; attempt++) {
            try {
                find(selector).click();
                return;
            } catch (StaleObjectException e) {
                if (attempt == 5) throw e;
                SystemClock.sleep(200);
            }
        }
    }

    private void rescan() {
        click("menu");
        click("rescan");
        find(id("subtitle"));
        device.wait(Until.gone(id("progress_count")), TIMEOUT);
        device.waitForIdle();
    }

    private void waitUntilGone(File file) {
        for (long end = SystemClock.uptimeMillis() + TIMEOUT; file.exists() && SystemClock.uptimeMillis() < end; ) {
            SystemClock.sleep(100);
        }
        assertFalse("Still on disk: " + file, file.exists());
    }

    @Test
    public void theMapCanBeExplored() {
        launch();
        UiObject2 map = find(id("map"));
        shot("1-map");
        Point centre = map.getVisibleCenter();
        device.click(centre.x, centre.y);
        assertFalse("Nothing is selected", find(id("detail_name")).getText().isEmpty());
        shot("2-details");
        device.pressBack();
        assertTrue(device.wait(Until.gone(id("detail_name")), TIMEOUT));
        find(id("map")).pinchOpen(0.7f);
        shot("3-zoomed");
        click("mode_age");
        shot("4-age");

        click("tab_browse");
        click("browse_folders");
        tap(By.text("Files").res(PACKAGE, "name"));
        find(By.text("DCIM"));
        shot("5-folders");
        find(By.text("DCIM").res(PACKAGE, "name")).longClick();
        find(id("selection_delete"));
        click("selection_cancel");
        assertTrue(device.wait(Until.gone(id("selection_delete")), TIMEOUT));
    }

    @Test
    public void filesCanBeFilteredAndFound() {
        launch();
        click("tab_browse");
        click("browse_types");
        shot("6-types");
        tap(By.text(context.getResources().getStringArray(R.array.type_names)[2]));
        assertNotNull(find(By.textEndsWith(".flac")));
        click("filter");
        find(id("show_matches"));
        shot("7-filter");
        tap(By.text(context.getString(R.string.reset)));
        find(id("show_matches"));
        SystemClock.sleep(500);
        click("show_matches");
        find(By.text("Holiday.mp4"));
        shot("8-files");
        find(id("search")).setText("conce");
        assertTrue(device.wait(Until.gone(By.text("Holiday.mp4")), TIMEOUT));
        tap(By.text("Concert.mkv"));
        tap(id("action_show"));
        find(id("map"));
        assertEquals("Concert.mkv", find(id("detail_name")).getText());
        shot("9-on-map");
    }

    @Test
    public void deletingCanBeUndoneAndIsRealAfterwards() throws Exception {
        File file = new File(storage, "Download/delete-me.zip");
        write(file, 700);
        launch();
        rescan();
        click("tab_browse");
        click("browse_files");
        tap(By.text("delete-me.zip"));
        click("action_delete");
        shot("10-confirm");
        click("cancel");
        assertTrue(device.wait(Until.gone(id("confirm")), TIMEOUT));
        tap(By.text("delete-me.zip"));
        click("action_delete");
        click("confirm");
        find(id("snack_action"));
        shot("11-undo");
        assertTrue("Deleted before the time to undo was over", file.exists());
        click("snack_action");
        find(By.text("delete-me.zip"));
        SystemClock.sleep(7000);
        assertTrue("Deleted although it was undone", file.exists());

        tap(By.text("delete-me.zip"));
        click("action_delete");
        click("confirm");
        assertTrue("Still listed", device.wait(Until.gone(By.text("delete-me.zip")), TIMEOUT));
        waitUntilGone(file);
        assertTrue("The folder around it is gone", new File(storage, "Download").isDirectory());
    }

    @Test
    public void duplicatesAreFoundAndOnlyTheCopyIsDeleted() throws Exception {
        File original = new File(storage, "Documents/twin.pdf");
        File copy = new File(storage, "Download/twin copy.pdf");
        write(original, 6);
        SystemClock.sleep(1500);
        write(copy, 6);
        launch();
        rescan();
        click("tab_clean");
        shot("12-clean-up");
        tap(By.text(context.getString(R.string.duplicates)));
        find(By.text("twin.pdf"));
        shot("13-duplicates");
        click("delete_all");
        click("confirm");
        waitUntilGone(copy);
        assertTrue("The original is gone", original.exists());
        assertTrue(original.delete());
    }

    @Test
    public void growthComparesWithTheLastScan() throws Exception {
        launch();
        File file = new File(storage, "Movies/new.mp4");
        write(file, 90);
        rescan();
        click("tab_growth");
        click("range_last");
        find(By.text("Movies"));
        shot("14-growth");
        tap(By.text("Movies"));
        assertEquals("Movies", find(id("detail_name")).getText());
        shot("15-growth-map");
        assertTrue(file.delete());
    }

    @Test
    public void cachesCanBeClearedInOneGo() throws Exception {
        write(new File(context.getExternalCacheDir(), "probe.bin"), 40);
        launch();
        rescan();
        click("tab_clean");
        tap(By.text(context.getString(R.string.app_caches)));
        shot("16-caches");
        if (Platform.clearAllCaches(context) == null) return;
        click("clear_all_caches");
        SystemClock.sleep(1500);
        shot("17-system-dialog");
        device.pressBack();
    }

    /** Reads the screen, since pictures on the map are nothing a test could find otherwise. */
    @Test
    public void photosAreShownOnTheMap() throws Exception {
        Bitmap picture = Bitmap.createBitmap(800, 800, Bitmap.Config.ARGB_8888);
        picture.eraseColor(PICTURE);
        File file = new File(storage, "Pictures/Bright/bright.png");
        file.getParentFile().mkdirs();
        try (FileOutputStream out = new FileOutputStream(file)) {
            picture.compress(Bitmap.CompressFormat.PNG, 100, out);
        }
        launch();
        rescan();
        click("tab_browse");
        click("browse_files");
        find(id("search")).setText("bright");
        tap(By.text("bright.png"));
        click("action_show");
        find(id("detail_name"));
        SystemClock.sleep(2500);
        device.pressBack();
        assertTrue(device.wait(Until.gone(id("detail_name")), TIMEOUT));
        shot("20-previews");
        assertTrue("The picture is not on the map", isOnMap(PICTURE));

        click("menu");
        click("settings");
        click("previews");
        device.pressBack();
        assertTrue(device.wait(Until.gone(id("previews")), TIMEOUT));
        SystemClock.sleep(800);
        assertFalse("The picture is still on the map", isOnMap(PICTURE));
        click("menu");
        click("settings");
        click("previews");
        device.pressBack();
        assertTrue(file.delete());
    }

    private boolean isOnMap(int color) {
        Bitmap screen = InstrumentationRegistry.getInstrumentation().getUiAutomation().takeScreenshot()
                .copy(Bitmap.Config.ARGB_8888, false);
        Rect map = find(id("map")).getVisibleBounds();
        int found = 0;
        for (int y = map.top; y < map.bottom; y += 4) {
            for (int x = map.left; x < map.right; x += 4) {
                int pixel = screen.getPixel(x, y);
                if (Math.abs(Color.red(pixel) - Color.red(color)) < 24
                        && Math.abs(Color.green(pixel) - Color.green(color)) < 24
                        && Math.abs(Color.blue(pixel) - Color.blue(color)) < 24) found++;
            }
        }
        return found > 200;
    }

    @Test
    public void startingOverWhileBusyDoesNotCrash() {
        for (int i = 0; i < 6; i++) {
            launch();
            click("tab_browse");
            click("tab_clean");
        }
        click("tab_browse");
        find(By.text("Holiday.mp4"));
    }

    @Test
    public void theMenuWorks() {
        launch();
        click("menu");
        shot("18-menu");
        click("settings");
        for (String setting : new String[] {"previews", "show_free"}) {
            click(setting);
            SystemClock.sleep(600);
            click(setting);
            SystemClock.sleep(600);
        }
        shot("19-settings");
        device.pressBack();
        assertTrue(device.wait(Until.gone(id("previews")), TIMEOUT));
        click("menu");
        click("about");
        find(By.textContains("GPL"));
        device.pressBack();
    }
}
