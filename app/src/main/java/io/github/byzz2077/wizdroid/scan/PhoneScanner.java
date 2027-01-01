package io.github.byzz2077.wizdroid.scan;

import android.content.Context;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageManager;
import android.content.pm.ProviderInfo;
import android.os.Environment;
import android.provider.MediaStore;
import android.system.ErrnoException;
import android.system.Os;
import android.system.OsConstants;
import android.system.StructStat;
import io.github.byzz2077.wizdroid.R;
import io.github.byzz2077.wizdroid.core.FileScanner;
import io.github.byzz2077.wizdroid.core.FileType;
import io.github.byzz2077.wizdroid.core.Node;
import io.github.byzz2077.wizdroid.core.StorageTree;
import java.io.File;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

/** Reads the whole phone: shared files, the size of every app, and the capacity figures. */
public final class PhoneScanner {
    private static final FileScanner.Source DISK = new FileScanner.Source() {
        @Override
        public String[] list(String path) {
            return new File(path).list();
        }

        @Override
        public Node read(String path, String name) {
            try {
                StructStat stat = Os.lstat(path);
                if (OsConstants.S_ISDIR(stat.st_mode)) return Node.folder(name);
                if (!OsConstants.S_ISREG(stat.st_mode)) return null;
                long size = stat.st_blocks > 0 ? stat.st_blocks * 512 : stat.st_size;
                return Node.file(name, size, stat.st_size, stat.st_mtime);
            } catch (ErrnoException e) {
                return null;
            }
        }
    };

    private final Context context;
    private final PackageManager packages;
    private final String storage = Environment.getExternalStorageDirectory().getPath();
    public final FileScanner files;

    public PhoneScanner(Context context) {
        this.context = context.getApplicationContext();
        this.packages = context.getPackageManager();
        // Off limits to other apps, and already part of the size Android reports for each app.
        this.files = new FileScanner(DISK,
                new HashSet<>(Arrays.asList(storage + "/Android/data", storage + "/Android/obb")));
    }

    public StorageTree scan() throws InterruptedException {
        ExecutorService pool = Executors.newFixedThreadPool(4);
        try {
            List<ApplicationInfo> installed = Platform.canReadAppSizes(context)
                    ? packages.getInstalledApplications(0) : new ArrayList<>();
            List<Future<Node>> sizes = new ArrayList<>();
            for (ApplicationInfo info : installed) sizes.add(pool.submit(() -> measure(info)));

            Node shared = files.scan(Node.mount(context.getString(R.string.files), storage));
            String mediaService = mediaService();
            long sharedSize = shared.size;
            List<Node> apps = new ArrayList<>();
            List<Node> systemApps = new ArrayList<>();
            for (int i = 0; i < sizes.size(); i++) {
                Node app = get(sizes.get(i));
                if (app == null) continue;
                if (app.packageName.equals(mediaService)) leaveOutSharedFiles(app, sharedSize);
                moveMedia(shared, app);
                if (app.size > 0) (isSystem(installed.get(i)) ? systemApps : apps).add(app);
            }
            return StorageTree.assemble(
                    labels(), Platform.capacity(context), shared, apps, systemApps);
        } finally {
            pool.shutdownNow();
        }
    }

    /** Measures one app, without its media files. Null when it is gone. */
    public Node measure(String packageName) {
        try {
            return measure(packages.getApplicationInfo(packageName, 0));
        } catch (PackageManager.NameNotFoundException e) {
            return null;
        }
    }

    private Node measure(ApplicationInfo info) {
        Platform.AppSize size = Platform.appSize(context, info.packageName);
        if (size == null) return null;
        Node app = Node.app(info.loadLabel(packages).toString(), info.packageName);
        // Preinstalled apps live on the system partition, which "Android system" already covers. Newer
        // versions of Android leave them out of the code size, older ones do not.
        if (info.sourceDir != null && info.sourceDir.startsWith("/data/")) {
            addPart(app, R.string.app_code, FileType.APP_CODE, size.code);
        }
        addPart(app, R.string.app_data, FileType.APP_DATA, size.data - size.cache);
        addPart(app, R.string.app_cache, FileType.APP_CACHE, size.cache);
        app.finish();
        return app;
    }

    private void addPart(Node app, int name, FileType type, long size) {
        if (size > 0) app.add(Node.appPart(context.getString(name), type, size));
    }

    /** The package that manages shared files for everyone. */
    private String mediaService() {
        ProviderInfo provider = packages.resolveContentProvider(MediaStore.AUTHORITY, 0);
        return provider == null ? null : provider.packageName;
    }

    /** Older versions of Android report all shared files as data of the service that manages them. */
    private void leaveOutSharedFiles(Node service, long sharedSize) {
        Node data = service.find(context.getString(R.string.app_data));
        if (data != null && data.size >= sharedSize) data.resize(data.size - sharedSize);
    }

    /** Android/media/(package) is readable, so its files are shown one by one inside the app. */
    private void moveMedia(Node shared, Node app) {
        Node android = shared.find("Android");
        Node media = android == null ? null : android.find("media");
        Node folder = media == null ? null : media.find(app.packageName);
        if (folder == null || folder.size == 0) return;
        Node mount = folder.toMount(context.getString(R.string.app_media));
        folder.detach();
        app.attach(mount);
    }

    private static Node get(Future<Node> future) throws InterruptedException {
        try {
            return future.get();
        } catch (ExecutionException e) {
            throw new IllegalStateException(e.getCause());
        }
    }

    private static boolean isSystem(ApplicationInfo info) {
        return (info.flags & ApplicationInfo.FLAG_SYSTEM) != 0;
    }

    private StorageTree.Labels labels() {
        StorageTree.Labels labels = new StorageTree.Labels();
        labels.phone = context.getString(R.string.phone);
        labels.apps = context.getString(R.string.apps);
        labels.systemApps = context.getString(R.string.system_apps);
        labels.system = context.getString(R.string.system);
        labels.hidden = context.getString(R.string.hidden);
        labels.free = context.getString(R.string.free);
        return labels;
    }
}
