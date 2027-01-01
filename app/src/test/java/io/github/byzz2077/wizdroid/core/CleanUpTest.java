package io.github.byzz2077.wizdroid.core;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.StringReader;
import java.io.StringWriter;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.junit.Test;

public class CleanUpTest {
    private static final long BIG = 200_000;

    private static Node file(String name, long size, long modified) {
        return Node.file(name, size, size, modified);
    }

    private static Node folder(String name, Node... children) {
        Node folder = Node.folder(name);
        for (Node child : children) folder.add(child);
        return folder;
    }

    private static StorageTree tree(long spotifyCache, Node... files) {
        Node mount = Node.mount("Files", "/s");
        for (Node child : files) mount.add(child);
        mount.finish();
        Node app = Node.app("Music", "com.example.music");
        app.add(Node.appPart("App", FileType.APP_CODE, 5_000_000));
        app.add(Node.appPart("Cache", FileType.APP_CACHE, spotifyCache));
        app.finish();
        return StorageTree.assemble(new StorageTree.Labels(),
                new StorageTree.Capacity(900_000_000, 900_000_000, 900_000_000 - mount.size - app.size),
                mount, Collections.singletonList(app), Collections.emptyList());
    }

    private static List<String> names(List<Node> nodes) {
        String[] names = new String[nodes.size()];
        for (int i = 0; i < names.length; i++) names[i] = nodes.get(i).name;
        return Arrays.asList(names);
    }

    @Test
    public void queriesCombineTheirConditions() {
        StorageTree tree = tree(1, file("a.mp4", 900, 50), file("b.mp4", 800, 10), file("c.jpg", 950, 10),
                folder("d", file("e.mp4", 100, 5), file(".trashed-1-x.mp4", 990, 1)),
                folder(".Trash", file("y.mp4", 999, 1)));
        FileQuery query = new FileQuery();
        assertEquals(Arrays.asList("c.jpg", "a.mp4", "b.mp4", "e.mp4"), names(query.run(tree.root)));
        query.types.add(FileType.VIDEO);
        query.order = FileQuery.Order.OLDEST;
        assertEquals(Arrays.asList("e.mp4", "b.mp4", "a.mp4"), names(query.run(tree.root)));
        query.minSize = 500;
        query.modifiedBefore = 20;
        assertEquals(Collections.singletonList("b.mp4"), names(query.copy().run(tree.root)));
        query.name = " A.M ";
        assertTrue(query.run(tree.root).isEmpty());
        assertEquals(Arrays.asList("y.mp4", ".trashed-1-x.mp4"), names(Trash.files(tree.root)));
    }

    /** Contents by path. Every file is as long as its size says and filled with one letter. */
    private static Duplicates.Reader contents(Map<String, String> letters) {
        return (path, offset, count, digest) -> {
            String letter = letters.get(path);
            if (letter == null) throw new IOException("gone");
            for (long i = 0; i < count; i++) {
                // Files marked with * differ from the others in a single byte in the middle.
                boolean odd = letter.endsWith("*") && offset + i == BIG / 2;
                digest.update((odd ? "#" : letter.substring(0, 1)).getBytes(StandardCharsets.UTF_8));
            }
        };
    }

    @Test
    public void onlyIdenticalContentsCountAsDuplicates() {
        StorageTree tree = tree(1, file("one", BIG, 30), file("two", BIG, 10), file("three", BIG, 20),
                file("almost", BIG, 1), file("other", BIG, 1), file("gone", BIG, 1), file("longer", BIG + 1, 1),
                file("tiny1", 5, 1), file("tiny2", 5, 1));
        Map<String, String> letters = new HashMap<>();
        for (String name : new String[] {"one", "two", "three", "longer", "tiny1", "tiny2"}) {
            letters.put("/s/" + name, "x");
        }
        letters.put("/s/almost", "x*");
        letters.put("/s/other", "y");
        List<Duplicates.Group> groups =
                new Duplicates(contents(letters), new FileQuery().run(tree.root)).find();
        assertEquals(1, groups.size());
        assertEquals(Arrays.asList("two", "three", "one"), names(groups.get(0).files));
        assertEquals(2 * BIG, groups.get(0).waste());
    }

    @Test
    public void aCancelledSearchHasNoResult() {
        StorageTree tree = tree(1, file("one", BIG, 1), file("two", BIG, 1));
        Duplicates search = new Duplicates(contents(new HashMap<>()), new FileQuery().run(tree.root));
        search.cancel();
        assertNull(search.find());
    }

    @Test
    public void growthSurvivesBeingSaved() throws IOException {
        Snapshot before = Snapshot.of(tree(10_000_000, folder("Camera", file("old.jpg", 3_000_000, 50)),
                folder("Shrinks", file("a", 9_000_000, 50), file("b", 1_000_000, 50))), 100);
        StringWriter saved = new StringWriter();
        before.write(saved);
        Snapshot loaded = Snapshot.read(new BufferedReader(new StringReader(saved.toString())));
        StorageTree now = tree(30_000_000,
                folder("Camera", file("old.jpg", 3_000_000, 50), file("new.jpg", 5_000_000, 150)),
                folder("Shrinks", file("b", 1_000_000, 50)));
        Growth growth = new Growth(loaded, now);
        assertEquals(100, growth.before.time);
        assertEquals(20_000_000 + 5_000_000 - 9_000_000, growth.total);
        assertEquals("Music", growth.changes.get(0).node.name);
        assertEquals(20_000_000, growth.changes.get(0).bytes);
        assertEquals("Camera", growth.changes.get(1).node.name);
        assertEquals("Shrinks", growth.changes.get(2).node.name);
        assertEquals(-9_000_000, growth.changes.get(2).bytes);
        assertEquals(3, growth.changes.size());

        Node camera = now.files.find("Camera");
        assertEquals(1, growth.share(camera.find("new.jpg")), 0);
        assertEquals(0, growth.share(camera.find("old.jpg")), 0);
        Node music = now.root.find("Apps").child(0);
        assertEquals(2.0 / 3, growth.share(music.find("Cache")), 1e-9);
        assertEquals(0, growth.share(music.find("App")), 0);
        assertEquals(5_000_000 - 9_000_000, growth.of(now.files));
        assertEquals(20_000_000, growth.of(now.root.find("Apps")));
    }

    @Test(expected = IOException.class)
    public void damagedSnapshotsAreRefused() throws IOException {
        Snapshot.read(new BufferedReader(new StringReader("wizdroid-snapshot 1\n5\n6\nnonsense\n")));
    }
}
