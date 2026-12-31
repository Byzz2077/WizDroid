package io.github.byzz2077.wizdroid.core;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;

import java.util.Collections;
import org.junit.Test;

public class FileScannerTest {
    /** A made-up tree: 4 levels of 12 folders, each folder with 3 files of 7 bytes. */
    private static final FileScanner.Source SOURCE = new FileScanner.Source() {
        @Override
        public String[] list(String path) {
            if (path.endsWith("d5")) return null;
            int depth = path.length() - path.replace("/", "").length();
            String[] names = new String[depth > 4 ? 3 : 15];
            for (int i = 0; i < names.length; i++) names[i] = i < 3 ? "f" + i : "d" + i;
            return names;
        }

        @Override
        public long stat(String path) {
            String name = path.substring(path.lastIndexOf('/') + 1);
            if (name.equals("f2")) return FileScanner.SKIP;
            return name.startsWith("d") ? FileScanner.FOLDER : 7;
        }
    };

    @Test(timeout = 20_000)
    public void readsEveryFolderOnce() throws Exception {
        FileScanner scanner = new FileScanner(SOURCE, Collections.singleton("/r/d4"));
        Node root = scanner.scan(Node.mount("r", "/r"));
        assertNull(root.find("d4"));
        assertEquals(0, root.find("d5").childCount());
        // d5 is unreadable everywhere, so each readable folder has 11 readable folders below it,
        // except the root, which has 10 because d4 is excluded there.
        int below = 1 + 11 + 11 * 11 + 11 * 11 * 11;
        assertEquals(2 * (1 + 10 * below), root.fileCount);
        assertEquals(7L * root.fileCount, root.size);
        assertEquals(root.fileCount, scanner.files.get());
        assertEquals(root.size, scanner.bytes.get());
    }

    @Test(timeout = 20_000)
    public void unreadableRootGivesAnEmptyTree() throws Exception {
        Node root = new FileScanner(SOURCE, Collections.emptySet()).scan(Node.mount("x", "/d5"));
        assertEquals(0, root.size);
    }
}
