package io.github.byzz2077.wizdroid.ui;

import android.content.ActivityNotFoundException;
import android.content.ContentUris;
import android.content.Context;
import android.content.Intent;
import android.database.Cursor;
import android.net.Uri;
import android.provider.MediaStore;
import android.provider.Settings;
import android.webkit.MimeTypeMap;
import java.io.File;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** Things that can be done with a file or an app, outside of the user interface. */
final class FileActions {
    private FileActions() {}

    /** Deletes a file, or a folder with everything in it. Returns false if anything is left. */
    static boolean delete(File file) {
        File[] children = file.listFiles();
        if (children != null) for (File child : children) delete(child);
        return file.delete() || !file.exists();
    }

    /** Opens a file in whichever app handles it. Returns false if there is none. */
    static boolean open(Context context, String path) {
        Uri uri = mediaUri(context, path);
        return uri != null && start(context, new Intent(Intent.ACTION_VIEW)
                .setDataAndType(uri, mimeType(path))
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION));
    }

    /** Offers files to other apps. Returns false if none of them can be shared. */
    static boolean share(Context context, List<String> paths) {
        ArrayList<Uri> uris = new ArrayList<>();
        for (String path : paths) {
            Uri uri = mediaUri(context, path);
            if (uri != null) uris.add(uri);
        }
        if (uris.isEmpty()) return false;
        Intent send = new Intent(Intent.ACTION_SEND_MULTIPLE)
                .setType(uris.size() == 1 ? mimeType(paths.get(0)) : "*/*")
                .putParcelableArrayListExtra(Intent.EXTRA_STREAM, uris)
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
        return start(context, Intent.createChooser(send, null));
    }

    private static boolean start(Context context, Intent intent) {
        try {
            context.startActivity(intent);
            return true;
        } catch (ActivityNotFoundException | SecurityException e) {
            return false;
        }
    }

    private static String mimeType(String path) {
        String extension = path.substring(path.lastIndexOf('.') + 1).toLowerCase(Locale.ROOT);
        String type = MimeTypeMap.getSingleton().getMimeTypeFromExtension(extension);
        return type == null ? "*/*" : type;
    }

    /** Files cannot be handed to other apps by path, only through Android's own index of them. */
    private static Uri mediaUri(Context context, String path) {
        Uri files = MediaStore.Files.getContentUri("external");
        try (Cursor cursor = context.getContentResolver().query(files,
                new String[] {MediaStore.MediaColumns._ID}, MediaStore.MediaColumns.DATA + " = ?",
                new String[] {path}, null)) {
            return cursor != null && cursor.moveToFirst()
                    ? ContentUris.withAppendedId(files, cursor.getLong(0)) : null;
        }
    }

    static Intent appInfo(String packageName) {
        return new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                Uri.fromParts("package", packageName, null));
    }

    static Intent uninstall(String packageName) {
        return new Intent(Intent.ACTION_DELETE, Uri.fromParts("package", packageName, null));
    }
}
