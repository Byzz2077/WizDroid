package io.github.byzz2077.wizdroid.core;

import java.util.HashMap;
import java.util.Locale;
import java.util.Map;

/** What a block on the map stands for. Decides its colour. */
public enum FileType {
    VIDEO(0xFFE5484D, "mp4 mkv webm mov avi 3gp m4v ts mpg mpeg wmv flv"),
    IMAGE(0xFFF2B431, "jpg jpeg png gif webp heic heif avif bmp dng raw cr2 nef arw svg tif tiff psd"),
    AUDIO(0xFF3FBF7F, "mp3 flac ogg opus m4a wav aac wma amr mid midi aiff"),
    DOCUMENT(0xFF5CC8EE, "pdf doc docx xls xlsx ppt pptx odt ods odp txt md epub mobi csv rtf html htm"),
    ARCHIVE(0xFFB57BFF, "zip rar 7z tar gz bz2 xz zst iso cbz cbr"),
    PACKAGE(0xFF9BCB3C, "apk apks xapk apkm aab obb"),
    OTHER(0xFF8C97A8, ""),
    APP_CODE(0xFF2FA8A0, ""),
    APP_DATA(0xFF3E7BD6, ""),
    APP_CACHE(0xFFF0803C, ""),
    SYSTEM(0xFF6B7280, ""),
    HIDDEN(0xFF8A5A83, ""),
    FREE(0xFF23272F, "");

    private static final Map<String, FileType> BY_EXTENSION = new HashMap<>();

    static {
        for (FileType type : values()) {
            for (String extension : type.extensions.split(" ")) {
                if (!extension.isEmpty()) BY_EXTENSION.put(extension, type);
            }
        }
    }

    public final int color;
    private final String extensions;

    FileType(int color, String extensions) {
        this.color = color;
        this.extensions = extensions;
    }

    public static FileType ofFileName(String name) {
        int dot = name.lastIndexOf('.');
        if (dot < 0 || dot == name.length() - 1) return OTHER;
        FileType type = BY_EXTENSION.get(name.substring(dot + 1).toLowerCase(Locale.ROOT));
        return type == null ? OTHER : type;
    }
}
