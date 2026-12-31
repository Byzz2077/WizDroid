package io.github.byzz2077.wizdroid.core;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import java.util.Collections;
import java.util.Locale;
import org.junit.Test;

public class StorageTreeTest {
    static Node file(String name, long size) {
        return Node.file(name, size, size, 0);
    }

    private static Node files() {
        Node files = Node.mount("Files", "/storage/emulated/0");
        Node download = Node.folder("Download");
        download.add(file("small.txt", 10));
        download.add(file("big.mp4", 300));
        Node android = Node.folder("Android");
        Node media = Node.folder("media");
        media.add(file("note.opus", 40));
        android.add(media);
        files.add(download);
        files.add(android);
        files.finish();
        return files;
    }

    private static Node app(long code, long data) {
        Node app = Node.app("Player", "com.example.player");
        app.add(Node.appPart("App", FileType.APP_CODE, code));
        app.add(Node.appPart("Data", FileType.APP_DATA, data));
        app.finish();
        return app;
    }

    private static StorageTree tree() {
        return StorageTree.assemble(new StorageTree.Labels(), new StorageTree.Capacity(2000, 1500, 400),
                files(), Collections.singletonList(app(50, 200)), Collections.emptyList());
    }

    @Test
    public void everyByteOfThePhoneIsAccountedFor() {
        StorageTree tree = tree();
        assertEquals(2000, tree.root.size);
        assertEquals(350, tree.files.size);
        assertEquals(1500 - 400 - 350 - 250, tree.hidden.size);
        assertEquals(500, tree.root.find("Android system").size);
        assertEquals(3, tree.root.fileCount);
    }

    @Test
    public void hiddenDataNeverGoesNegative() {
        StorageTree tree = StorageTree.assemble(new StorageTree.Labels(),
                new StorageTree.Capacity(500, 500, 400), files(),
                Collections.emptyList(), Collections.emptyList());
        assertEquals(0, tree.hidden.size);
    }

    @Test
    public void capacityRoundedInBinaryUnitsIsCorrected() {
        long data = 234_400_000_000L;
        assertEquals(256_000_000_000L, new StorageTree.Capacity(256L << 30, data, 0).device);
        assertEquals(256_000_000_000L, new StorageTree.Capacity(256_000_000_000L, data, 0).device);
        // Never smaller than the partition that is known to exist.
        assertEquals(260_000_000_000L, new StorageTree.Capacity(256L << 30, 260_000_000_000L, 0).device);
    }

    @Test
    public void removingAFileTurnsItIntoFreeSpace() {
        StorageTree tree = tree();
        Node big = tree.files.find("Download").find("big.mp4");
        tree.removed(big);
        assertEquals(2000, tree.root.size);
        assertEquals(700, tree.free.size);
        assertEquals(10, tree.files.find("Download").size);
        assertEquals(2, tree.root.fileCount);
        // The order has to follow the new sizes: Android (40) is now ahead of Download (10).
        assertEquals("Android", tree.files.child(0).name);
    }

    @Test
    public void clearingACacheShrinksTheApp() {
        StorageTree tree = tree();
        Node old = tree.root.find("Apps").child(0);
        tree.replaced(old, app(50, 20));
        assertEquals(70, tree.root.find("Apps").size);
        assertEquals(580, tree.free.size);
        assertEquals(2000, tree.root.size);
    }

    @Test
    public void pathsStartAtTheMount() {
        StorageTree tree = tree();
        Node big = tree.files.find("Download").find("big.mp4");
        assertEquals("/storage/emulated/0/Download/big.mp4", big.path());
        assertNull(tree.hidden.path());
        assertNull(tree.root.find("Apps").child(0).child(0).path());
    }

    @Test
    public void foldersAndroidNeedsCannotBeDeleted() {
        StorageTree tree = tree();
        Node android = tree.files.find("Android");
        assertFalse(tree.isDeletable(tree.files));
        assertFalse(tree.isDeletable(android));
        assertFalse(tree.isDeletable(android.find("media")));
        assertFalse(tree.isDeletable(tree.hidden));
        assertFalse(tree.isDeletable(tree.root.find("Apps").child(0)));
        assertTrue(tree.isDeletable(android.find("media").find("note.opus")));
        assertTrue(tree.isDeletable(tree.files.find("Download")));
    }

    @Test
    public void freeSpaceCanBeHidden() {
        StorageTree tree = tree();
        tree.showFree(false);
        assertEquals(1600, tree.root.size);
        tree.removed(tree.files.find("Download"));
        assertEquals(1290, tree.root.size);
        tree.showFree(true);
        tree.showFree(true);
        assertEquals(2000, tree.root.size);
        assertEquals(710, tree.free.size);
    }

    @Test
    public void aMovedFolderKeepsItsRealPath() {
        StorageTree tree = tree();
        Node media = tree.files.find("Android").find("media");
        String path = media.path();
        Node mount = media.toMount("Media");
        media.detach();
        Node app = tree.root.find("Apps").child(0);
        app.attach(mount);
        assertEquals(path + "/note.opus", mount.child(0).path());
        assertEquals(290, app.size);
        assertEquals(2000, tree.root.size);
        assertTrue(tree.isDeletable(mount.child(0)));

        // Measuring the app again leaves its media files alone.
        assertTrue(StorageTree.isUnchanged(app, app(50, 200)));
        Node cleared = app(50, 20);
        assertFalse(StorageTree.isUnchanged(app, cleared));
        tree.replaced(app, cleared);
        assertEquals(110, cleared.size);
        assertEquals(path + "/note.opus", cleared.find("Media").child(0).path());
        assertEquals(2000, tree.root.size);
    }

    @Test
    public void aRemovedFileCanBePutBack() {
        StorageTree tree = tree();
        Node download = tree.files.find("Download");
        Node big = download.find("big.mp4");
        tree.removed(big);
        tree.restored(big, download);
        assertEquals(310, download.size);
        assertEquals("big.mp4", download.child(0).name);
        assertEquals(400, tree.free.size);
        assertEquals(2000, tree.root.size);
        assertEquals("/storage/emulated/0/Download/big.mp4", big.path());
    }

    @Test
    public void sizesUseDecimalUnits() {
        assertEquals("14.6 GB", Sizes.format(14_600_000_000L, Locale.US));
        assertEquals("14,6 GB", Sizes.format(14_600_000_000L, Locale.GERMANY));
        assertEquals("256 GB", Sizes.format(256_000_000_000L, Locale.US));
        assertEquals("1.0 MB", Sizes.format(999_900, Locale.US));
        assertEquals("+1.9 GB".length(), Sizes.change(1_900_000_000L).length());
        assertTrue(Sizes.change(-5).startsWith("\u2212"));
        assertEquals("999 B", Sizes.format(999, Locale.US));
    }
}
