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
        if (uri == null) return false;
        String extension = path.substring(path.lastIndexOf('.') + 1).toLowerCase(Locale.ROOT);
        String mime = MimeTypeMap.getSingleton().getMimeTypeFromExtension(extension);
        try {
            context.startActivity(new Intent(Intent.ACTION_VIEW)
                    .setDataAndType(uri, mime == null ? "*/*" : mime)
                    .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION));
            return true;
        } catch (ActivityNotFoundException | SecurityException e) {
            return false;
        }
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
