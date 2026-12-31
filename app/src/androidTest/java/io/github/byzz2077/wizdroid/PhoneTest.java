package io.github.byzz2077.wizdroid;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import android.content.Context;
import android.content.Intent;
import android.graphics.Point;
import android.os.Environment;
import android.os.SystemClock;
import android.view.KeyEvent;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;
import androidx.test.uiautomator.By;
import androidx.test.uiautomator.BySelector;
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
    private static final long TIMEOUT = 30_000;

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
        return By.res("io.github.byzz2077.wizdroid", name);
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
        find(id("usage"));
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

    @Test
    public void everyScreenWorks() throws Exception {
        launch();
        shot("1-map");
        UiObject2 map = find(id("map"));

        Point centre = map.getVisibleCenter();
        device.click(centre.x, centre.y);
        assertFalse("Nothing is selected", find(id("detail_name")).getText().isEmpty());
        shot("2-selected");
        device.pressKeyCode(KeyEvent.KEYCODE_BACK);

        map.pinchOpen(0.7f);
        shot("3-zoomed");

        find(id("tab_folders")).click();
        find(By.text("Files").res("io.github.byzz2077.wizdroid", "name")).click();
        find(By.text("DCIM"));
        shot("4-folders");
        find(id("tab_map")).click();
        shot("5-files-map");

        find(id("tab_files")).click();
        find(By.text("Holiday.mp4"));
        shot("6-largest");

        find(id("tab_types")).click();
        shot("7-types");
        find(By.text(context.getResources().getStringArray(R.array.type_names)[2])).click();
        find(id("type_filter"));
        assertNotNull(find(By.textEndsWith(".flac")));

        find(id("tab_map")).click();
        find(id("menu")).click();
        find(By.text(context.getString(R.string.about))).click();
        find(By.textContains("GPL"));
        device.pressBack();
    }

    @Test
    public void startingOverWhileBusyDoesNotCrash() {
        for (int i = 0; i < 6; i++) {
            launch();
            find(id("tab_files")).click();
        }
        find(By.text("Holiday.mp4"));
    }

    @Test
    public void deletingAFileRemovesItEverywhere() throws Exception {
        File file = new File(storage, "Download/delete-me.zip");
        write(file, 700);
        launch();
        find(id("menu")).click();
        find(By.text(context.getString(R.string.rescan))).click();
        find(id("tab_files")).click();
        find(By.text("delete-me.zip")).click();
        shot("8-delete");
        find(id("action_delete")).click();
        find(By.res("android", "button2")).click();
        assertTrue("Cancelling must keep the file", file.exists());
        find(id("action_delete")).click();
        find(By.textContains("cannot be undone"));
        shot("9-confirm");
        find(By.res("android", "button1")).click();
        for (long end = SystemClock.uptimeMillis() + TIMEOUT; file.exists() && SystemClock.uptimeMillis() < end; ) {
            SystemClock.sleep(100);
        }
        assertFalse("The file is still on disk", file.exists());
        find(id("files_page"));
        assertTrue("The file is still listed", device.wait(Until.gone(By.text("delete-me.zip")), TIMEOUT));
        assertTrue("The folder around it is gone", new File(storage, "Download").isDirectory());
    }
}
