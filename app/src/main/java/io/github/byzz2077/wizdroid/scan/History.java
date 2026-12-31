package io.github.byzz2077.wizdroid.scan;

import android.content.Context;
import android.util.Log;
import io.github.byzz2077.wizdroid.core.Snapshot;
import java.io.BufferedReader;
import java.io.File;
import java.io.IOException;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.List;

/** Keeps the snapshots of earlier scans in the app's private storage, one file each. */
public final class History {
    private static final String TAG = "WizDroid";
    private static final long KEEP_SECONDS = 45L * 24 * 60 * 60;
    private static final Object LOCK = new Object();

    private final File folder;

    public History(Context context) {
        folder = new File(context.getFilesDir(), "history");
    }

    /** Oldest first. Files that cannot be read are removed. */
    public List<Snapshot> load() {
        synchronized (LOCK) {
            List<Snapshot> snapshots = new ArrayList<>();
            File[] files = folder.listFiles((dir, name) -> name.endsWith(".tsv"));
            if (files == null) return snapshots;
            for (File file : files) {
                try (BufferedReader in = Files.newBufferedReader(file.toPath(), StandardCharsets.UTF_8)) {
                    snapshots.add(Snapshot.read(in));
                } catch (IOException e) {
                    Log.w(TAG, "Dropping " + file.getName(), e);
                    file.delete();
                }
            }
            snapshots.sort((a, b) -> Long.compare(a.time, b.time));
            return snapshots;
        }
    }

    public void add(Snapshot snapshot) {
        synchronized (LOCK) {
            folder.mkdirs();
            File target = file(snapshot);
            File draft = new File(folder, "draft");
            try (Writer out = Files.newBufferedWriter(draft.toPath(), StandardCharsets.UTF_8)) {
                snapshot.write(out);
            } catch (IOException e) {
                Log.w(TAG, "Could not save the scan", e);
                return;
            }
            if (!draft.renameTo(target)) Log.w(TAG, "Could not save the scan");
            thinOut(snapshot.time);
        }
    }

    /** Keeps everything from today, the last scan of each day before, and nothing beyond that. */
    private void thinOut(long now) {
        List<Snapshot> all = load();
        for (int i = 0; i < all.size() - 1; i++) {
            Snapshot snapshot = all.get(i);
            long day = day(snapshot.time);
            boolean lastOfDay = day != day(all.get(i + 1).time);
            boolean expired = snapshot.time < now - KEEP_SECONDS;
            if (expired || (day != day(now) && !lastOfDay)) file(snapshot).delete();
        }
    }

    private File file(Snapshot snapshot) {
        return new File(folder, snapshot.time + ".tsv");
    }

    private static long day(long seconds) {
        Calendar calendar = Calendar.getInstance();
        calendar.setTimeInMillis(seconds * 1000);
        return calendar.get(Calendar.YEAR) * 1000L + calendar.get(Calendar.DAY_OF_YEAR);
    }
}
